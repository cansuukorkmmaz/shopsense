package io.github.cansuukorkmmaz.shopsense.it;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.interaction.Interaction;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionRepository;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionType;
import io.github.cansuukorkmmaz.shopsense.support.IntegrationTest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class ShoppingFlowIT extends IntegrationTest {

    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private InteractionRepository interactionRepository;

    @BeforeEach
    void engineAcceptsInteractions() {
        ENGINE.stubFor(post(urlPathMatching("/api/v1/users/.*/interactions"))
                .willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json")
                        .withBody("{\"user_id\":\"x\",\"item_id\":\"y\",\"history_size\":1}")));
    }

    @Test
    void seededCatalogueIsSearchable() throws Exception {
        mvc.perform(get("/api/products").param("category", "sci-fi").param("size", "5").param("sort", "price,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(26))
                .andExpect(jsonPath("$.content.length()").value(5))
                .andExpect(jsonPath("$.content[0].category.slug").value("sci-fi"));

        mvc.perform(get("/api/products").param("q", "last machine"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("i00001"));

        mvc.perform(get("/api/categories")).andExpect(jsonPath("$.length()").value(12));
    }

    @Test
    void viewAddToCartCheckoutAndCancel() throws Exception {
        String token = registerCustomer();
        long userId = read(mvc.perform(get("/api/users/me").header("Authorization", bearer(token))))
                .get("id").asLong();
        long productId = productRepository.findAllBySkuIn(List.of("i00010")).getFirst().getId();
        int initialStock = productRepository.findById(productId).orElseThrow().getStock();

        // 1. view (recorded because a token is sent)
        mvc.perform(get("/api/products/{id}", productId).header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("i00010"));

        // 2. add to cart
        var cart = postJson("/api/cart/items", token, Map.of("productId", productId, "quantity", 2), 200);
        assertThat(cart.get("totalQuantity").asInt()).isEqualTo(2);

        // 3. checkout
        var order = postJson("/api/orders", token, Map.of(), 201);
        assertThat(order.get("status").asText()).isEqualTo("PLACED");
        assertThat(order.get("items").get(0).get("quantity").asInt()).isEqualTo(2);
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(initialStock - 2);
        mvc.perform(get("/api/cart").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.items.length()").value(0));
        mvc.perform(get("/api/orders").header("Authorization", bearer(token)))
                .andExpect(jsonPath("$.totalElements").value(1));

        // every signal is stored ...
        assertThat(interactionRepository.findByUserIdOrderByIdAsc(userId))
                .extracting(Interaction::getType)
                .containsExactly(InteractionType.VIEW, InteractionType.ADD_TO_CART, InteractionType.PURCHASE);
        // ... and forwarded to the engine asynchronously with its weight
        String engineUrl = "/api/v1/users/shop-" + userId + "/interactions";
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            ENGINE.verify(3, postRequestedFor(urlPathMatching(engineUrl)).withRequestBody(containing("i00010")));
            ENGINE.verify(postRequestedFor(urlPathMatching(engineUrl)).withRequestBody(
                    equalToJson("{\"item_id\":\"i00010\",\"weight\":5.0,\"event_type\":\"purchase\"}")));
        });

        // 4. cancel releases the stock
        long orderId = order.get("id").asLong();
        var cancelled = postJson("/api/orders/" + orderId + "/cancel", token, Map.of(), 200);
        assertThat(cancelled.get("status").asText()).isEqualTo("CANCELLED");
        assertThat(productRepository.findById(productId).orElseThrow().getStock()).isEqualTo(initialStock);
    }

    @Test
    void checkoutStillWorksWhenTheEngineIsDown() throws Exception {
        ENGINE.resetAll();
        ENGINE.stubFor(post(urlPathMatching("/api/v1/users/.*/interactions")).willReturn(aResponse().withStatus(500)));
        String token = registerCustomer();
        long productId = productRepository.findAllBySkuIn(List.of("i00011")).getFirst().getId();

        postJson("/api/cart/items", token, Map.of("productId", productId, "quantity", 1), 200);
        var order = postJson("/api/orders", token, Map.of(), 201);

        assertThat(order.get("status").asText()).isEqualTo("PLACED");
    }

    @Test
    void cannotBuyMoreThanTheStock() throws Exception {
        String token = registerCustomer();
        var product = productRepository.findAllBySkuIn(List.of("i00012")).getFirst();

        assertThat(product.getStock()).as("seeded stock of i00012").isEqualTo(76);

        var problem = postJson("/api/cart/items", token,
                Map.of("productId", product.getId(), "quantity", product.getStock() + 1), 422);

        assertThat(problem.get("detail").asText()).contains("Not enough stock");
    }

    @Test
    void emptyCartCannotBeCheckedOut() throws Exception {
        var problem = postJson("/api/orders", registerCustomer(), Map.of(), 422);

        assertThat(problem.get("detail").asText()).isEqualTo("Cart is empty");
    }

    @Test
    void someoneElsesOrderIsNotVisible() throws Exception {
        String alice = registerCustomer();
        String bob = registerCustomer();
        long productId = productRepository.findAllBySkuIn(List.of("i00013")).getFirst().getId();
        postJson("/api/cart/items", alice, Map.of("productId", productId, "quantity", 1), 200);
        long orderId = postJson("/api/orders", alice, Map.of(), 201).get("id").asLong();

        mvc.perform(get("/api/orders/{id}", orderId).header("Authorization", bearer(bob)))
                .andExpect(status().isNotFound());
    }
}

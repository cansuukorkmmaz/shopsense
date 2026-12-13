package io.github.cansuukorkmmaz.shopsense.it;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.client.WireMock;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.support.IntegrationTest;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RecommendationIT extends IntegrationTest {

    @Autowired
    private CircuitBreakerRegistry circuitBreakers;
    @Autowired
    private ProductRepository productRepository;

    @Test
    void personalisedRecommendationsAreMappedToProductsAndCached() throws Exception {
        String token = registerCustomer();
        long userId = userId(token);
        stubRecommendations(userId, "i00005", "i99999", "i00003");

        JsonNode first = recommendations(token, 3);

        assertThat(first.get("source").asText()).isEqualTo("RECOMMENDER");
        assertThat(first.get("strategy").asText()).isEqualTo("personalized");
        assertThat(skus(first)).hasSize(3).startsWith("i00005", "i00003"); // unknown SKU dropped, then topped up
        assertThat(first.get("items").get(0).get("reason").asText()).isEqualTo("Because you liked i00005");
        assertThat(first.get("items").get(2).get("reason").asText()).isEqualTo("Popular in the shop right now");

        JsonNode second = recommendations(token, 2);
        assertThat(skus(second)).containsExactly("i00005", "i00003");
        ENGINE.verify(1, getRequestedFor(urlPathEqualTo("/api/v1/users/shop-" + userId + "/recommendations")));
    }

    @Test
    void newInteractionsInvalidateTheCachedRanking() throws Exception {
        String token = registerCustomer();
        long userId = userId(token);
        stubRecommendations(userId, "i00005");
        ENGINE.stubFor(post(urlPathMatching("/api/v1/users/.*/interactions"))
                .willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json")
                        .withBody("{\"user_id\":\"x\",\"item_id\":\"y\",\"history_size\":1}")));
        recommendations(token, 1);

        long productId = productRepository.findAllBySkuIn(List.of("i00020")).getFirst().getId();
        postJson("/api/cart/items", token, Map.of("productId", productId, "quantity", 1), 200);

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            recommendations(token, 1);
            ENGINE.verify(2, getRequestedFor(urlPathEqualTo("/api/v1/users/shop-" + userId + "/recommendations")));
        });
    }

    @Test
    void fallsBackToPopularProductsWhenTheEngineFails() throws Exception {
        String token = registerCustomer();
        ENGINE.stubFor(WireMock.get(urlPathMatching("/api/v1/users/.*/recommendations")).willReturn(aResponse().withStatus(500)));

        JsonNode response = recommendations(token, 5);

        assertThat(response.get("source").asText()).isEqualTo("FALLBACK");
        assertThat(response.get("items")).hasSize(5);
        assertThat(response.get("items").get(0).get("reason").asText()).isEqualTo("Popular in the shop right now");
    }

    @Test
    void circuitOpensAfterRepeatedFailuresAndStopsCallingTheEngine() throws Exception {
        String token = registerCustomer();
        ENGINE.stubFor(WireMock.get(urlPathMatching("/api/v1/users/.*/recommendations"))
                .willReturn(aResponse().withStatus(503)));
        CircuitBreaker breaker = circuitBreakers.circuitBreaker("recommender");

        for (int i = 0; i < 3; i++) { // 3 requests x 2 attempts (retry) = 6 failed calls >= minimum of 5
            assertThat(recommendations(token, 3).get("source").asText()).isEqualTo("FALLBACK");
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        int callsSoFar = ENGINE.findAll(getRequestedFor(urlPathMatching("/api/v1/users/.*/recommendations"))).size();
        assertThat(recommendations(token, 3).get("source").asText()).isEqualTo("FALLBACK");
        assertThat(ENGINE.findAll(getRequestedFor(urlPathMatching("/api/v1/users/.*/recommendations"))))
                .hasSize(callsSoFar);
    }

    @Test
    void slowEngineTimesOutAndFallsBack() throws Exception {
        String token = registerCustomer();
        ENGINE.stubFor(WireMock.get(urlPathMatching("/api/v1/users/.*/recommendations"))
                .willReturn(okJson("{\"items\": []}").withFixedDelay(2_000)));

        long start = System.nanoTime();
        JsonNode response = recommendations(token, 3);

        assertThat(response.get("source").asText()).isEqualTo("FALLBACK");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1_900));
    }

    @Test
    void similarProductsComeFromTheEngineOrTheSameCategory() throws Exception {
        long productId = productRepository.findAllBySkuIn(List.of("i00001")).getFirst().getId();
        ENGINE.stubFor(WireMock.get(urlPathEqualTo("/api/v1/items/i00001/similar")).willReturn(okJson("""
                {"item_id": "i00001", "method": "hybrid", "items": [
                  {"item_id": "i00001", "title": "self", "score": 1.0},
                  {"item_id": "i00007", "title": "x", "score": 0.8,
                   "explanation": {"dominant_signal": "content", "message": "Similar to The Last Machine"}}]}
                """)));

        JsonNode fromEngine = read(mvc.perform(get("/api/products/{id}/similar", productId).param("k", "1"))
                .andExpect(status().isOk()));
        assertThat(fromEngine.get("source").asText()).isEqualTo("RECOMMENDER");
        assertThat(skus(fromEngine)).containsExactly("i00007");

        ENGINE.resetAll();
        mvc.perform(get("/api/products/{id}/similar", productId).param("k", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("FALLBACK"))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].product.category.slug").value("sci-fi"));
    }

    @Test
    void popularProductsArePublic() throws Exception {
        mvc.perform(get("/api/recommendations/popular").param("k", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(4));
        mvc.perform(get("/api/recommendations/popular").param("k", "0"))
                .andExpect(status().isBadRequest());
    }

    private long userId(String token) throws Exception {
        return read(mvc.perform(get("/api/users/me").header("Authorization", bearer(token)))).get("id").asLong();
    }

    private JsonNode recommendations(String token, int k) throws Exception {
        return read(mvc.perform(get("/api/recommendations").param("k", String.valueOf(k))
                .header("Authorization", bearer(token))).andExpect(status().isOk()));
    }

    private static void stubRecommendations(long userId, String... itemIds) {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < itemIds.length; i++) {
            if (i > 0) {
                items.append(',');
            }
            items.append("""
                    {"item_id": "%s", "title": "t", "categories": [], "score": %.2f, "contributions": {},
                     "explanation": {"dominant_signal": "collaborative", "message": "Because you liked %s"}}
                    """.formatted(itemIds[i], 0.9 - i * 0.1, itemIds[i]));
        }
        ENGINE.stubFor(WireMock.get(urlPathEqualTo("/api/v1/users/shop-" + userId + "/recommendations"))
                .willReturn(okJson("""
                        {"user_id": "shop-%d", "strategy": "personalized", "history_size": 4, "k": 60, "items": [%s]}
                        """.formatted(userId, items))));
    }

    private static List<String> skus(JsonNode response) {
        return StreamSupport.stream(response.get("items").spliterator(), false)
                .map(item -> item.get("product").get("sku").asText())
                .toList();
    }
}

package io.github.cansuukorkmmaz.shopsense.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.support.IntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

class AdminIT extends IntegrationTest {

    @Autowired
    private ProductRepository productRepository;

    @Test
    void adminManagesTheCatalogue() throws Exception {
        String admin = loginAdmin();
        postJson("/api/categories", admin, Map.of("name", "Board Games"), 201);
        postJson("/api/categories", admin, Map.of("name", "board games"), 409);

        Map<String, Object> product = new HashMap<>(Map.of("sku", "bg-001", "name", "Catan", "description", "Trade",
                "price", "899.90", "stock", 3, "categorySlug", "board-games"));
        var created = postJson("/api/products", admin, product, 201);
        long id = created.get("id").asLong();
        assertThat(created.get("category").get("name").asText()).isEqualTo("Board Games");
        postJson("/api/products", admin, product, 409); // duplicate SKU

        product.put("price", "799.90");
        mvc.perform(put("/api/products/{id}", id).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(product)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.price").value(799.90));

        product.put("sku", "changed");
        mvc.perform(put("/api/products/{id}", id).header("Authorization", bearer(admin))
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(product)))
                .andExpect(status().isUnprocessableEntity());

        mvc.perform(delete("/api/products/{id}", id).header("Authorization", bearer(admin)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/products/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void invalidProductIsRejected() throws Exception {
        var problem = postJson("/api/products", loginAdmin(),
                Map.of("sku", "bad sku!", "name", "", "price", "-1", "stock", -5, "categorySlug", "drama"), 400);

        assertThat(problem.get("errors").fieldNames()).toIterable()
                .contains("sku", "name", "price", "stock");
    }

    @Test
    void adminMovesOrdersThroughTheirLifecycle() throws Exception {
        String customer = registerCustomer();
        long productId = productRepository.findAllBySkuIn(List.of("i00030")).getFirst().getId();
        postJson("/api/cart/items", customer, Map.of("productId", productId, "quantity", 1), 200);
        long orderId = postJson("/api/orders", customer, Map.of(), 201).get("id").asLong();
        String admin = loginAdmin();

        mvc.perform(get("/api/admin/orders").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").isNumber());
        changeStatus(admin, orderId, "SHIPPED").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SHIPPED"));
        changeStatus(admin, orderId, "CANCELLED").andExpect(status().isUnprocessableEntity());
        changeStatus(admin, orderId, "DELIVERED").andExpect(status().isOk());
        postJson("/api/orders/" + orderId + "/cancel", customer, Map.of(), 422);
    }

    @Test
    void actuatorDetailsAreAdminOnly() throws Exception {
        mvc.perform(get("/actuator/circuitbreakers").header("Authorization", bearer(registerCustomer())))
                .andExpect(status().isForbidden());
        mvc.perform(get("/actuator/circuitbreakers").header("Authorization", bearer(loginAdmin())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.circuitBreakers.recommender.state").value("CLOSED"));
    }

    private org.springframework.test.web.servlet.ResultActions changeStatus(String token, long orderId, String status)
            throws Exception {
        return mvc.perform(patch("/api/admin/orders/{id}/status", orderId).header("Authorization", bearer(token))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }
}

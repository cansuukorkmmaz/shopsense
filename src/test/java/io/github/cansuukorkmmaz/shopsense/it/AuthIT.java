package io.github.cansuukorkmmaz.shopsense.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.cansuukorkmmaz.shopsense.support.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

class AuthIT extends IntegrationTest {

    @Test
    void registerLoginAndReadProfile() throws Exception {
        var registered = postJson("/api/auth/register", null,
                Map.of("email", "Cansu.K@Example.com", "password", "Passw0rd!", "fullName", "Cansu"), 201);
        assertThat(registered.get("tokenType").asText()).isEqualTo("Bearer");
        assertThat(registered.get("user").get("email").asText()).isEqualTo("cansu.k@example.com");
        assertThat(registered.get("user").get("role").asText()).isEqualTo("CUSTOMER");

        var login = postJson("/api/auth/login", null,
                Map.of("email", "cansu.k@example.com", "password", "Passw0rd!"), 200);

        mvc.perform(get("/api/users/me").header("Authorization", bearer(login.get("accessToken").asText())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("cansu.k@example.com"))
                .andExpect(jsonPath("$.fullName").value("Cansu"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void duplicateEmailIsAConflict() throws Exception {
        var body = Map.of("email", "dupe@example.com", "password", "Passw0rd!", "fullName", "Dupe");
        postJson("/api/auth/register", null, body, 201);

        var problem = postJson("/api/auth/register", null, body, 409);
        assertThat(problem.get("detail").asText()).contains("already registered");
    }

    @Test
    void wrongPasswordIsUnauthorized() throws Exception {
        postJson("/api/auth/login", null, Map.of("email", ADMIN_EMAIL, "password", "wrong-password"), 401);
    }

    @Test
    void invalidRegistrationReturnsFieldErrors() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\",\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists())
                .andExpect(jsonPath("$.errors.fullName").exists());
    }

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        mvc.perform(get("/api/cart"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get("/api/cart").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customersCannotUseAdminEndpoints() throws Exception {
        String token = registerCustomer();

        mvc.perform(get("/api/admin/orders").header("Authorization", bearer(token)))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/categories").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Nope\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void publicEndpointsAndApiDocsAreReachableWithoutToken() throws Exception {
        mvc.perform(get("/api/products")).andExpect(status().isOk());
        mvc.perform(get("/api/categories")).andExpect(status().isOk());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("ShopSense API"));
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}

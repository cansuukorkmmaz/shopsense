package io.github.cansuukorkmmaz.shopsense.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class for integration tests: the full application against real PostgreSQL and Redis
 * (Testcontainers) and a WireMock stand-in for the recommendation engine.
 *
 * <p>Containers are started once per JVM and shared by all test classes, so the Spring context
 * is cached as well. Tests isolate themselves by registering fresh users.
 */
@SpringBootTest(properties = {
        "shopsense.seed.admin-email=" + IntegrationTest.ADMIN_EMAIL,
        "shopsense.seed.admin-password=" + IntegrationTest.ADMIN_PASSWORD,
        "shopsense.security.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
        "shopsense.recommender.read-timeout=500ms",
        "resilience4j.circuitbreaker.instances.recommender.wait-duration-in-open-state=60s",
        "resilience4j.retry.instances.recommender.wait-duration=10ms"
})
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    public static final String ADMIN_EMAIL = "admin@shopsense.test";
    public static final String ADMIN_PASSWORD = "Admin-Test-Pass1";

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:17-alpine"));

    @ServiceConnection(name = "redis")
    static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

    protected static final WireMockServer ENGINE = new WireMockServer(WireMockConfiguration.options().dynamicPort());

    static {
        POSTGRES.start();
        REDIS.start();
        ENGINE.start();
    }

    @DynamicPropertySource
    static void recommenderUrl(DynamicPropertyRegistry registry) {
        registry.add("shopsense.recommender.base-url", ENGINE::baseUrl);
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    private CircuitBreakerRegistry circuitBreakers;
    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void resetCollaborators() {
        ENGINE.resetAll();
        circuitBreakers.circuitBreaker("recommender").reset();
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
    }

    /** Registers a new customer and returns its access token. */
    protected String registerCustomer() throws Exception {
        String email = "customer-" + UUID.randomUUID() + "@example.com";
        JsonNode body = postJson("/api/auth/register", null,
                Map.of("email", email, "password", "Passw0rd!", "fullName", "Test Customer"), 201);
        return body.get("accessToken").asText();
    }

    protected String loginAdmin() throws Exception {
        return postJson("/api/auth/login", null, Map.of("email", ADMIN_EMAIL, "password", ADMIN_PASSWORD), 200)
                .get("accessToken").asText();
    }

    protected JsonNode postJson(String url, String token, Object body, int expectedStatus) throws Exception {
        var request = post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        String response = mvc.perform(request).andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return response.isEmpty() ? json.nullNode() : json.readTree(response);
    }

    protected JsonNode read(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }
}

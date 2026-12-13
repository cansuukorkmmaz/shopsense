package io.github.cansuukorkmmaz.shopsense.recommendation;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

/** Tests the HTTP mapping of the client against a stubbed engine (no Spring context, no resilience aspects). */
class RecommenderClientTest {

    @RegisterExtension
    static WireMockExtension engine = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private RecommenderClient client;

    @BeforeEach
    void setUp() {
        var properties = new RecommenderProperties(URI.create(engine.baseUrl()), "secret-key",
                Duration.ofMillis(500), Duration.ofMillis(1500), "shop-", 0);
        RestClient restClient = new RecommenderClientConfig().recommenderRestClient(RestClient.builder(), properties);
        client = new RecommenderClient(restClient);
    }

    @Test
    void parsesRecommendationsAndSendsTheApiKey() {
        engine.stubFor(get(urlPathEqualTo("/api/v1/users/shop-1/recommendations"))
                .withQueryParam("k", equalTo("5"))
                .withHeader("X-API-Key", equalTo("secret-key"))
                .willReturn(okJson("""
                        {"user_id": "shop-1", "strategy": "cold_start", "history_size": 0, "k": 5,
                         "items": [{"item_id": "i00042", "title": "The Quiet Orbit", "categories": ["Sci-Fi"],
                                    "score": 0.87, "contributions": {"popularity": 1.0},
                                    "explanation": {"dominant_signal": "popularity", "message": "Popular right now"}}]}
                        """)));

        var response = client.recommendForUser("shop-1", 5);

        assertThat(response.strategy()).isEqualTo("cold_start");
        assertThat(response.items()).singleElement().satisfies(item -> {
            assertThat(item.itemId()).isEqualTo("i00042");
            assertThat(item.score()).isEqualTo(0.87);
            assertThat(item.explanation().message()).isEqualTo("Popular right now");
        });
    }

    @Test
    void postsInteractionsAsSnakeCaseJson() {
        engine.stubFor(post(urlPathEqualTo("/api/v1/users/shop-1/interactions"))
                .willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json")
                        .withBody("{\"user_id\":\"shop-1\",\"item_id\":\"i00001\",\"history_size\":1}")));

        client.sendInteraction("shop-1", "i00001", 5.0, "purchase");

        engine.verify(postRequestedFor(urlPathEqualTo("/api/v1/users/shop-1/interactions"))
                .withRequestBody(equalToJson("{\"item_id\":\"i00001\",\"weight\":5.0,\"event_type\":\"purchase\"}")));
    }

    @Test
    void unknownItemMapsToNotFound() {
        engine.stubFor(get(urlPathEqualTo("/api/v1/items/i99999/similar"))
                .willReturn(aResponse().withStatus(404).withBody("{\"detail\":\"Unknown item: i99999\"}")));

        assertThatThrownBy(() -> client.similarItems("i99999", 5))
                .isInstanceOf(RecommenderClientException.NotFound.class);
    }

    @Test
    void serverErrorsMapToUnavailable() {
        engine.stubFor(get(urlPathEqualTo("/api/v1/users/shop-1/recommendations"))
                .willReturn(aResponse().withStatus(503).withBody("{\"detail\":\"unavailable\"}")));

        assertThatThrownBy(() -> client.recommendForUser("shop-1", 5))
                .isInstanceOf(RecommenderClientException.Unavailable.class)
                .hasMessageContaining("503");
    }

    @Test
    void slowResponsesTimeOut() {
        engine.stubFor(get(urlPathEqualTo("/api/v1/users/shop-1/recommendations"))
                .willReturn(okJson("{\"items\": []}").withFixedDelay(3_000)));

        assertThatThrownBy(() -> client.recommendForUser("shop-1", 5))
                .isInstanceOf(RecommenderClientException.Unavailable.class);
    }

    @Test
    void unreachableEngineMapsToUnavailable() {
        var properties = new RecommenderProperties(URI.create("http://127.0.0.1:1"), null,
                Duration.ofMillis(200), Duration.ofMillis(200), "shop-", 0);
        var unreachable = new RecommenderClient(
                new RecommenderClientConfig().recommenderRestClient(RestClient.builder(), properties));

        assertThatThrownBy(() -> unreachable.recommendForUser("shop-1", 5))
                .isInstanceOf(RecommenderClientException.Unavailable.class);
    }
}

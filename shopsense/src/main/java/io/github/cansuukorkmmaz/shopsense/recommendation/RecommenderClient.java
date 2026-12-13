package io.github.cansuukorkmmaz.shopsense.recommendation;

import io.github.cansuukorkmmaz.shopsense.recommendation.EngineDtos.InteractionRequest;
import io.github.cansuukorkmmaz.shopsense.recommendation.EngineDtos.RecommendationResponse;
import io.github.cansuukorkmmaz.shopsense.recommendation.EngineDtos.SimilarItemsResponse;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * HTTP client for the hybrid-recommendation-engine microservice.
 *
 * <p>Every call goes through the {@code recommender} circuit breaker and retry (configured in
 * {@code application.yml}). When the engine keeps failing the breaker opens and calls fail fast
 * with {@code CallNotPermittedException}, so a slow or dead engine cannot tie up request threads.
 * Callers decide what to do on failure (see {@link RecommendationService}).
 */
@Component
public class RecommenderClient {

    static final String INSTANCE = "recommender";

    private final RestClient restClient;

    public RecommenderClient(@Qualifier("recommenderRestClient") RestClient restClient) {
        this.restClient = restClient;
    }

    @CircuitBreaker(name = INSTANCE)
    @Retry(name = INSTANCE)
    public RecommendationResponse recommendForUser(String engineUserId, int k) {
        return call("recommendations for " + engineUserId, () -> restClient.get()
                .uri(uri -> uri.path("/api/v1/users/{userId}/recommendations")
                        .queryParam("k", k)
                        .queryParam("exclude_seen", true)
                        .build(engineUserId))
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(RecommendationResponse.class));
    }

    @CircuitBreaker(name = INSTANCE)
    @Retry(name = INSTANCE)
    public SimilarItemsResponse similarItems(String itemId, int k) {
        return call("similar items for " + itemId, () -> restClient.get()
                .uri(uri -> uri.path("/api/v1/items/{itemId}/similar")
                        .queryParam("k", k)
                        .queryParam("method", "hybrid")
                        .build(itemId))
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(SimilarItemsResponse.class));
    }

    @CircuitBreaker(name = INSTANCE)
    @Retry(name = INSTANCE)
    public void sendInteraction(String engineUserId, String itemId, double weight, String eventType) {
        call("interaction for " + engineUserId, () -> restClient.post()
                .uri("/api/v1/users/{userId}/interactions", engineUserId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new InteractionRequest(itemId, weight, eventType))
                .retrieve()
                .toBodilessEntity());
    }

    private static <T> T call(String description, Supplier<T> request) {
        try {
            T body = request.get();
            if (body == null) {
                throw new RecommenderClientException.Unavailable("Empty response for " + description, null);
            }
            return body;
        } catch (RestClientResponseException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new RecommenderClientException.NotFound("Recommender returned 404 for " + description);
            }
            throw new RecommenderClientException.Unavailable(
                    "Recommender returned " + e.getStatusCode().value() + " for " + description, e);
        } catch (RestClientException e) {
            throw new RecommenderClientException.Unavailable("Recommender call failed for " + description, e);
        }
    }
}

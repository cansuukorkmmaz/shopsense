package io.github.cansuukorkmmaz.shopsense.recommendation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Wire format of the hybrid-recommendation-engine REST API (snake_case JSON). */
public final class EngineDtos {

    private EngineDtos() {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Explanation(@JsonProperty("dominant_signal") String dominantSignal, String message) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(@JsonProperty("item_id") String itemId, String title, double score,
                       Explanation explanation) {
    }

    /** {@code GET /api/v1/users/{id}/recommendations}; strategy is {@code personalized} or {@code cold_start}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecommendationResponse(@JsonProperty("user_id") String userId, String strategy,
                                         @JsonProperty("history_size") int historySize, List<Item> items) {
    }

    /** {@code GET /api/v1/items/{id}/similar}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SimilarItemsResponse(@JsonProperty("item_id") String itemId, String method, List<Item> items) {
    }

    /** {@code POST /api/v1/users/{id}/interactions}. */
    public record InteractionRequest(@JsonProperty("item_id") String itemId, double weight,
                                     @JsonProperty("event_type") String eventType) {
    }
}

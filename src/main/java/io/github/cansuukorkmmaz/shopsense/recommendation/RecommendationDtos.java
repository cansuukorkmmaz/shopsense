package io.github.cansuukorkmmaz.shopsense.recommendation;

import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public final class RecommendationDtos {

    private RecommendationDtos() {
    }

    public enum Source {
        /** Ranked by the hybrid recommendation engine. */
        RECOMMENDER,
        /** The engine was unavailable (or the circuit is open); popular / same-category products are served. */
        FALLBACK
    }

    public record RecommendedProduct(
            ProductResponse product,
            @Schema(description = "Engine relevance score in [0, 1]; absent for fallback items") Double score,
            @Schema(example = "People who liked 'The Silent Harbor' also liked this") String reason) {
    }

    public record RecommendationResponse(
            Source source,
            @Schema(description = "Engine strategy: personalized or cold_start (absent for fallback)",
                    example = "personalized") String strategy,
            List<RecommendedProduct> items) {

        public RecommendationResponse limit(int k) {
            return items.size() <= k ? this : new RecommendationResponse(source, strategy, List.copyOf(items.subList(0, k)));
        }
    }
}

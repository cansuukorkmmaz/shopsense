package io.github.cansuukorkmmaz.shopsense.recommendation;

import io.github.cansuukorkmmaz.shopsense.auth.AuthenticatedUser;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.RecommendationResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@Tag(name = "Recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping("/api/recommendations")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Personalised recommendations for the signed-in user",
            description = "Ranked by the hybrid recommendation engine. If the engine is unavailable the "
                    + "response falls back to popular products and `source` is `FALLBACK`.")
    public RecommendationResponse forMe(@AuthenticationPrincipal AuthenticatedUser user,
                                        @RequestParam(defaultValue = "10") @Min(1) @Max(RecommendationService.MAX_K) int k) {
        return recommendationService.forUser(user.id(), k);
    }

    @GetMapping("/api/recommendations/popular")
    @Operation(summary = "Popular products (no sign-in needed)")
    public RecommendationResponse popular(
            @RequestParam(defaultValue = "10") @Min(1) @Max(PopularProductService.POOL_SIZE) int k) {
        return recommendationService.popular(k);
    }

    @GetMapping("/api/products/{id}/similar")
    @Operation(summary = "Products similar to the given product (\"customers also liked\")")
    public RecommendationResponse similar(@PathVariable Long id,
                                          @RequestParam(defaultValue = "10") @Min(1) @Max(RecommendationService.MAX_K) int k) {
        return recommendationService.similarTo(id, k);
    }
}

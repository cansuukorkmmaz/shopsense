package io.github.cansuukorkmmaz.shopsense.catalog;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CategoryResponse(Long id, String name, String slug) {

        public static CategoryResponse from(Category category) {
            return new CategoryResponse(category.getId(), category.getName(), category.getSlug());
        }
    }

    public record CategoryRequest(@Schema(example = "Documentary") @NotBlank @Size(max = 80) String name) {
    }

    public record ProductResponse(Long id, String sku, String name, String description, BigDecimal price,
                                  int stock, boolean active, CategoryResponse category) {

        public static ProductResponse from(Product product) {
            return new ProductResponse(product.getId(), product.getSku(), product.getName(),
                    product.getDescription(), product.getPrice(), product.getStock(), product.isActive(),
                    CategoryResponse.from(product.getCategory()));
        }
    }

    public record ProductRequest(
            @Schema(example = "i00501", description = "Also the item ID in the recommendation engine")
            @NotBlank @Size(max = 64) @Pattern(regexp = "^[A-Za-z0-9_.:\\-]+$") String sku,
            @Schema(example = "The Quiet Lantern") @NotBlank @Size(max = 200) String name,
            @Size(max = 5000) String description,
            @Schema(example = "129.90") @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2)
            BigDecimal price,
            @Schema(example = "25") @Min(0) int stock,
            @Schema(example = "drama") @NotBlank String categorySlug,
            @Schema(example = "true") Boolean active) {
    }
}

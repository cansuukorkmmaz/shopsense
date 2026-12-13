package io.github.cansuukorkmmaz.shopsense.catalog;

import io.github.cansuukorkmmaz.shopsense.auth.AuthenticatedUser;
import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductRequest;
import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductResponse;
import io.github.cansuukorkmmaz.shopsense.common.PageResponse;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionService;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
@Tag(name = "Products")
public class ProductController {

    private final ProductService productService;
    private final InteractionService interactionService;

    public ProductController(ProductService productService, InteractionService interactionService) {
        this.productService = productService;
        this.interactionService = interactionService;
    }

    @GetMapping
    @Operation(summary = "Search the catalogue", description = "Sort with e.g. `sort=price,asc` or `sort=name`.")
    public PageResponse<ProductResponse> search(
            @Parameter(description = "Case-insensitive name search") @RequestParam(required = false) String q,
            @Parameter(description = "Category slug, e.g. sci-fi") @RequestParam(required = false) String category,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
        return productService.search(q, category, minPrice, maxPrice, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Product details",
            description = "When called with a token, the view is recorded and sent to the recommender.")
    public ProductResponse get(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser user) {
        Product product = productService.findActive(id);
        if (user != null) {
            interactionService.record(user.id(), product, InteractionType.VIEW);
        }
        return ProductResponse.from(product);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Create a product (admin)")
    public ProductResponse create(@Valid @RequestBody ProductRequest request) {
        return productService.create(request);
    }

    @PutMapping("/{id}")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Update a product (admin)")
    public ProductResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest request) {
        return productService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Deactivate a product (admin, soft delete)")
    public void delete(@PathVariable Long id) {
        productService.deactivate(id);
    }
}

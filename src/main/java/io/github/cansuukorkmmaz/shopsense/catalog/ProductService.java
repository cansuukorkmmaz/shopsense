package io.github.cansuukorkmmaz.shopsense.catalog;

import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.CategoryRequest;
import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.CategoryResponse;
import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductRequest;
import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductResponse;
import io.github.cansuukorkmmaz.shopsense.common.ApiException;
import io.github.cansuukorkmmaz.shopsense.common.PageResponse;
import io.github.cansuukorkmmaz.shopsense.common.Slugs;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductService(ProductRepository productRepository, CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> search(String query, String categorySlug, BigDecimal minPrice,
                                                BigDecimal maxPrice, Pageable pageable) {
        List<Specification<Product>> filters = Stream.of(
                        ProductSpecifications.isActive(),
                        ProductSpecifications.nameContains(query),
                        ProductSpecifications.inCategory(categorySlug),
                        ProductSpecifications.priceAtLeast(minPrice),
                        ProductSpecifications.priceAtMost(maxPrice))
                .filter(Objects::nonNull)
                .toList();
        return PageResponse.from(productRepository.findAll(Specification.allOf(filters), pageable)
                .map(ProductResponse::from));
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return ProductResponse.from(findActive(id));
    }

    /** Loads an active product (with its category) or fails with 404. */
    @Transactional(readOnly = true)
    public Product findActive(Long id) {
        return productRepository.findWithCategoryById(id)
                .filter(Product::isActive)
                .orElseThrow(() -> ApiException.notFound("Product", id));
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        if (productRepository.existsBySku(request.sku())) {
            throw ApiException.conflict("SKU already exists: " + request.sku());
        }
        Product product = new Product(request.sku(), request.name().trim(), request.description(),
                request.price(), request.stock(), category(request.categorySlug()));
        if (Boolean.FALSE.equals(request.active())) {
            product.deactivate();
        }
        return ProductResponse.from(productRepository.save(product));
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = productRepository.findWithCategoryById(id)
                .orElseThrow(() -> ApiException.notFound("Product", id));
        if (!product.getSku().equals(request.sku())) {
            throw ApiException.unprocessable("SKU cannot be changed (it links the product to the recommender)");
        }
        product.update(request.name().trim(), request.description(), request.price(), request.stock(),
                category(request.categorySlug()), request.active() == null || request.active());
        return ProductResponse.from(product);
    }

    /** Soft delete: past orders keep referencing the product, it just disappears from the shop. */
    @Transactional
    public void deactivate(Long id) {
        productRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Product", id))
                .deactivate();
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> categories() {
        return categoryRepository.findAllByOrderByNameAsc().stream().map(CategoryResponse::from).toList();
    }

    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        String slug = Slugs.of(request.name());
        if (slug.isEmpty()) {
            throw ApiException.unprocessable("Category name must contain letters or digits");
        }
        if (categoryRepository.existsBySlug(slug)) {
            throw ApiException.conflict("Category already exists: " + slug);
        }
        return CategoryResponse.from(categoryRepository.save(new Category(request.name().trim(), slug)));
    }

    private Category category(String slug) {
        return categoryRepository.findBySlug(slug)
                .orElseThrow(() -> ApiException.unprocessable("Unknown category: " + slug));
    }
}

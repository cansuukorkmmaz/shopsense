package io.github.cansuukorkmmaz.shopsense.recommendation;

import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductResponse;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductService;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.RecommendationResponse;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.RecommendedProduct;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.Source;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/**
 * Combines the engine's ranking with the shop's own catalogue rules.
 *
 * <ul>
 *   <li>Engine item IDs are mapped to products by SKU; inactive or out-of-stock products are dropped.</li>
 *   <li>If the engine fails, times out or its circuit is open, the response degrades to popular
 *       (or same-category) products instead of failing, marked with {@code source = FALLBACK}.</li>
 *   <li>Short engine lists are topped up with popular products so clients always get {@code k} items
 *       when the catalogue allows it.</li>
 * </ul>
 *
 * <p>Methods are deliberately not transactional: no database connection is held while waiting
 * for the engine over HTTP.
 */
@Service
public class RecommendationService {

    public static final int MAX_K = 50;
    static final String POPULAR_REASON = "Popular in the shop right now";
    static final String SAME_CATEGORY_REASON = "More from the same category";

    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);

    private final RecommenderClient client;
    private final RecommenderProperties properties;
    private final RecommendationCache cache;
    private final PopularProductService popularProducts;
    private final ProductRepository productRepository;
    private final ProductService productService;

    public RecommendationService(RecommenderClient client, RecommenderProperties properties,
                                 RecommendationCache cache, PopularProductService popularProducts,
                                 ProductRepository productRepository, ProductService productService) {
        this.client = client;
        this.properties = properties;
        this.cache = cache;
        this.popularProducts = popularProducts;
        this.productRepository = productRepository;
        this.productService = productService;
    }

    /** Personalised recommendations for a signed-in user. */
    public RecommendationResponse forUser(Long userId, int k) {
        RecommendationResponse ranked = cache.get(userId).orElse(null);
        if (ranked == null) {
            try {
                EngineDtos.RecommendationResponse engine =
                        client.recommendForUser(properties.engineUserId(userId), MAX_K + properties.candidateOverfetch());
                ranked = new RecommendationResponse(Source.RECOMMENDER, engine.strategy(), toProducts(engine.items()));
                cache.put(userId, ranked);
            } catch (RuntimeException e) {
                log.warn("Recommender unavailable for user {}, serving popular products: {}", userId, e.toString());
                return popular(k, Set.of(), Source.FALLBACK);
            }
        }
        return topUp(ranked, k, Set.of());
    }

    /** "Customers also liked" for a product page; falls back to the same category. */
    public RecommendationResponse similarTo(Long productId, int k) {
        Product product = productService.findActive(productId);
        try {
            EngineDtos.SimilarItemsResponse engine =
                    client.similarItems(product.getSku(), k + properties.candidateOverfetch());
            List<RecommendedProduct> items = toProducts(engine.items()).stream()
                    .filter(r -> !r.product().id().equals(productId))
                    .toList();
            return topUp(new RecommendationResponse(Source.RECOMMENDER, engine.method(), items), k, Set.of(productId));
        } catch (RuntimeException e) {
            log.warn("Recommender unavailable for similar items of {}, serving same category: {}", productId, e.toString());
            List<RecommendedProduct> items = productRepository
                    .findPurchasableInCategory(product.getCategory().getId(), productId, PageRequest.of(0, k))
                    .stream()
                    .map(p -> new RecommendedProduct(ProductResponse.from(p), null, SAME_CATEGORY_REASON))
                    .toList();
            return topUp(new RecommendationResponse(Source.FALLBACK, null, items), k, Set.of(productId));
        }
    }

    /** Popular products, for anonymous visitors or as a fallback. */
    public RecommendationResponse popular(int k) {
        return popular(k, Set.of(), Source.FALLBACK);
    }

    private RecommendationResponse popular(int k, Set<Long> excluded, Source source) {
        List<RecommendedProduct> items = popularProducts.popularProducts().stream()
                .filter(p -> !excluded.contains(p.id()))
                .limit(k)
                .map(p -> new RecommendedProduct(p, null, POPULAR_REASON))
                .toList();
        return new RecommendationResponse(source, null, items);
    }

    /** Keeps the engine order, drops unknown SKUs and products that cannot be bought. */
    private List<RecommendedProduct> toProducts(List<EngineDtos.Item> engineItems) {
        if (engineItems == null || engineItems.isEmpty()) {
            return List.of();
        }
        Map<String, Product> bySku = productRepository
                .findAllBySkuIn(engineItems.stream().map(EngineDtos.Item::itemId).toList())
                .stream()
                .collect(Collectors.toMap(Product::getSku, Function.identity()));
        List<RecommendedProduct> result = new ArrayList<>();
        for (EngineDtos.Item item : engineItems) {
            Product product = bySku.get(item.itemId());
            if (product != null && product.isPurchasable()) {
                String reason = item.explanation() == null ? null : item.explanation().message();
                result.add(new RecommendedProduct(ProductResponse.from(product), item.score(), reason));
            }
        }
        return result;
    }

    private RecommendationResponse topUp(RecommendationResponse ranked, int k, Set<Long> excluded) {
        if (ranked.items().size() >= k) {
            return ranked.limit(k);
        }
        Set<Long> seen = new HashSet<>(excluded);
        ranked.items().forEach(r -> seen.add(r.product().id()));
        List<RecommendedProduct> items = new ArrayList<>(ranked.items());
        popular(k, seen, Source.FALLBACK).items().stream()
                .limit(k - items.size())
                .forEach(items::add);
        return new RecommendationResponse(ranked.source(), ranked.strategy(), items);
    }
}

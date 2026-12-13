package io.github.cansuukorkmmaz.shopsense.recommendation;

import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductResponse;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.config.CacheConfig;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionRepository;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Trending" products computed inside ShopSense, without the engine: the fallback when the
 * recommender is down and the list shown to anonymous visitors. Cached in Redis.
 */
@Service
public class PopularProductService {

    /** Size of the cached list; callers take a prefix of it. */
    public static final int POOL_SIZE = 50;
    static final Duration TRENDING_WINDOW = Duration.ofDays(30);

    private final InteractionRepository interactionRepository;
    private final ProductRepository productRepository;
    private final Clock clock;

    public PopularProductService(InteractionRepository interactionRepository, ProductRepository productRepository,
                                 Clock clock) {
        this.interactionRepository = interactionRepository;
        this.productRepository = productRepository;
        this.clock = clock;
    }

    /**
     * Products ranked by interaction weight over the last 30 days, topped up with the newest
     * purchasable products when there is not enough activity yet (e.g. a fresh installation).
     */
    @Cacheable(cacheNames = CacheConfig.POPULAR_PRODUCTS, key = "'pool'")
    @Transactional(readOnly = true)
    public List<ProductResponse> popularProducts() {
        List<Long> trendingIds = interactionRepository.findTrendingProductIds(
                clock.instant().minus(TRENDING_WINDOW), PageRequest.of(0, POOL_SIZE));
        Map<Long, Product> byId = productRepository.findAllByIdIn(trendingIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));

        Map<Long, ProductResponse> result = new LinkedHashMap<>();
        trendingIds.stream().map(byId::get)
                .filter(p -> p != null && p.isPurchasable())
                .forEach(p -> result.put(p.getId(), ProductResponse.from(p)));
        if (result.size() < POOL_SIZE) {
            for (Product p : productRepository.findNewestPurchasable(PageRequest.of(0, POOL_SIZE * 2))) {
                if (result.size() >= POOL_SIZE) {
                    break;
                }
                result.putIfAbsent(p.getId(), ProductResponse.from(p));
            }
        }
        return new ArrayList<>(result.values());
    }
}

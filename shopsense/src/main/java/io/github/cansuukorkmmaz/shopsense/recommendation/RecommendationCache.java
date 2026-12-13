package io.github.cansuukorkmmaz.shopsense.recommendation;

import io.github.cansuukorkmmaz.shopsense.config.CacheConfig;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.RecommendationResponse;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

/**
 * Per-user cache of the engine's ranked list (in Redis). Entries are evicted as soon as the
 * user produces a new interaction, so fresh behaviour is reflected on the next request.
 * Cache problems never break a request: they are logged and treated as a miss.
 */
@Component
public class RecommendationCache {

    private static final Logger log = LoggerFactory.getLogger(RecommendationCache.class);

    private final CacheManager cacheManager;

    public RecommendationCache(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    public Optional<RecommendationResponse> get(Long userId) {
        try {
            return Optional.ofNullable(cache().get(userId, RecommendationResponse.class));
        } catch (RuntimeException e) {
            log.warn("Recommendation cache read failed: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public void put(Long userId, RecommendationResponse response) {
        try {
            cache().put(userId, response);
        } catch (RuntimeException e) {
            log.warn("Recommendation cache write failed: {}", e.getMessage());
        }
    }

    public void evict(Long userId) {
        try {
            cache().evict(userId);
        } catch (RuntimeException e) {
            log.warn("Recommendation cache eviction failed: {}", e.getMessage());
        }
    }

    private Cache cache() {
        Cache cache = cacheManager.getCache(CacheConfig.RECOMMENDATIONS);
        if (cache == null) {
            throw new IllegalStateException("Cache not configured: " + CacheConfig.RECOMMENDATIONS);
        }
        return cache;
    }
}

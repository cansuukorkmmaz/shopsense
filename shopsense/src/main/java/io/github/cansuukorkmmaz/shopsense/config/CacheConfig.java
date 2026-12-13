package io.github.cansuukorkmmaz.shopsense.config;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.cansuukorkmmaz.shopsense.catalog.CatalogDtos.ProductResponse;
import io.github.cansuukorkmmaz.shopsense.recommendation.RecommendationDtos.RecommendationResponse;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.lang.NonNull;

/**
 * Redis caches with explicit, typed JSON serialisation (readable in {@code redis-cli}, no Java
 * serialisation) and per-cache TTLs. Redis outages degrade to cache misses instead of errors.
 */
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    public static final String RECOMMENDATIONS = "recommendations";
    public static final String POPULAR_PRODUCTS = "popularProducts";

    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    @Bean
    RedisCacheManagerBuilderCustomizer redisCaches(ObjectMapper objectMapper, CacheProperties properties) {
        ObjectMapper mapper = objectMapper.copy();
        JavaType productList = mapper.getTypeFactory().constructCollectionType(List.class, ProductResponse.class);
        return builder -> builder
                .withCacheConfiguration(RECOMMENDATIONS, typed(mapper, mapper.constructType(RecommendationResponse.class),
                        properties.recommendationsTtl()))
                .withCacheConfiguration(POPULAR_PRODUCTS, typed(mapper, productList, properties.popularProductsTtl()));
    }

    private static RedisCacheConfiguration typed(ObjectMapper mapper, JavaType type, Duration ttl) {
        return RedisCacheConfiguration.defaultCacheConfig()
                .prefixCacheNameWith("shopsense:")
                .entryTtl(ttl)
                .disableCachingNullValues()
                .serializeValuesWith(SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(mapper, type)));
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override
            public void handleCacheGetError(@NonNull RuntimeException e, @NonNull Cache cache, @NonNull Object key) {
                log.warn("Cache '{}' read failed, falling through: {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCachePutError(@NonNull RuntimeException e, @NonNull Cache cache, @NonNull Object key,
                                            Object value) {
                log.warn("Cache '{}' write failed: {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCacheEvictError(@NonNull RuntimeException e, @NonNull Cache cache, @NonNull Object key) {
                log.warn("Cache '{}' evict failed: {}", cache.getName(), e.getMessage());
            }

            @Override
            public void handleCacheClearError(@NonNull RuntimeException e, @NonNull Cache cache) {
                log.warn("Cache '{}' clear failed: {}", cache.getName(), e.getMessage());
            }
        };
    }
}

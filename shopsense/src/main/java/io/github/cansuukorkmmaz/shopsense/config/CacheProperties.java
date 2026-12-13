package io.github.cansuukorkmmaz.shopsense.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("shopsense.cache")
public record CacheProperties(Duration recommendationsTtl, Duration popularProductsTtl) {

    public CacheProperties {
        recommendationsTtl = recommendationsTtl == null ? Duration.ofMinutes(2) : recommendationsTtl;
        popularProductsTtl = popularProductsTtl == null ? Duration.ofMinutes(10) : popularProductsTtl;
    }
}

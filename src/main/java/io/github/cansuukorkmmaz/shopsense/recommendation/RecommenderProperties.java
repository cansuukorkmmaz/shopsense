package io.github.cansuukorkmmaz.shopsense.recommendation;

import java.net.URI;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Connection settings for the Python hybrid-recommendation-engine service.
 *
 * @param baseUrl            root URL of the service, e.g. {@code http://recommender:8000}
 * @param apiKey             sent as {@code X-API-Key} when the engine requires one (optional)
 * @param userIdPrefix       namespaces ShopSense users inside the engine ({@code shop-42})
 * @param candidateOverfetch extra candidates requested to survive stock / availability filtering
 */
@ConfigurationProperties("shopsense.recommender")
public record RecommenderProperties(URI baseUrl, String apiKey, Duration connectTimeout, Duration readTimeout,
                                    String userIdPrefix, int candidateOverfetch) {

    public RecommenderProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(1) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(2) : readTimeout;
        userIdPrefix = userIdPrefix == null ? "shop-" : userIdPrefix;
        candidateOverfetch = Math.max(0, candidateOverfetch);
    }

    public String engineUserId(Long userId) {
        return userIdPrefix + userId;
    }
}

package io.github.cansuukorkmmaz.shopsense.auth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("shopsense.security.jwt")
public record JwtProperties(String secret, Duration expiration, String issuer) {

    public JwtProperties {
        expiration = expiration == null ? Duration.ofHours(1) : expiration;
        issuer = issuer == null || issuer.isBlank() ? "shopsense" : issuer;
    }
}

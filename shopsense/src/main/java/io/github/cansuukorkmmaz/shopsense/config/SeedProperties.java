package io.github.cansuukorkmmaz.shopsense.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param catalogEnabled load the demo catalogue into an empty database
 * @param adminEmail     admin account created on first start (skipped if blank)
 * @param adminPassword  its password; a random one is generated and logged once if blank
 */
@ConfigurationProperties("shopsense.seed")
public record SeedProperties(boolean catalogEnabled, String adminEmail, String adminPassword) {
}

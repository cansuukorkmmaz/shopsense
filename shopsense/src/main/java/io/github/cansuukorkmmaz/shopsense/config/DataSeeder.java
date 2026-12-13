package io.github.cansuukorkmmaz.shopsense.config;

import io.github.cansuukorkmmaz.shopsense.catalog.Category;
import io.github.cansuukorkmmaz.shopsense.catalog.CategoryRepository;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.common.Slugs;
import io.github.cansuukorkmmaz.shopsense.user.Role;
import io.github.cansuukorkmmaz.shopsense.user.User;
import io.github.cansuukorkmmaz.shopsense.user.UserRepository;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Prepares a fresh installation: an admin account and the demo catalogue.
 *
 * <p>The demo catalogue ({@code seed/products.csv}) uses the same item IDs as the demo model
 * that the hybrid-recommendation-engine image trains at build time, so recommendations map to
 * real products out of the box. Both steps are idempotent.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);
    private static final String CATALOG_FILE = "seed/products.csv";

    private final SeedProperties properties;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transaction;

    public DataSeeder(SeedProperties properties, UserRepository userRepository, CategoryRepository categoryRepository,
                      ProductRepository productRepository, PasswordEncoder passwordEncoder,
                      TransactionTemplate transaction) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.passwordEncoder = passwordEncoder;
        this.transaction = transaction;
    }

    @Override
    public void run(ApplicationArguments args) {
        transaction.executeWithoutResult(status -> {
            seedAdmin();
            if (properties.catalogEnabled()) {
                seedCatalog();
            }
        });
    }

    private void seedAdmin() {
        if (properties.adminEmail() == null || properties.adminEmail().isBlank()) {
            return;
        }
        String email = properties.adminEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            return;
        }
        String password = properties.adminPassword();
        if (password == null || password.isBlank()) {
            password = randomPassword();
            log.warn("ADMIN_PASSWORD is not set. Generated admin account -> email: {} password: {} "
                    + "(shown once; set ADMIN_PASSWORD to choose your own)", email, password);
        }
        userRepository.save(new User(email, passwordEncoder.encode(password), "Administrator", Role.ADMIN));
        log.info("Created admin user {}", email);
    }

    private void seedCatalog() {
        if (productRepository.count() > 0) {
            return;
        }
        Map<String, Category> categories = new HashMap<>();
        categoryRepository.findAll().forEach(c -> categories.put(c.getSlug(), c));
        List<Product> products = new ArrayList<>();
        for (String[] row : readCatalog()) {
            String categoryName = row[2];
            Category category = categories.computeIfAbsent(Slugs.of(categoryName),
                    slug -> categoryRepository.save(new Category(categoryName, slug)));
            products.add(new Product(row[0], row[1], row[3], new BigDecimal(row[4]), Integer.parseInt(row[5]), category));
        }
        productRepository.saveAll(products);
        log.info("Seeded demo catalogue: {} products in {} categories", products.size(), categories.size());
    }

    private static List<String[]> readCatalog() {
        try (var reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource(CATALOG_FILE).getInputStream(), StandardCharsets.UTF_8))) {
            return reader.lines().skip(1).filter(line -> !line.isBlank()).map(DataSeeder::parseCsvLine).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + CATALOG_FILE, e);
        }
    }

    /** Minimal RFC 4180 parser: handles quoted fields with commas and doubled quotes. */
    static String[] parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString());
        return fields.toArray(String[]::new);
    }

    private static String randomPassword() {
        byte[] bytes = new byte[12];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

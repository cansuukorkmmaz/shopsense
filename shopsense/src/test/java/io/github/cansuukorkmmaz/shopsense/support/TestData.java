package io.github.cansuukorkmmaz.shopsense.support;

import io.github.cansuukorkmmaz.shopsense.catalog.Category;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.user.Role;
import io.github.cansuukorkmmaz.shopsense.user.User;
import java.math.BigDecimal;
import org.springframework.test.util.ReflectionTestUtils;

/** Builds entities with IDs for unit tests (IDs are normally assigned by the database). */
public final class TestData {

    private TestData() {
    }

    public static Category category(long id, String name) {
        Category category = new Category(name, name.toLowerCase());
        ReflectionTestUtils.setField(category, "id", id);
        return category;
    }

    public static Product product(long id, String sku, String price, int stock) {
        Product product = new Product(sku, "Product " + id, "Description", new BigDecimal(price), stock,
                category(1, "Drama"));
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    public static User user(long id, Role role) {
        User user = new User("user" + id + "@example.com", "hash", "User " + id, role);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}

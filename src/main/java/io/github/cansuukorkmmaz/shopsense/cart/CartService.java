package io.github.cansuukorkmmaz.shopsense.cart;

import io.github.cansuukorkmmaz.shopsense.cart.CartDtos.CartResponse;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductService;
import io.github.cansuukorkmmaz.shopsense.common.ApiException;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionService;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionType;
import io.github.cansuukorkmmaz.shopsense.user.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CartService {

    static final int MAX_QUANTITY_PER_PRODUCT = 99;

    private final CartItemRepository cartItemRepository;
    private final ProductService productService;
    private final UserRepository userRepository;
    private final InteractionService interactionService;

    public CartService(CartItemRepository cartItemRepository, ProductService productService,
                       UserRepository userRepository, InteractionService interactionService) {
        this.cartItemRepository = cartItemRepository;
        this.productService = productService;
        this.userRepository = userRepository;
        this.interactionService = interactionService;
    }

    @Transactional(readOnly = true)
    public CartResponse getCart(Long userId) {
        return CartResponse.from(cartItemRepository.findByUserId(userId));
    }

    /** Adds units of a product (merging with an existing line) and records an ADD_TO_CART signal. */
    @Transactional
    public CartResponse addItem(Long userId, Long productId, int quantity) {
        Product product = productService.findActive(productId);
        CartItem item = cartItemRepository.findByUserIdAndProductId(userId, productId).orElse(null);
        int newQuantity = (item == null ? 0 : item.getQuantity()) + quantity;
        checkQuantity(product, newQuantity);
        if (item == null) {
            cartItemRepository.save(new CartItem(userRepository.getReferenceById(userId), product, newQuantity));
        } else {
            item.setQuantity(newQuantity);
        }
        interactionService.record(userId, product, InteractionType.ADD_TO_CART);
        return getCart(userId);
    }

    @Transactional
    public CartResponse updateQuantity(Long userId, Long productId, int quantity) {
        CartItem item = cartItemRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> ApiException.notFound("Cart item for product", productId));
        checkQuantity(item.getProduct(), quantity);
        item.setQuantity(quantity);
        return getCart(userId);
    }

    @Transactional
    public CartResponse removeItem(Long userId, Long productId) {
        CartItem item = cartItemRepository.findByUserIdAndProductId(userId, productId)
                .orElseThrow(() -> ApiException.notFound("Cart item for product", productId));
        cartItemRepository.delete(item);
        return getCart(userId);
    }

    @Transactional
    public void clear(Long userId) {
        cartItemRepository.deleteByUserId(userId);
    }

    private static void checkQuantity(Product product, int quantity) {
        if (quantity > MAX_QUANTITY_PER_PRODUCT) {
            throw ApiException.unprocessable("At most " + MAX_QUANTITY_PER_PRODUCT + " units per product");
        }
        if (!product.isActive() || quantity > product.getStock()) {
            throw ApiException.unprocessable(
                    "Not enough stock for '" + product.getName() + "' (available: " + product.getStock() + ")");
        }
    }
}

package io.github.cansuukorkmmaz.shopsense.order;

import io.github.cansuukorkmmaz.shopsense.cart.CartItem;
import io.github.cansuukorkmmaz.shopsense.cart.CartItemRepository;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.common.ApiException;
import io.github.cansuukorkmmaz.shopsense.common.PageResponse;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionService;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionType;
import io.github.cansuukorkmmaz.shopsense.order.OrderDtos.OrderResponse;
import io.github.cansuukorkmmaz.shopsense.user.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final InteractionService interactionService;

    public OrderService(OrderRepository orderRepository, CartItemRepository cartItemRepository,
                        ProductRepository productRepository, UserRepository userRepository,
                        InteractionService interactionService) {
        this.orderRepository = orderRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.interactionService = interactionService;
    }

    /**
     * Checks out the user's cart in one transaction: locks the product rows, verifies and reserves
     * stock, snapshots prices into the order, empties the cart and records PURCHASE signals.
     * Either everything happens or nothing does.
     */
    @Transactional
    public OrderResponse placeOrder(Long userId) {
        List<Long> productIds = cartItemRepository.findProductIdsByUserId(userId);
        if (productIds.isEmpty()) {
            throw ApiException.unprocessable("Cart is empty");
        }
        // Lock (and load fresh) the product rows before reading the cart lines that reference them.
        Map<Long, Product> locked = productRepository.findAllByIdForUpdate(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        List<CartItem> cart = cartItemRepository.findByUserId(userId);

        Order order = new Order(userRepository.getReferenceById(userId));
        for (CartItem line : cart) {
            Product product = locked.get(line.getProduct().getId());
            if (product == null || !product.isActive()) {
                throw ApiException.unprocessable("'" + line.getProduct().getName() + "' is no longer available");
            }
            product.decreaseStock(line.getQuantity());
            order.addItem(new OrderItem(product, line.getQuantity()));
        }
        Order saved = orderRepository.save(order);
        cartItemRepository.deleteByUserId(userId);
        saved.getItems().forEach(item -> interactionService.record(userId, item.getProduct(), InteractionType.PURCHASE));
        return OrderResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> myOrders(Long userId, Pageable pageable) {
        return PageResponse.from(orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(OrderResponse::from));
    }

    @Transactional(readOnly = true)
    public OrderResponse myOrder(Long userId, Long orderId) {
        return OrderResponse.from(findOwned(userId, orderId));
    }

    /** Customers may cancel orders that have not shipped yet; stock is released. */
    @Transactional
    public OrderResponse cancel(Long userId, Long orderId) {
        Order order = findOwned(userId, orderId);
        transition(order, OrderStatus.CANCELLED);
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> allOrders(Pageable pageable) {
        return PageResponse.from(orderRepository.findAllByOrderByCreatedAtDesc(pageable).map(OrderResponse::from));
    }

    @Transactional
    public OrderResponse updateStatus(Long orderId, OrderStatus status) {
        Order order = orderRepository.findWithItemsById(orderId)
                .orElseThrow(() -> ApiException.notFound("Order", orderId));
        transition(order, status);
        return OrderResponse.from(order);
    }

    private void transition(Order order, OrderStatus target) {
        order.changeStatus(target);
        if (target == OrderStatus.CANCELLED) {
            Map<Long, Product> locked = productRepository
                    .findAllByIdForUpdate(order.getItems().stream().map(i -> i.getProduct().getId()).toList())
                    .stream()
                    .collect(Collectors.toMap(Product::getId, Function.identity()));
            order.getItems().forEach(i -> locked.get(i.getProduct().getId()).increaseStock(i.getQuantity()));
        }
    }

    private Order findOwned(Long userId, Long orderId) {
        return orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> ApiException.notFound("Order", orderId));
    }
}

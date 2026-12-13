package io.github.cansuukorkmmaz.shopsense.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.cansuukorkmmaz.shopsense.cart.CartItem;
import io.github.cansuukorkmmaz.shopsense.cart.CartItemRepository;
import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductRepository;
import io.github.cansuukorkmmaz.shopsense.common.ApiException;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionService;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionType;
import io.github.cansuukorkmmaz.shopsense.order.OrderDtos.OrderResponse;
import io.github.cansuukorkmmaz.shopsense.support.TestData;
import io.github.cansuukorkmmaz.shopsense.user.Role;
import io.github.cansuukorkmmaz.shopsense.user.User;
import io.github.cansuukorkmmaz.shopsense.user.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private CartItemRepository cartItemRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private InteractionService interactionService;
    @InjectMocks
    private OrderService orderService;

    private final User user = TestData.user(7, Role.CUSTOMER);
    private Product book;
    private Product film;

    @BeforeEach
    void setUp() {
        book = TestData.product(1, "i00001", "100.00", 5);
        film = TestData.product(2, "i00002", "49.90", 1);
    }

    @Test
    void placeOrderReservesStockSnapshotsPricesAndClearsCart() {
        givenCart(new CartItem(user, book, 2), new CartItem(user, film, 1));
        when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));

        OrderResponse order = orderService.placeOrder(7L);

        assertThat(order.status()).isEqualTo(OrderStatus.PLACED);
        assertThat(order.totalAmount()).isEqualByComparingTo(new BigDecimal("249.90"));
        assertThat(order.items()).extracting(OrderDtos.OrderItemResponse::quantity).containsExactly(2, 1);
        assertThat(book.getStock()).isEqualTo(3);
        assertThat(film.getStock()).isZero();
        verify(cartItemRepository).deleteByUserId(7L);
        verify(interactionService).record(7L, book, InteractionType.PURCHASE);
        verify(interactionService).record(7L, film, InteractionType.PURCHASE);
    }

    @Test
    void placeOrderFailsWithoutSideEffectsWhenStockIsInsufficient() {
        givenCart(new CartItem(user, book, 2), new CartItem(user, film, 3));

        assertThatThrownBy(() -> orderService.placeOrder(7L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Not enough stock")
                .extracting(e -> ((ApiException) e).getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        verify(orderRepository, never()).save(any());
        verify(cartItemRepository, never()).deleteByUserId(any());
        verify(interactionService, never()).record(any(), any(), any());
    }

    @Test
    void placeOrderRejectsAnEmptyCart() {
        when(cartItemRepository.findProductIdsByUserId(7L)).thenReturn(List.of());

        assertThatThrownBy(() -> orderService.placeOrder(7L))
                .isInstanceOf(ApiException.class)
                .hasMessage("Cart is empty");
    }

    @Test
    void placeOrderRejectsDeactivatedProducts() {
        book.deactivate();
        givenCart(new CartItem(user, book, 1));

        assertThatThrownBy(() -> orderService.placeOrder(7L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("no longer available");
    }

    @Test
    void cancellingReleasesStock() {
        Order order = new Order(user);
        order.addItem(new OrderItem(book, 2));
        when(orderRepository.findByIdAndUserId(10L, 7L)).thenReturn(Optional.of(order));
        when(productRepository.findAllByIdForUpdate(List.of(1L))).thenReturn(List.of(book));

        OrderResponse cancelled = orderService.cancel(7L, 10L);

        assertThat(cancelled.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(book.getStock()).isEqualTo(7);
    }

    @Test
    void shippedOrdersCannotBeCancelled() {
        Order order = new Order(user);
        order.addItem(new OrderItem(book, 1));
        order.changeStatus(OrderStatus.SHIPPED);
        when(orderRepository.findByIdAndUserId(10L, 7L)).thenReturn(Optional.of(order));

        assertThatThrownBy(() -> orderService.cancel(7L, 10L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("cannot go from SHIPPED to CANCELLED");
        verify(productRepository, times(0)).findAllByIdForUpdate(any());
    }

    @Test
    void someoneElsesOrderIsNotFound() {
        when(orderRepository.findByIdAndUserId(eq(10L), eq(8L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderService.myOrder(8L, 10L))
                .isInstanceOf(ApiException.class)
                .extracting(e -> ((ApiException) e).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    private void givenCart(CartItem... items) {
        List<CartItem> cart = List.of(items);
        List<Long> ids = cart.stream().map(ci -> ci.getProduct().getId()).sorted().toList();
        when(cartItemRepository.findProductIdsByUserId(7L)).thenReturn(ids);
        when(productRepository.findAllByIdForUpdate(ids)).thenReturn(cart.stream().map(CartItem::getProduct).toList());
        when(cartItemRepository.findByUserId(7L)).thenReturn(cart);
        when(userRepository.getReferenceById(7L)).thenReturn(user);
    }
}

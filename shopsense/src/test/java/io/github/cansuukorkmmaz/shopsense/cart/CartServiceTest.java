package io.github.cansuukorkmmaz.shopsense.cart;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.cansuukorkmmaz.shopsense.catalog.Product;
import io.github.cansuukorkmmaz.shopsense.catalog.ProductService;
import io.github.cansuukorkmmaz.shopsense.common.ApiException;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionService;
import io.github.cansuukorkmmaz.shopsense.interaction.InteractionType;
import io.github.cansuukorkmmaz.shopsense.support.TestData;
import io.github.cansuukorkmmaz.shopsense.user.Role;
import io.github.cansuukorkmmaz.shopsense.user.User;
import io.github.cansuukorkmmaz.shopsense.user.UserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CartServiceTest {

    @Mock
    private CartItemRepository cartItemRepository;
    @Mock
    private ProductService productService;
    @Mock
    private UserRepository userRepository;
    @Mock
    private InteractionService interactionService;
    @InjectMocks
    private CartService cartService;

    private final User user = TestData.user(3, Role.CUSTOMER);
    private final Product product = TestData.product(1, "i00001", "10.00", 4);

    @Test
    void addingANewProductCreatesALineAndRecordsTheSignal() {
        when(productService.findActive(1L)).thenReturn(product);
        when(cartItemRepository.findByUserIdAndProductId(3L, 1L)).thenReturn(Optional.empty());
        when(userRepository.getReferenceById(3L)).thenReturn(user);

        cartService.addItem(3L, 1L, 2);

        ArgumentCaptor<CartItem> saved = ArgumentCaptor.forClass(CartItem.class);
        verify(cartItemRepository).save(saved.capture());
        assertThat(saved.getValue().getQuantity()).isEqualTo(2);
        verify(interactionService).record(3L, product, InteractionType.ADD_TO_CART);
    }

    @Test
    void addingAnExistingProductMergesQuantities() {
        CartItem existing = new CartItem(user, product, 1);
        when(productService.findActive(1L)).thenReturn(product);
        when(cartItemRepository.findByUserIdAndProductId(3L, 1L)).thenReturn(Optional.of(existing));
        when(cartItemRepository.findByUserId(3L)).thenReturn(List.of(existing));

        var cart = cartService.addItem(3L, 1L, 2);

        assertThat(existing.getQuantity()).isEqualTo(3);
        assertThat(cart.totalQuantity()).isEqualTo(3);
        assertThat(cart.totalAmount()).isEqualByComparingTo("30.00");
        verify(cartItemRepository, never()).save(any());
    }

    @Test
    void cannotAddMoreThanTheStock() {
        CartItem existing = new CartItem(user, product, 3);
        when(productService.findActive(1L)).thenReturn(product);
        when(cartItemRepository.findByUserIdAndProductId(3L, 1L)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> cartService.addItem(3L, 1L, 2))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("available: 4");
        assertThat(existing.getQuantity()).isEqualTo(3);
        verify(interactionService, never()).record(any(), any(), any());
    }

    @Test
    void updatingAMissingLineIsNotFound() {
        when(cartItemRepository.findByUserIdAndProductId(3L, 9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> cartService.updateQuantity(3L, 9L, 1))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not found");
    }
}

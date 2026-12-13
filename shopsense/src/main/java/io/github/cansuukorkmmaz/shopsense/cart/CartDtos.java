package io.github.cansuukorkmmaz.shopsense.cart;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.List;

public final class CartDtos {

    private CartDtos() {
    }

    public record AddCartItemRequest(
            @Schema(example = "1") @NotNull Long productId,
            @Schema(example = "1") @Min(1) @Max(99) int quantity) {
    }

    public record UpdateQuantityRequest(@Schema(example = "2") @Min(1) @Max(99) int quantity) {
    }

    public record CartItemResponse(Long productId, String sku, String name, BigDecimal unitPrice, int quantity,
                                   BigDecimal lineTotal, boolean available) {

        static CartItemResponse from(CartItem item) {
            var p = item.getProduct();
            return new CartItemResponse(p.getId(), p.getSku(), p.getName(), p.getPrice(), item.getQuantity(),
                    item.lineTotal(), p.isActive() && p.getStock() >= item.getQuantity());
        }
    }

    public record CartResponse(List<CartItemResponse> items, int totalQuantity, BigDecimal totalAmount) {

        static CartResponse from(List<CartItem> items) {
            List<CartItemResponse> lines = items.stream().map(CartItemResponse::from).toList();
            return new CartResponse(lines,
                    lines.stream().mapToInt(CartItemResponse::quantity).sum(),
                    lines.stream().map(CartItemResponse::lineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        }
    }
}

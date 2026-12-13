package io.github.cansuukorkmmaz.shopsense.order;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderDtos {

    private OrderDtos() {
    }

    public record OrderItemResponse(Long productId, String productName, BigDecimal unitPrice, int quantity,
                                    BigDecimal lineTotal) {

        static OrderItemResponse from(OrderItem item) {
            return new OrderItemResponse(item.getProduct().getId(), item.getProductName(), item.getUnitPrice(),
                    item.getQuantity(), item.lineTotal());
        }
    }

    public record OrderResponse(Long id, OrderStatus status, BigDecimal totalAmount, List<OrderItemResponse> items,
                                Instant createdAt, Instant updatedAt) {

        static OrderResponse from(Order order) {
            return new OrderResponse(order.getId(), order.getStatus(), order.getTotalAmount(),
                    order.getItems().stream().map(OrderItemResponse::from).toList(),
                    order.getCreatedAt(), order.getUpdatedAt());
        }
    }

    public record UpdateStatusRequest(@Schema(example = "SHIPPED") @NotNull OrderStatus status) {
    }
}

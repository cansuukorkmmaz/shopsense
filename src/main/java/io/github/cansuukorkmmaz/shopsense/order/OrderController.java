package io.github.cansuukorkmmaz.shopsense.order;

import io.github.cansuukorkmmaz.shopsense.auth.AuthenticatedUser;
import io.github.cansuukorkmmaz.shopsense.common.PageResponse;
import io.github.cansuukorkmmaz.shopsense.order.OrderDtos.OrderResponse;
import io.github.cansuukorkmmaz.shopsense.order.OrderDtos.UpdateStatusRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Orders")
@SecurityRequirement(name = "bearerAuth")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping("/api/orders")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Place an order from the current cart (each line is a PURCHASE signal)")
    public OrderResponse place(@AuthenticationPrincipal AuthenticatedUser user) {
        return orderService.placeOrder(user.id());
    }

    @GetMapping("/api/orders")
    @Operation(summary = "My orders, newest first")
    public PageResponse<OrderResponse> mine(@AuthenticationPrincipal AuthenticatedUser user,
                                            @PageableDefault(size = 10) Pageable pageable) {
        return orderService.myOrders(user.id(), pageable);
    }

    @GetMapping("/api/orders/{id}")
    @Operation(summary = "One of my orders")
    public OrderResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        return orderService.myOrder(user.id(), id);
    }

    @PostMapping("/api/orders/{id}/cancel")
    @Operation(summary = "Cancel an order that has not shipped yet")
    public OrderResponse cancel(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable Long id) {
        return orderService.cancel(user.id(), id);
    }

    @GetMapping("/api/admin/orders")
    @Tag(name = "Admin")
    @Operation(summary = "All orders (admin)")
    public PageResponse<OrderResponse> all(@PageableDefault(size = 20) Pageable pageable) {
        return orderService.allOrders(pageable);
    }

    @PatchMapping("/api/admin/orders/{id}/status")
    @Tag(name = "Admin")
    @Operation(summary = "Move an order through its lifecycle (admin)")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody UpdateStatusRequest request) {
        return orderService.updateStatus(id, request.status());
    }
}

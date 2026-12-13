package io.github.cansuukorkmmaz.shopsense.order;

import java.util.Set;

/** Order lifecycle: PLACED → SHIPPED → DELIVERED, or PLACED → CANCELLED. */
public enum OrderStatus {
    PLACED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    public boolean canTransitionTo(OrderStatus target) {
        return switch (this) {
            case PLACED -> Set.of(SHIPPED, CANCELLED).contains(target);
            case SHIPPED -> target == DELIVERED;
            case DELIVERED, CANCELLED -> false;
        };
    }
}

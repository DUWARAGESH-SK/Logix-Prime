package com.logixprime.sim.model;

import java.util.Objects;

/**
 * Automatic day-end reorder rule for a product.
 * Fires when {@code available + onOrder <= reorderPoint}.
 */
public record ReorderRule(
        String productId,
        String supplierId,
        int reorderPoint,
        int orderQuantity
) {
    public ReorderRule {
        Objects.requireNonNull(productId, "productId");
        Objects.requireNonNull(supplierId, "supplierId");
        if (reorderPoint < 0) {
            throw new IllegalArgumentException("reorderPoint cannot be negative");
        }
        if (orderQuantity <= 0) {
            throw new IllegalArgumentException("orderQuantity must be positive");
        }
    }
}

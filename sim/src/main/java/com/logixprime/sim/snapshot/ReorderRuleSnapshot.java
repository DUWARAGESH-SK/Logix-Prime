package com.logixprime.sim.snapshot;

public record ReorderRuleSnapshot(
        String productId,
        String supplierId,
        int reorderPoint,
        int orderQuantity
) {
}

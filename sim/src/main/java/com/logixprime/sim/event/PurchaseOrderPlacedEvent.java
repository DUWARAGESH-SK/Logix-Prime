package com.logixprime.sim.event;

public record PurchaseOrderPlacedEvent(
        long tick,
        String purchaseOrderId,
        String supplierId,
        String productId,
        int quantity,
        long unitPrice,
        long totalCost,
        long dueTick,
        boolean triggeredByReorder
) implements Event {
}

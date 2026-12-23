package com.logixprime.sim.event;

public record ReorderTriggeredEvent(
        long tick,
        String productId,
        String purchaseOrderId,
        int available,
        int onOrder,
        int reorderPoint,
        int orderQuantity
) implements Event {
}

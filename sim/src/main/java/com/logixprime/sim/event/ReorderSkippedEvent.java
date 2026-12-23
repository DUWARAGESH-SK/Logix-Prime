package com.logixprime.sim.event;

public record ReorderSkippedEvent(
        long tick,
        String productId,
        String supplierId,
        long requiredCash,
        long availableCash,
        String reason
) implements Event {
}

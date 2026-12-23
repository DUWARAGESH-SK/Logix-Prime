package com.logixprime.sim.event;

public record OrderOfferedEvent(
        long tick,
        String orderId,
        String productId,
        String destinationId,
        int quantity,
        long price,
        long penalty,
        long offerExpiryTick,
        long deadlineTick
) implements Event {
}

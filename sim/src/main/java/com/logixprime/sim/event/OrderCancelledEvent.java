package com.logixprime.sim.event;

public record OrderCancelledEvent(
        long tick,
        String orderId,
        int releasedStock,
        long penaltyCharged
) implements Event {
}

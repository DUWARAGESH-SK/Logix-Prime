package com.logixprime.sim.event;

public record OrderExpiredEvent(
        long tick,
        String orderId
) implements Event {
}

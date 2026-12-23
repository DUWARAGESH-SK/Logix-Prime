package com.logixprime.sim.event;

public record OrderLateFlaggedEvent(
        long tick,
        String orderId,
        long deadlineTick
) implements Event {
}

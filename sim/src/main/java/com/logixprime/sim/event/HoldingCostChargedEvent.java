package com.logixprime.sim.event;

public record HoldingCostChargedEvent(
        long tick,
        long day,
        String productId,
        int unitsHeld,
        long costCharged
) implements Event {
}

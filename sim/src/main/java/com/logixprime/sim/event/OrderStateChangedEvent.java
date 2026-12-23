package com.logixprime.sim.event;

import com.logixprime.sim.model.OrderStatus;

public record OrderStateChangedEvent(
        long tick,
        String orderId,
        OrderStatus from,
        OrderStatus to
) implements Event {
}

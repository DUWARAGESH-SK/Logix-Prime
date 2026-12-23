package com.logixprime.sim.event;

public record InvoicePaidEvent(
        long tick,
        String orderId,
        long amountPaid,
        boolean late
) implements Event {
}

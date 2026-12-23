package com.logixprime.sim.snapshot;

import com.logixprime.sim.model.OrderStatus;

import java.util.List;

public record OrderSnapshot(
        String id,
        String productId,
        String destinationId,
        int quantity,
        long price,
        long penalty,
        long offeredTick,
        long offerExpiryTick,
        long deadlineTick,
        int transitTicks,
        OrderStatus status,
        boolean late,
        long deliveredTick,
        long invoicedTick,
        long invoiceDueTick,
        long paidTick,
        long paidAmount,
        List<OrderStatus> stateHistory
) {
}

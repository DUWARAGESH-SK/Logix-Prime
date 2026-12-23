package com.logixprime.sim.event;

public record PurchaseOrderReceivedEvent(
        long tick,
        String purchaseOrderId,
        String productId,
        int goodUnits,
        int defectiveUnits,
        long refundAmount
) implements Event {
}

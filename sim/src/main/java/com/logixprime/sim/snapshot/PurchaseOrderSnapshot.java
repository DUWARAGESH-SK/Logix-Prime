package com.logixprime.sim.snapshot;

import com.logixprime.sim.model.PurchaseOrderStatus;

public record PurchaseOrderSnapshot(
        String id,
        String supplierId,
        String productId,
        int quantity,
        long unitPrice,
        long totalCost,
        long placedTick,
        long dueTick,
        boolean triggeredByReorder,
        PurchaseOrderStatus status,
        long receivedTick,
        int goodUnitsReceived,
        int defectiveUnits,
        long refundAmount
) {
}

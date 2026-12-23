package com.logixprime.sim.snapshot;

public record InventorySnapshot(
        String productId,
        int openingStock,
        int onHand,
        int reserved,
        int available,
        int onOrder,
        int goodUnitsReceived,
        int defectiveUnitsRejected,
        int unitsLoadedOut
) {
}

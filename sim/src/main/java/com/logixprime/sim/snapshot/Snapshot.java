package com.logixprime.sim.snapshot;

import java.util.List;
import java.util.Map;

/**
 * Immutable read-only snapshot of the simulation world state.
 */
public record Snapshot(
        long tick,
        long day,
        int hourOfDay,
        long rngState,
        long openingCash,
        long cash,
        long stateHash,
        Map<String, InventorySnapshot> inventory,
        Map<String, OrderSnapshot> orders,
        Map<String, PurchaseOrderSnapshot> purchaseOrders,
        Map<String, ReorderRuleSnapshot> reorderRules,
        List<LedgerEntrySnapshot> ledger
) {
}

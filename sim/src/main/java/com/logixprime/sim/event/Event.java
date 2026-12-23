package com.logixprime.sim.event;

/**
 * Sealed root type for all domain events emitted by {@code SimEngine}.
 */
public sealed interface Event permits
        OrderOfferedEvent,
        OrderStateChangedEvent,
        OrderLateFlaggedEvent,
        OrderCancelledEvent,
        OrderExpiredEvent,
        InvoicePaidEvent,
        PurchaseOrderPlacedEvent,
        PurchaseOrderReceivedEvent,
        HoldingCostChargedEvent,
        ReorderTriggeredEvent,
        ReorderSkippedEvent {
    long tick();
}

package com.logixprime.sim.model;

import java.util.Set;

/**
 * Exact Phase 1 order lifecycle states.
 * Lateness is a flag on {@link Order}, not a separate state.
 */
public enum OrderStatus {
    OFFERED,
    ACCEPTED,
    ALLOCATED,
    PICKED,
    LOADED,
    IN_TRANSIT,
    DELIVERED,
    INVOICED,
    PAID,
    EXPIRED,
    CANCELLED;

    public boolean isTerminal() {
        return this == PAID || this == EXPIRED || this == CANCELLED;
    }

    public boolean reservesStock() {
        return this == ALLOCATED || this == PICKED;
    }

    public boolean canCancel() {
        return this == ACCEPTED || this == ALLOCATED || this == PICKED;
    }

    public boolean canFlagLate() {
        return this == ACCEPTED || this == ALLOCATED || this == PICKED
                || this == LOADED || this == IN_TRANSIT;
    }

    public Set<OrderStatus> allowedNextStates() {
        return switch (this) {
            case OFFERED -> Set.of(ACCEPTED, EXPIRED);
            case ACCEPTED -> Set.of(ALLOCATED, CANCELLED);
            case ALLOCATED -> Set.of(PICKED, CANCELLED);
            case PICKED -> Set.of(LOADED, CANCELLED);
            case LOADED -> Set.of(IN_TRANSIT);
            case IN_TRANSIT -> Set.of(DELIVERED);
            case DELIVERED -> Set.of(INVOICED);
            case INVOICED -> Set.of(PAID);
            case PAID, EXPIRED, CANCELLED -> Set.of();
        };
    }

    public boolean canTransitionTo(OrderStatus next) {
        return allowedNextStates().contains(next);
    }
}

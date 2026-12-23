package com.logixprime.sim.model;

import java.util.Objects;

/**
 * Immutable append-only cash ledger entry. Amount is signed minor units.
 */
public record LedgerEntry(
        long id,
        long tick,
        LedgerEntryType type,
        long amount,
        String reference
) {
    public LedgerEntry {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(reference, "reference");
    }
}

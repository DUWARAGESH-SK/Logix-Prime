package com.logixprime.sim.snapshot;

import com.logixprime.sim.model.LedgerEntryType;

public record LedgerEntrySnapshot(
        long id,
        long tick,
        LedgerEntryType type,
        long amount,
        String reference
) {
}

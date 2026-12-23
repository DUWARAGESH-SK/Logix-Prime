package com.logixprime.sim.model;

/**
 * Categories for append-only ledger entries.
 */
public enum LedgerEntryType {
    PURCHASE_ORDER,
    DEFECT_REFUND,
    INVOICE_PAYMENT,
    CANCEL_PENALTY,
    HOLDING_COST
}

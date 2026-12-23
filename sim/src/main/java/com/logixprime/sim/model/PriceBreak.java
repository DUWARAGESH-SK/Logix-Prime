package com.logixprime.sim.model;

/**
 * Quantity price break tier for a supplier offer.
 */
public record PriceBreak(int minQuantity, long unitPrice) {
    public PriceBreak {
        if (minQuantity <= 0) {
            throw new IllegalArgumentException("minQuantity must be positive");
        }
        if (unitPrice < 0) {
            throw new IllegalArgumentException("unitPrice cannot be negative");
        }
    }
}

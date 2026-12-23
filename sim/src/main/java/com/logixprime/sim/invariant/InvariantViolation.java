package com.logixprime.sim.invariant;

/**
 * Describes a broken simulation invariant discovered during verification.
 */
public record InvariantViolation(String code, String message) {
    @Override
    public String toString() {
        return "[" + code + "] " + message;
    }
}

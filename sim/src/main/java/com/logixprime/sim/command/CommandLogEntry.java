package com.logixprime.sim.command;

/**
 * Recorded command paired with the exact simulation tick at which it was submitted.
 */
public record CommandLogEntry(long tick, Command command, boolean accepted, String reason) {
}

package com.logixprime.sim.command;

/**
 * Outcome of applying a command. Rejected commands never mutate simulation state.
 */
public record CommandResult(boolean accepted, String reason) {
    private static final CommandResult OK = new CommandResult(true, null);

    public static CommandResult accept() {
        return OK;
    }

    public static CommandResult reject(String reason) {
        return new CommandResult(false, reason == null || reason.isBlank() ? "Rejected" : reason);
    }
}

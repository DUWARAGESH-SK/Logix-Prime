package com.logixprime.sim.command;

public record CancelOrderCommand(String orderId) implements Command {
}

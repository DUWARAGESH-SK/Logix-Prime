package com.logixprime.sim.command;

public record AcceptOrderCommand(String orderId) implements Command {
}

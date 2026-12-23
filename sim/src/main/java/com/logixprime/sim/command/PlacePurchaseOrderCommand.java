package com.logixprime.sim.command;

public record PlacePurchaseOrderCommand(String supplierId, int quantity) implements Command {
}

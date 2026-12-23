package com.logixprime.sim.command;

public record SetReorderRuleCommand(
        String productId,
        String supplierId,
        int reorderPoint,
        int orderQuantity
) implements Command {
}

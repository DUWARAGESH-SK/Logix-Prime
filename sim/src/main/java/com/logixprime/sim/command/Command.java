package com.logixprime.sim.command;

/**
 * Sealed root type for all player/bot commands accepted by {@code SimEngine.apply(Command)}.
 */
public sealed interface Command permits
        AcceptOrderCommand,
        AllocateOrderCommand,
        CancelOrderCommand,
        PlacePurchaseOrderCommand,
        SetReorderRuleCommand,
        RemoveReorderRuleCommand {
}

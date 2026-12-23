package com.logixprime.sim.bot;

import com.logixprime.sim.SimEngine;
import com.logixprime.sim.SplitMix64;
import com.logixprime.sim.command.AcceptOrderCommand;
import com.logixprime.sim.command.AllocateOrderCommand;
import com.logixprime.sim.command.CancelOrderCommand;
import com.logixprime.sim.command.PlacePurchaseOrderCommand;
import com.logixprime.sim.command.RemoveReorderRuleCommand;
import com.logixprime.sim.command.SetReorderRuleCommand;
import com.logixprime.sim.model.OrderStatus;
import com.logixprime.sim.model.Supplier;

import java.util.List;
import java.util.TreeSet;

/**
 * Deterministic randomized command bot used in soak testing (T23) and CLI runs.
 * Intentionally issues a mix of valid operations and invalid commands (missing IDs,
 * oversized POs, cancels after loading) to stress validation and rollback safety.
 */
public final class RandomCommandBot {
    private final SplitMix64 rng;
    private final List<String> supplierIds;
    private final List<String> productIds;

    public RandomCommandBot(long botSeed, SimEngine engine) {
        this.rng = new SplitMix64(botSeed);
        this.supplierIds = List.copyOf(new TreeSet<>(engine.getConfig().getSuppliers().keySet()));
        this.productIds = List.copyOf(new TreeSet<>(engine.getConfig().getProducts().keySet()));
    }

    public void act(SimEngine engine) {
        // Issue 0 to 2 commands per tick
        int actions = rng.nextInt(3);
        for (int i = 0; i < actions; i++) {
            int roll = rng.nextInt(100);
            if (roll < 35) {
                tryAcceptOrAllocate(engine);
            } else if (roll < 50) {
                tryCancel(engine);
            } else if (roll < 72) {
                tryPurchase(engine);
            } else if (roll < 86) {
                tryUpdateReorderRule(engine);
            } else {
                // Intentionally send invalid commands to verify rejection safety
                sendInvalidCommand(engine);
            }
        }
    }

    private void tryAcceptOrAllocate(SimEngine engine) {
        List<String> active = engine.getActiveOrderIds();
        if (active.isEmpty()) {
            return;
        }
        String orderId = active.get(rng.nextInt(active.size()));
        OrderStatus status = engine.getOrderStatus(orderId);
        if (status == OrderStatus.OFFERED) {
            engine.apply(new AcceptOrderCommand(orderId));
        } else if (status == OrderStatus.ACCEPTED) {
            engine.apply(new AllocateOrderCommand(orderId));
        } else {
            // Occasionally attempt illegal transition
            engine.apply(new AllocateOrderCommand(orderId));
        }
    }

    private void tryCancel(SimEngine engine) {
        List<String> active = engine.getActiveOrderIds();
        if (active.isEmpty()) {
            return;
        }
        String orderId = active.get(rng.nextInt(active.size()));
        engine.apply(new CancelOrderCommand(orderId));
    }

    private void tryPurchase(SimEngine engine) {
        if (supplierIds.isEmpty()) {
            return;
        }
        String supplierId = supplierIds.get(rng.nextInt(supplierIds.size()));
        int qty = rng.nextIntInclusive(10, 120);
        engine.apply(new PlacePurchaseOrderCommand(supplierId, qty));
    }

    private void tryUpdateReorderRule(SimEngine engine) {
        if (supplierIds.isEmpty() || productIds.isEmpty()) {
            return;
        }
        if (rng.nextInt(10) < 2) {
            String productId = productIds.get(rng.nextInt(productIds.size()));
            engine.apply(new RemoveReorderRuleCommand(productId));
            return;
        }
        String supplierId = supplierIds.get(rng.nextInt(supplierIds.size()));
        Supplier supplier = engine.getConfig().getSuppliers().get(supplierId);
        int rop = rng.nextIntInclusive(20, 140);
        int orderQty = rng.nextIntInclusive(30, 150);
        engine.apply(new SetReorderRuleCommand(supplier.productId(), supplierId, rop, orderQty));
    }

    private void sendInvalidCommand(SimEngine engine) {
        switch (rng.nextInt(4)) {
            case 0 -> engine.apply(new AcceptOrderCommand("ORD-DOES-NOT-EXIST"));
            case 1 -> engine.apply(new PlacePurchaseOrderCommand("BAD-SUPPLIER", 10));
            case 2 -> {
                if (!supplierIds.isEmpty()) {
                    engine.apply(new PlacePurchaseOrderCommand(supplierIds.get(0), 1_000_000));
                }
            }
            default -> engine.apply(null);
        }
    }
}

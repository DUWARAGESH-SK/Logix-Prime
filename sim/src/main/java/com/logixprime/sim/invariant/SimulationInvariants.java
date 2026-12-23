package com.logixprime.sim.invariant;

import com.logixprime.sim.model.OrderStatus;
import com.logixprime.sim.model.PurchaseOrderStatus;
import com.logixprime.sim.snapshot.InventorySnapshot;
import com.logixprime.sim.snapshot.LedgerEntrySnapshot;
import com.logixprime.sim.snapshot.OrderSnapshot;
import com.logixprime.sim.snapshot.PurchaseOrderSnapshot;
import com.logixprime.sim.snapshot.Snapshot;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Verifies every Phase 1 simulation invariant against a {@link Snapshot}.
 */
public final class SimulationInvariants {
    private SimulationInvariants() {
    }

    public static List<InvariantViolation> verify(Snapshot snapshot) {
        List<InvariantViolation> violations = new ArrayList<>();

        // 1. Cash == openingCash + sum(ledger entries)
        long ledgerSum = 0L;
        long prevId = 0L;
        for (LedgerEntrySnapshot entry : snapshot.ledger()) {
            if (entry.id() <= prevId) {
                violations.add(new InvariantViolation("LEDGER_ID_ORDER",
                        "Ledger IDs not strictly increasing at id=" + entry.id()));
            }
            prevId = entry.id();
            ledgerSum = Math.addExact(ledgerSum, entry.amount());
        }
        if (snapshot.cash() != snapshot.openingCash() + ledgerSum) {
            violations.add(new InvariantViolation("CASH_CONSERVATION",
                    "cash=" + snapshot.cash() + " != openingCash+ledgerSum="
                            + (snapshot.openingCash() + ledgerSum)));
        }

        // 2. Inventory conservation & reservation bounds
        Map<String, Integer> expectedReserved = new TreeMap<>();
        for (String productId : snapshot.inventory().keySet()) {
            expectedReserved.put(productId, 0);
        }

        // 3. Order state machine integrity (no skipped state, never exits terminal state)
        for (OrderSnapshot order : snapshot.orders().values()) {
            List<OrderStatus> history = order.stateHistory();
            if (history.isEmpty() || history.get(0) != OrderStatus.OFFERED) {
                violations.add(new InvariantViolation("ORDER_START_STATE",
                        "Order " + order.id() + " did not start in OFFERED: " + history));
            } else {
                for (int i = 1; i < history.size(); i++) {
                    OrderStatus from = history.get(i - 1);
                    OrderStatus to = history.get(i);
                    if (from.isTerminal()) {
                        violations.add(new InvariantViolation("ORDER_EXITED_TERMINAL",
                                "Order " + order.id() + " exited terminal state " + from + " -> " + to));
                    } else if (!from.canTransitionTo(to)) {
                        violations.add(new InvariantViolation("ORDER_INVALID_TRANSITION",
                                "Order " + order.id() + " illegal transition " + from + " -> " + to));
                    }
                }
                if (history.get(history.size() - 1) != order.status()) {
                    violations.add(new InvariantViolation("ORDER_HISTORY_MISMATCH",
                            "Order " + order.id() + " history tail does not match current status"));
                }
            }

            if (order.status().reservesStock()) {
                expectedReserved.merge(order.productId(), order.quantity(), Integer::sum);
            }
        }

        // 4. Purchase order integrity & on-order sums
        Map<String, Integer> expectedOnOrder = new TreeMap<>();
        for (PurchaseOrderSnapshot po : snapshot.purchaseOrders().values()) {
            if (po.status() == PurchaseOrderStatus.RECEIVED) {
                if (po.goodUnitsReceived() + po.defectiveUnits() != po.quantity()) {
                    violations.add(new InvariantViolation("PO_RECEIPT_SUM",
                            "PO " + po.id() + " good+defective != quantity"));
                }
                if (po.refundAmount() != (long) po.defectiveUnits() * po.unitPrice()) {
                    violations.add(new InvariantViolation("PO_REFUND_AMOUNT",
                            "PO " + po.id() + " refund mismatch"));
                }
            } else {
                expectedOnOrder.merge(po.productId(), po.quantity(), Integer::sum);
            }
        }

        for (InventorySnapshot inv : snapshot.inventory().values()) {
            long lhs = (long) inv.openingStock() + inv.goodUnitsReceived();
            long rhs = (long) inv.onHand() + inv.unitsLoadedOut();
            if (lhs != rhs) {
                violations.add(new InvariantViolation("STOCK_CONSERVATION",
                        inv.productId() + ": opening+received=" + lhs + " != onHand+loadedOut=" + rhs));
            }
            if (inv.reserved() < 0 || inv.reserved() > inv.onHand()) {
                violations.add(new InvariantViolation("RESERVED_BOUNDS",
                        inv.productId() + ": reserved=" + inv.reserved() + ", onHand=" + inv.onHand()));
            }
            if (inv.available() != inv.onHand() - inv.reserved() || inv.available() < 0) {
                violations.add(new InvariantViolation("AVAILABLE_BOUNDS",
                        inv.productId() + ": available=" + inv.available()));
            }
            int expectedRes = expectedReserved.getOrDefault(inv.productId(), 0);
            if (inv.reserved() != expectedRes) {
                violations.add(new InvariantViolation("RESERVED_ORDER_SYNC",
                        inv.productId() + ": reserved=" + inv.reserved() + " != orders=" + expectedRes));
            }
            int expectedPo = expectedOnOrder.getOrDefault(inv.productId(), 0);
            if (inv.onOrder() != expectedPo) {
                violations.add(new InvariantViolation("ON_ORDER_SYNC",
                        inv.productId() + ": onOrder=" + inv.onOrder() + " != openPOs=" + expectedPo));
            }
        }

        return violations;
    }

    public static void assertAllHold(Snapshot snapshot) {
        List<InvariantViolation> violations = verify(snapshot);
        if (!violations.isEmpty()) {
            throw new IllegalStateException("Invariant violations at tick " + snapshot.tick() + ": " + violations);
        }
    }
}

package com.logixprime.sim;

import com.logixprime.sim.command.AcceptOrderCommand;
import com.logixprime.sim.command.AllocateOrderCommand;
import com.logixprime.sim.command.CancelOrderCommand;
import com.logixprime.sim.command.CommandResult;
import com.logixprime.sim.command.PlacePurchaseOrderCommand;
import com.logixprime.sim.invariant.SimulationInvariants;
import com.logixprime.sim.model.Destination;
import com.logixprime.sim.model.LedgerEntryType;
import com.logixprime.sim.model.OrderStatus;
import com.logixprime.sim.model.Product;
import com.logixprime.sim.model.PurchaseOrderStatus;
import com.logixprime.sim.model.Supplier;
import com.logixprime.sim.snapshot.InventorySnapshot;
import com.logixprime.sim.snapshot.LedgerEntrySnapshot;
import com.logixprime.sim.snapshot.OrderSnapshot;
import com.logixprime.sim.snapshot.PurchaseOrderSnapshot;
import com.logixprime.sim.snapshot.Snapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrdersAndInventoryTest {

    private SimConfig baseConfig(int openingStock, int transitTicks, int defectBps) {
        return SimConfig.builder()
                .openingCash(100_000L)
                .addProduct(new Product("P1", "Cargo", 0L))
                .openingStock("P1", openingStock)
                .addSupplier(new Supplier("S1", "Main Supplier", "P1", 100L, 5, 5, defectBps, defectBps))
                .addDestination(new Destination("D1", "Port", transitTicks))
                .pickDurationTicks(1)
                .loadDurationTicks(1)
                .dispatchDelayTicks(1)
                .invoicePaymentTermTicks(5)
                .offersPerDay(0)
                .build();
    }

    @Test
    @DisplayName("T06: Accept an expired offer is rejected")
    void t06_acceptExpiredOfferRejected() {
        SimEngine engine = new SimEngine(1L, baseConfig(50, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 10, 2000L, 500L, 2L, 30L);

        // Advance past expiry tick 2
        engine.tick(); // tick 1
        engine.tick(); // tick 2 (still valid)
        engine.tick(); // tick 3 (expired at step 4)

        assertEquals(OrderStatus.EXPIRED, engine.getOrderStatus(orderId));
        long hashBefore = engine.stateHash();
        CommandResult res = engine.apply(new AcceptOrderCommand(orderId));
        assertFalse(res.accepted());
        assertEquals(hashBefore, engine.stateHash());
    }

    @Test
    @DisplayName("T07: Normal order progresses start to finish in exact listed order")
    void t07_normalOrderExactLifecycleOrder() {
        SimEngine engine = new SimEngine(1L, baseConfig(50, 4, 0));
        String orderId = engine.addContractOffer("P1", "D1", 10, 2500L, 300L, 10L, 50L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        assertTrue(engine.apply(new AllocateOrderCommand(orderId)).accepted());

        for (int i = 0; i < 20; i++) {
            engine.tick();
            SimulationInvariants.assertAllHold(engine.snapshot());
        }

        OrderSnapshot order = engine.snapshot().orders().get(orderId);
        assertEquals(List.of(
                OrderStatus.OFFERED,
                OrderStatus.ACCEPTED,
                OrderStatus.ALLOCATED,
                OrderStatus.PICKED,
                OrderStatus.LOADED,
                OrderStatus.IN_TRANSIT,
                OrderStatus.DELIVERED,
                OrderStatus.INVOICED,
                OrderStatus.PAID
        ), order.stateHistory());
        assertFalse(order.late());
        assertEquals(2500L, order.paidAmount());
    }

    @Test
    @DisplayName("T08: Allocate more than available reserves nothing")
    void t08_allocateMoreThanAvailableReservesNothing() {
        SimEngine engine = new SimEngine(1L, baseConfig(10, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 11, 2000L, 200L, 10L, 30L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        CommandResult res = engine.apply(new AllocateOrderCommand(orderId));
        assertFalse(res.accepted());

        InventorySnapshot inv = engine.snapshot().inventory().get("P1");
        assertEquals(10, inv.onHand());
        assertEquals(0, inv.reserved());
        assertEquals(10, inv.available());
        assertEquals(OrderStatus.ACCEPTED, engine.getOrderStatus(orderId));
    }

    @Test
    @DisplayName("T09: Two orders compete for same stock; only what fits is reserved")
    void t09_twoOrdersCompeteForSameStock() {
        SimEngine engine = new SimEngine(1L, baseConfig(15, 5, 0));
        String o1 = engine.addContractOffer("P1", "D1", 10, 2000L, 200L, 10L, 30L);
        String o2 = engine.addContractOffer("P1", "D1", 10, 2000L, 200L, 10L, 30L);

        assertTrue(engine.apply(new AcceptOrderCommand(o1)).accepted());
        assertTrue(engine.apply(new AcceptOrderCommand(o2)).accepted());

        assertTrue(engine.apply(new AllocateOrderCommand(o1)).accepted());
        assertFalse(engine.apply(new AllocateOrderCommand(o2)).accepted());

        InventorySnapshot inv = engine.snapshot().inventory().get("P1");
        assertEquals(10, inv.reserved());
        assertEquals(5, inv.available());
        assertEquals(OrderStatus.ALLOCATED, engine.getOrderStatus(o1));
        assertEquals(OrderStatus.ACCEPTED, engine.getOrderStatus(o2));
    }

    @Test
    @DisplayName("T10: Cancel before loading releases stock and charges penalty once")
    void t10_cancelBeforeLoadingReleasesStockAndChargesPenaltyOnce() {
        SimEngine engine = new SimEngine(1L, baseConfig(20, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 8, 2000L, 350L, 10L, 30L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        assertTrue(engine.apply(new AllocateOrderCommand(orderId)).accepted());

        // Move to PICKED (still before LOADED)
        engine.tick();
        assertEquals(OrderStatus.PICKED, engine.getOrderStatus(orderId));
        assertEquals(8, engine.snapshot().inventory().get("P1").reserved());

        assertTrue(engine.apply(new CancelOrderCommand(orderId)).accepted());
        assertEquals(OrderStatus.CANCELLED, engine.getOrderStatus(orderId));

        // Second cancel rejected; penalty not double-charged
        assertFalse(engine.apply(new CancelOrderCommand(orderId)).accepted());

        Snapshot snap = engine.snapshot();
        assertEquals(0, snap.inventory().get("P1").reserved());
        assertEquals(20, snap.inventory().get("P1").available());
        assertEquals(99_650L, snap.cash());
        assertEquals(1, snap.ledger().stream()
                .filter(e -> e.type() == LedgerEntryType.CANCEL_PENALTY)
                .count());
    }

    @Test
    @DisplayName("T11: Cancel after loading is rejected")
    void t11_cancelAfterLoadingRejected() {
        SimEngine engine = new SimEngine(1L, baseConfig(20, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 8, 2000L, 350L, 10L, 30L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        assertTrue(engine.apply(new AllocateOrderCommand(orderId)).accepted());
        engine.tick(); // PICKED
        engine.tick(); // LOADED
        assertEquals(OrderStatus.LOADED, engine.getOrderStatus(orderId));

        long hashBefore = engine.stateHash();
        assertFalse(engine.apply(new CancelOrderCommand(orderId)).accepted());
        assertEquals(hashBefore, engine.stateHash());
    }

    @Test
    @DisplayName("T12: Deliver on the deadline tick is not late and pays full price")
    void t12_deliverOnDeadlineTickFullPrice() {
        // pick=1, load=1, dispatch=1, transit=5 => delivered at tick 8
        SimEngine engine = new SimEngine(1L, baseConfig(20, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 5, 3000L, 700L, 10L, 8L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        assertTrue(engine.apply(new AllocateOrderCommand(orderId)).accepted());

        for (int i = 0; i < 20; i++) {
            engine.tick();
        }

        OrderSnapshot order = engine.snapshot().orders().get(orderId);
        assertEquals(8L, order.deliveredTick());
        assertFalse(order.late());
        assertEquals(OrderStatus.PAID, order.status());
        assertEquals(3000L, order.paidAmount());
    }

    @Test
    @DisplayName("T13: Deliver one tick after deadline is late and pays price minus penalty")
    void t13_deliverOneTickAfterDeadlinePaysMinusPenalty() {
        // pick=1, load=1, dispatch=1, transit=5 => delivered at tick 8, deadline is tick 7
        SimEngine engine = new SimEngine(1L, baseConfig(20, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 5, 3000L, 700L, 10L, 7L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        assertTrue(engine.apply(new AllocateOrderCommand(orderId)).accepted());

        for (int i = 0; i < 20; i++) {
            engine.tick();
        }

        OrderSnapshot order = engine.snapshot().orders().get(orderId);
        assertEquals(8L, order.deliveredTick());
        assertTrue(order.late());
        assertEquals(OrderStatus.PAID, order.status());
        assertEquals(2300L, order.paidAmount());
    }

    @Test
    @DisplayName("T14: Penalty larger than price yields payment of zero")
    void t14_penaltyLargerThanPricePaymentIsZero() {
        SimEngine engine = new SimEngine(1L, baseConfig(20, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 5, 1000L, 2500L, 10L, 7L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        assertTrue(engine.apply(new AllocateOrderCommand(orderId)).accepted());

        for (int i = 0; i < 20; i++) {
            engine.tick();
        }

        OrderSnapshot order = engine.snapshot().orders().get(orderId);
        assertTrue(order.late());
        assertEquals(OrderStatus.PAID, order.status());
        assertEquals(0L, order.paidAmount());
        assertEquals(100_000L, engine.snapshot().cash());
    }

    @Test
    @DisplayName("T16: Purchase arrives on the due tick only")
    void t16_purchaseArrivesOnDueTickOnly() {
        SimEngine engine = new SimEngine(1L, baseConfig(0, 5, 0));
        assertTrue(engine.apply(new PlacePurchaseOrderCommand("S1", 25)).accepted()); // lead=5

        for (int t = 1; t <= 4; t++) {
            engine.tick();
            assertEquals(0, engine.snapshot().inventory().get("P1").onHand(),
                    "Stock must not arrive early at tick " + t);
        }

        engine.tick(); // tick 5
        InventorySnapshot inv = engine.snapshot().inventory().get("P1");
        assertEquals(25, inv.onHand());
        assertEquals(0, inv.onOrder());
        assertEquals(25, inv.goodUnitsReceived());
    }

    @Test
    @DisplayName("T17: Delivery with defects stocks only good units and records refund")
    void t17_deliveryWithDefectsStocksOnlyGoodUnitsAndRecordsRefund() {
        // 1000 bps = 10% defects; PO of 40 units => 4 defective, 36 good, refund = 4 * 100 = 400
        SimEngine engine = new SimEngine(1L, baseConfig(0, 5, 1000));
        assertTrue(engine.apply(new PlacePurchaseOrderCommand("S1", 40)).accepted());
        assertEquals(96_000L, engine.currentCash());

        for (int t = 0; t < 5; t++) {
            engine.tick();
        }

        Snapshot snap = engine.snapshot();
        InventorySnapshot inv = snap.inventory().get("P1");
        assertEquals(36, inv.onHand());
        assertEquals(36, inv.goodUnitsReceived());
        assertEquals(4, inv.defectiveUnitsRejected());

        PurchaseOrderSnapshot po = snap.purchaseOrders().values().iterator().next();
        assertEquals(PurchaseOrderStatus.RECEIVED, po.status());
        assertEquals(36, po.goodUnitsReceived());
        assertEquals(4, po.defectiveUnits());
        assertEquals(400L, po.refundAmount());

        assertEquals(96_400L, snap.cash());
        List<LedgerEntrySnapshot> refunds = snap.ledger().stream()
                .filter(e -> e.type() == LedgerEntryType.DEFECT_REFUND)
                .toList();
        assertEquals(1, refunds.size());
        assertEquals(400L, refunds.get(0).amount());
    }

    @Test
    @DisplayName("T21: Invoice falls due and is paid exactly once")
    void t21_invoiceFallsDuePaidOnce() {
        // pick=1, load=1, dispatch=1, transit=5 => DELIVERED at 8, INVOICED at 9, due at 9+5=14
        SimEngine engine = new SimEngine(1L, baseConfig(20, 5, 0));
        String orderId = engine.addContractOffer("P1", "D1", 4, 1800L, 100L, 10L, 20L);

        assertTrue(engine.apply(new AcceptOrderCommand(orderId)).accepted());
        assertTrue(engine.apply(new AllocateOrderCommand(orderId)).accepted());

        for (int t = 1; t <= 13; t++) {
            engine.tick();
            assertEquals(100_000L, engine.currentCash(), "Must not pay before due tick at t=" + t);
        }

        engine.tick(); // tick 14
        assertEquals(OrderStatus.PAID, engine.getOrderStatus(orderId));
        assertEquals(101_800L, engine.currentCash());

        for (int t = 15; t <= 30; t++) {
            engine.tick();
        }
        assertEquals(101_800L, engine.currentCash());
        assertEquals(1, engine.snapshot().ledger().stream()
                .filter(e -> e.type() == LedgerEntryType.INVOICE_PAYMENT)
                .count());
    }
}

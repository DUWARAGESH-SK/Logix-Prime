package com.logixprime.sim;

import com.logixprime.sim.bot.RandomCommandBot;
import com.logixprime.sim.command.AcceptOrderCommand;
import com.logixprime.sim.command.CommandResult;
import com.logixprime.sim.command.PlacePurchaseOrderCommand;
import com.logixprime.sim.model.Destination;
import com.logixprime.sim.model.Product;
import com.logixprime.sim.model.Supplier;
import com.logixprime.sim.snapshot.OrderSnapshot;
import com.logixprime.sim.snapshot.Snapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EngineAndLedgerTest {

    @Test
    @DisplayName("T01: Run 24 ticks advances day by exactly 1")
    void t01_run24TicksAdvancesDayByOne() {
        SimEngine engine = new SimEngine(1234L, SimConfig.defaultConfig());
        assertEquals(0L, engine.currentTick());
        assertEquals(0L, engine.currentDay());

        for (int i = 0; i < 23; i++) {
            engine.tick();
            assertEquals(0L, engine.currentDay(), "Day should still be 0 at tick " + (i + 1));
        }

        engine.tick();
        assertEquals(24L, engine.currentTick());
        assertEquals(1L, engine.currentDay());
    }

    @Test
    @DisplayName("T02: Same seed and commands give identical state hash every day")
    void t02_sameSeedAndCommandsGiveIdenticalHashEveryDay() {
        SimConfig config = SimConfig.defaultConfig();
        SimEngine a = new SimEngine(987654321L, config);
        SimEngine b = new SimEngine(987654321L, config);
        RandomCommandBot botA = new RandomCommandBot(42L, a);
        RandomCommandBot botB = new RandomCommandBot(42L, b);

        for (int day = 1; day <= 30; day++) {
            for (int h = 0; h < Clock.TICKS_PER_DAY; h++) {
                botA.act(a);
                botB.act(b);
                a.tick();
                b.tick();
            }
            assertEquals(a.stateHash(), b.stateHash(), "State hash diverged on day " + day);
        }
    }

    @Test
    @DisplayName("T03: Two different seeds produce different contract offers")
    void t03_differentSeedsProduceDifferentOffers() {
        SimConfig config = SimConfig.defaultConfig();
        SimEngine a = new SimEngine(101L, config);
        SimEngine b = new SimEngine(202L, config);

        for (int t = 0; t < Clock.TICKS_PER_DAY; t++) {
            a.tick();
            b.tick();
        }

        Map<String, OrderSnapshot> ordersA = a.snapshot().orders();
        Map<String, OrderSnapshot> ordersB = b.snapshot().orders();
        assertFalse(ordersA.isEmpty());
        assertEquals(ordersA.size(), ordersB.size());

        boolean anyDifferent = false;
        for (String id : ordersA.keySet()) {
            OrderSnapshot oa = ordersA.get(id);
            OrderSnapshot ob = ordersB.get(id);
            if (!oa.productId().equals(ob.productId())
                    || !oa.destinationId().equals(ob.destinationId())
                    || oa.quantity() != ob.quantity()
                    || oa.price() != ob.price()) {
                anyDifferent = true;
                break;
            }
        }
        assertTrue(anyDifferent, "Expected different contract offers for different seeds");
        assertNotEquals(a.stateHash(), b.stateHash());
    }

    @Test
    @DisplayName("T04: Copy the random state mid-run and both continue the same sequence")
    void t04_copyRngStateMidRunContinuesSameSequence() {
        SplitMix64 original = new SplitMix64(0xCAFEBABEL);
        for (int i = 0; i < 10; i++) {
            original.nextLong();
        }
        SplitMix64 clone = original.copy();
        assertEquals(original.getState(), clone.getState());

        for (int i = 0; i < 100; i++) {
            assertEquals(original.nextLong(), clone.nextLong(), "Sequence diverged at step " + i);
        }

        // Also verify mid-run copy from SimEngine
        SimEngine engine = new SimEngine(777L, SimConfig.defaultConfig());
        for (int t = 0; t < 24; t++) {
            engine.tick();
        }
        SplitMix64 snapRng = engine.copyRng();
        assertEquals(engine.getRngState(), snapRng.getState());
        assertEquals(snapRng.getState(), new SplitMix64(snapRng.getState()).getState());
    }

    @Test
    @DisplayName("T05: Invalid command is rejected with reason and hash stays unchanged")
    void t05_invalidCommandRejectedHashUnchanged() {
        SimEngine engine = new SimEngine(55L, SimConfig.defaultConfig());
        long hashBefore = engine.stateHash();

        CommandResult nullResult = engine.apply(null);
        assertFalse(nullResult.accepted());
        assertNotNull(nullResult.reason());
        assertEquals(hashBefore, engine.stateHash());

        CommandResult missingOrder = engine.apply(new AcceptOrderCommand("ORD-999999"));
        assertFalse(missingOrder.accepted());
        assertNotNull(missingOrder.reason());
        assertEquals(hashBefore, engine.stateHash());

        CommandResult badQty = engine.apply(new PlacePurchaseOrderCommand("S-GRAIN-1", 0));
        assertFalse(badQty.accepted());
        assertNotNull(badQty.reason());
        assertEquals(hashBefore, engine.stateHash());
    }

    @Test
    @DisplayName("T15: Purchase with too little cash is rejected with no ledger entry")
    void t15_purchaseWithTooLittleCashRejectedNoLedgerEntry() {
        SimConfig config = SimConfig.builder()
                .openingCash(500L)
                .addProduct(new Product("P1", "Widget", 0L))
                .addSupplier(new Supplier("S1", "Maker", "P1", 100L, 10, 10, 0, 0))
                .addDestination(new Destination("D1", "City", 5))
                .offersPerDay(0)
                .build();

        SimEngine engine = new SimEngine(1L, config);
        long hashBefore = engine.stateHash();

        CommandResult res = engine.apply(new PlacePurchaseOrderCommand("S1", 6)); // needs 600 > 500
        assertFalse(res.accepted());
        assertNotNull(res.reason());
        assertEquals(hashBefore, engine.stateHash());

        Snapshot snap = engine.snapshot();
        assertEquals(500L, snap.cash());
        assertTrue(snap.ledger().isEmpty());
        assertTrue(snap.purchaseOrders().isEmpty());
    }
}

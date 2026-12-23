package com.logixprime.sim;

import com.logixprime.sim.bot.RandomCommandBot;
import com.logixprime.sim.command.SetReorderRuleCommand;
import com.logixprime.sim.formula.InventoryFormulas;
import com.logixprime.sim.invariant.SimulationInvariants;
import com.logixprime.sim.model.Destination;
import com.logixprime.sim.model.LedgerEntryType;
import com.logixprime.sim.model.Product;
import com.logixprime.sim.model.Supplier;
import com.logixprime.sim.snapshot.LedgerEntrySnapshot;
import com.logixprime.sim.snapshot.Snapshot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReorderHoldingAndSoakTest {

    @Test
    @DisplayName("T18: EOQ with D=1200, S=50, H=6 equals 142")
    void t18_eoqCalculation() {
        assertEquals(142, InventoryFormulas.eoq(1200, 50, 6));
    }

    @Test
    @DisplayName("T19: Reorder point with d=20, L=4, z=1.65, sigmaD=10 equals 113 (SS=33)")
    void t19_reorderPointAndSafetyStock() {
        assertEquals(33, InventoryFormulas.safetyStock(1.65, 10.0, 4.0));
        assertEquals(113, InventoryFormulas.reorderPoint(20.0, 4.0, 1.65, 10.0));
    }

    @Test
    @DisplayName("T20: Stock stays low while goods are on order; no duplicate purchase")
    void t20_noDuplicateReorderWhileOnOrder() {
        SimConfig config = SimConfig.builder()
                .openingCash(100_000L)
                .addProduct(new Product("P1", "Widget", 0L))
                .openingStock("P1", 10)
                // Lead time 5 days (120 ticks) so it stays in transit across multiple day ends
                .addSupplier(new Supplier("S1", "Vendor", "P1", 100L, 120, 120, 0, 0))
                .addDestination(new Destination("D1", "City", 5))
                .offersPerDay(0)
                .build();

        SimEngine engine = new SimEngine(1L, config);
        assertTrue(engine.apply(new SetReorderRuleCommand("P1", "S1", 20, 50)).accepted());

        // Advance 4 full days (96 ticks). Day 1 end triggers PO of 50 (available=10, onOrder=0 -> 10 <= 20).
        // Days 2, 3, 4 ends have available=10, onOrder=50 -> 60 > 20, so NO duplicate PO!
        for (int t = 0; t < 4 * Clock.TICKS_PER_DAY; t++) {
            engine.tick();
        }

        Snapshot snap = engine.snapshot();
        assertEquals(1, snap.purchaseOrders().size(), "Expected exactly 1 reorder PO while on order");
        assertEquals(50, snap.inventory().get("P1").onOrder());
    }

    @Test
    @DisplayName("T22: Holding cost at day end creates one correct entry per product held")
    void t22_holdingCostAtDayEnd() {
        SimConfig config = SimConfig.builder()
                .openingCash(10_000L)
                .addProduct(new Product("P1", "Grain", 2L))
                .addProduct(new Product("P2", "Steel", 5L))
                .addProduct(new Product("P3", "Empty", 10L))
                .openingStock("P1", 100) // cost = 200
                .openingStock("P2", 40)  // cost = 200
                .openingStock("P3", 0)   // cost = 0 (not held)
                .addSupplier(new Supplier("S1", "S1", "P1", 100L, 24, 24, 0, 0))
                .addDestination(new Destination("D1", "City", 5))
                .offersPerDay(0)
                .build();

        SimEngine engine = new SimEngine(1L, config);
        for (int t = 0; t < Clock.TICKS_PER_DAY; t++) {
            engine.tick();
        }

        Snapshot snap = engine.snapshot();
        List<LedgerEntrySnapshot> holdingEntries = snap.ledger().stream()
                .filter(e -> e.type() == LedgerEntryType.HOLDING_COST)
                .toList();
        assertEquals(2, holdingEntries.size());
        assertEquals(-200L, holdingEntries.get(0).amount());
        assertEquals("P1@day1", holdingEntries.get(0).reference());
        assertEquals(-200L, holdingEntries.get(1).amount());
        assertEquals("P2@day1", holdingEntries.get(1).reference());
        assertEquals(9_600L, snap.cash());
    }

    @Test
    @DisplayName("T23: 1,000 days x 100 seeds with random command bot preserves all invariants every tick")
    void t23_soakTest100Seeds1000Days() {
        SimConfig config = SimConfig.defaultConfig();
        int totalTicks = 1000 * Clock.TICKS_PER_DAY;

        for (int seed = 1; seed <= 100; seed++) {
            SimEngine engine = new SimEngine(seed, config);
            RandomCommandBot bot = new RandomCommandBot(seed * 31L + 7L, engine);

            for (int t = 0; t < totalTicks; t++) {
                bot.act(engine);
                engine.tick();
                engine.assertCoreInvariants();
            }

            // Full deep invariant verification at end of each 1,000-day run
            SimulationInvariants.assertAllHold(engine.snapshot());
        }
    }

    @Test
    @DisplayName("T24: Single 1,000-day run finishes in under 10 seconds")
    void t24_thousandDayPerformanceTarget() {
        SimConfig config = SimConfig.defaultConfig();
        SimEngine engine = new SimEngine(2026L, config);
        RandomCommandBot bot = new RandomCommandBot(999L, engine);

        long startMs = System.currentTimeMillis();
        for (int t = 0; t < 1000 * Clock.TICKS_PER_DAY; t++) {
            bot.act(engine);
            engine.tick();
        }
        long elapsedMs = System.currentTimeMillis() - startMs;

        SimulationInvariants.assertAllHold(engine.snapshot());
        assertTrue(elapsedMs < 10_000L, "1,000-day run took " + elapsedMs + " ms (limit 10,000 ms)");
    }
}

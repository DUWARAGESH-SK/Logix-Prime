package com.logixprime.sim.cli;

import com.logixprime.sim.Clock;
import com.logixprime.sim.SimConfig;
import com.logixprime.sim.SimEngine;
import com.logixprime.sim.bot.RandomCommandBot;
import com.logixprime.sim.command.CommandLogEntry;
import com.logixprime.sim.formula.InventoryFormulas;
import com.logixprime.sim.invariant.SimulationInvariants;
import com.logixprime.sim.model.OrderStatus;
import com.logixprime.sim.snapshot.OrderSnapshot;
import com.logixprime.sim.snapshot.Snapshot;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Command-line runner for executing headless Phase 1 simulations and verifying replay determinism.
 *
 * <p>Usage: {@code ./gradlew :sim:run --args="--seed 42 --days 1000 --bot --check-invariants --verify-replay"}
 */
public final class SimCliRunner {
    private SimCliRunner() {
    }

    public static void main(String[] args) {
        long seed = 42L;
        int days = 100;
        boolean useBot = true;
        boolean checkInvariants = true;
        boolean verifyReplay = true;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--seed" -> seed = Long.parseLong(args[++i]);
                case "--days" -> days = Integer.parseInt(args[++i]);
                case "--bot" -> useBot = true;
                case "--no-bot" -> useBot = false;
                case "--check-invariants" -> checkInvariants = true;
                case "--verify-replay" -> verifyReplay = true;
                case "--no-replay" -> verifyReplay = false;
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }

        SimConfig config = SimConfig.defaultConfig();
        SimEngine engine = new SimEngine(seed, config, verifyReplay);
        RandomCommandBot bot = useBot ? new RandomCommandBot(seed ^ 0x5EED_B07L, engine) : null;

        int totalTicks = days * Clock.TICKS_PER_DAY;
        for (int t = 0; t < totalTicks; t++) {
            if (bot != null) {
                bot.act(engine);
            }
            engine.tick();
            if (checkInvariants) {
                engine.assertCoreInvariants();
            }
        }

        Snapshot snap = engine.snapshot();
        if (checkInvariants) {
            SimulationInvariants.assertAllHold(snap);
        }

        Map<OrderStatus, Integer> statusCounts = new EnumMap<>(OrderStatus.class);
        int delivered = 0;
        int onTime = 0;
        for (OrderSnapshot order : snap.orders().values()) {
            statusCounts.merge(order.status(), 1, Integer::sum);
            if (order.deliveredTick() >= 0) {
                delivered++;
                if (!order.late()) {
                    onTime++;
                }
            }
        }

        System.out.println("=== Logix Prime Phase 1 Simulation Summary ===");
        System.out.printf("Seed:          %d%n", seed);
        System.out.printf("Days / Ticks:  %d / %d%n", snap.day(), snap.tick());
        System.out.printf("Opening Cash:  %d minor units%n", snap.openingCash());
        System.out.printf("Final Cash:    %d minor units%n", snap.cash());
        System.out.printf("Ledger Entries:%d%n", snap.ledger().size());
        System.out.printf("Total Orders:  %d%n", snap.orders().size());
        System.out.printf("Total POs:     %d%n", snap.purchaseOrders().size());
        System.out.printf("OTIF:          %.2f%% (%d / %d)%n",
                InventoryFormulas.otif(onTime, delivered) * 100.0, onTime, delivered);
        System.out.printf("State Hash:    0x%016X%n", snap.stateHash());
        System.out.println("Order Statuses: " + statusCounts);

        if (verifyReplay) {
            long replayHash = replay(seed, config, totalTicks, engine.getCommandLog());
            if (replayHash != snap.stateHash()) {
                throw new IllegalStateException("Replay hash mismatch! original="
                        + Long.toHexString(snap.stateHash()) + ", replay=" + Long.toHexString(replayHash));
            }
            System.out.printf("Replay Check:  PASS (0x%016X, %d logged commands)%n",
                    replayHash, engine.getCommandLog().size());
        }
    }

    public static long replay(long seed, SimConfig config, int totalTicks, List<CommandLogEntry> log) {
        SimEngine replayEngine = new SimEngine(seed, config, false);
        int idx = 0;

        for (int t = 0; t < totalTicks; t++) {
            long current = replayEngine.currentTick();
            while (idx < log.size() && log.get(idx).tick() == current) {
                replayEngine.apply(log.get(idx).command());
                idx++;
            }
            replayEngine.tick();
        }
        long finalTick = replayEngine.currentTick();
        while (idx < log.size() && log.get(idx).tick() == finalTick) {
            replayEngine.apply(log.get(idx).command());
            idx++;
        }
        return replayEngine.stateHash();
    }
}

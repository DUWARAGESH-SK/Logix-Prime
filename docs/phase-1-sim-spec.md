# Phase 1 Spec: Simulation Core

Headless Java 17 module (`:sim`) that runs a logistics business for 1,000+ simulated days with deterministic seeded randomness and zero broken invariants.

## Scope
- **In:** tick engine, `SplitMix64` RNG, contracts/orders, inventory, procurement, append-only ledger, reorder rules, holding costs, invariant verifier, random command bot, CLI runner, JUnit 5 suite (`T01`-`T24`).
- **Out:** graphics, Android code, save files, maps, routing, fleet, fuel, drivers, disruptions, damage.

## Engine rules
- 1 tick = 1 simulated hour; 24 ticks = 1 day.
- Money is `long` minor units; quantities are `int`. State stores no floating-point money.
- Randomness comes solely from `SplitMix64` whose `long state` is part of world state.
- Never reads the system clock. Collections processed in sorted ID order (`TreeMap`).
- Same seed + same commands at same ticks => identical `stateHash()`.
- Rejected commands mutate nothing.

## Tick order
1. Receive purchase orders that are due (`dueTick <= tick`).
2. Progress picking, loading, dispatch, transit, delivery, and invoicing (at most one transition per order per tick).
3. Settle due invoices (`invoiceDueTick <= tick`).
4. Expire unaccepted offers (`tick > offerExpiryTick`) and flag active late orders (`tick > deadlineTick`).
5. At day end (`tick % 24 == 0`): charge holding costs, apply reorder rules, generate new contract offers.

## Core API
```java
CommandResult apply(Command command); // accepted, or rejected with a reason
List<Event> tick();                   // advance one hour
Snapshot snapshot();                  // read-only copy of state
long stateHash();                     // deterministic 64-bit hash
```

## Invariants
- `cash == openingCash + sum(ledgerEntries.amount)`.
- For every product: `openingStock + goodUnitsReceived == onHand + unitsLoadedOut`.
- For every product: `0 <= reserved <= onHand`.
- For every product: `reserved == sum(order.quantity for orders in ALLOCATED or PICKED)`.
- No order skips a state or exits a terminal state (`PAID`, `CANCELLED`, `EXPIRED`).

## Test matrix (`T01`-`T24`)
See `sim/src/test/java/com/logixprime/sim/`:
- `EngineAndLedgerTest`: T01-T05, T15
- `OrdersAndInventoryTest`: T06-T17, T21
- `ReorderHoldingAndSoakTest`: T18-T20, T22-T24
- `ArchitectureGuardTest`: enforces zero Android/libGDX imports and no system clock calls

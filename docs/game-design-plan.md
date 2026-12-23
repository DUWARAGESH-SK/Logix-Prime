# Logix Prime: Game Design and Build Plan

*Prepared for dk · 23 December 2026*

## 1. Vision and assumptions

Logix Prime is a mobile logistics simulator. The player runs a supply-chain company and wins by making good operational decisions: what to buy, where to store it, how to move it and which promises to make.

### Design pillars
- Every number has a cause the player can inspect.
- Every decision is a trade-off between cost, speed, reliability and cash.
- Sessions of 3 to 10 minutes work, and the business keeps running between them.
- Automation is earned: the player does a task by hand before hiring someone to do it.

### Confirmed working assumptions
- Standalone Android game, portrait, 2D map and dashboard UI.
- Single player and offline first, with cloud features later.
- One developer working part time with a coding agent.
- Native app written in Java 17 using libGDX. Logix Empire is a design reference only.

## 2. Areas
The game splits into six areas: supply, storage, transport, demand, economy and platform.

## 3. Workflows

### Core game loop
1. Read demand forecasts and open contracts.
2. Accept the contracts you can actually serve.
3. Procure stock and set reorder rules.
4. Allocate warehouse space, vehicles and drivers.
5. Plan routes and dispatch.
6. Handle disruptions such as breakdowns, delays, strikes or demand spikes.
7. Collect payment, review KPIs and reinvest.

### Order lifecycle
`OFFERED -> ACCEPTED -> ALLOCATED -> PICKED -> LOADED -> IN_TRANSIT -> DELIVERED -> INVOICED -> PAID`

Any active order can also become `DELAYED` (flag in Phase 1), `DAMAGED` (Phase 4), or `CANCELLED`. Unaccepted offers become `EXPIRED`.

## 4. Starting formulas
- **EOQ**: `sqrt(2 * D * S / H)` (rounded up)
- **Safety stock**: `z * sigma_d * sqrt(L)` (rounded up)
- **Reorder point**: `avg_daily_demand * L + SS` (rounded up)
- **Trip fuel**: `distance * base_consumption_per_km * (1 + k * load / capacity)`
- **OTIF**: `orders delivered on time and complete / total orders`

## 5. Repository layout
```text
logix-prime/
  sim/      pure Java 17: rules, tick engine, seeded RNG, CLI runner, JUnit 5 tests
  core/     libGDX: screens, map rendering, Scene2D UI (Phase 2+)
  android/  launcher, SQLite saves, platform services (Phase 2+)
  assets/   art, audio, JSON for cities, goods, vehicles, contracts
  docs/     specs and balance notes
```

## 6. Phases
| Phase | Est. Weeks | Deliverables | Exit criteria |
| --- | --- | --- | --- |
| 0. Pre-production | 2 | Design spec, paper prototype, libGDX spike | Stack fixed and core loop is fun on paper |
| 1. Simulation core | 3 | Tick engine, orders, inventory, ledger, seeded RNG | 1,000 simulated days run with no broken invariants |
| 2. Vertical slice | 4 | 1 region, 5 cities, 3 goods, 2 vehicle types, save | Full contract playable on phone |
| 3. MVP systems | 6 | All Must requirements, routing, maintenance, tutorial | New player finishes tutorial unaided |
| 4. Depth and balance | 4 | Disruptions, seasons, automation, tech tree | No single strategy dominates |
| 5. Polish and beta | 4 | UI polish, audio, perf, closed test | Performance targets met, no blockers |
| 6. Launch | 2 | Store listing, privacy policy, signed AAB | Live on Google Play |
| 7. Live operations | Ongoing | New regions, modes, events, cloud | Driven by retention and feedback |

**MVP boundary:** road transport only, one region, offline, no multiplayer, no monetisation.

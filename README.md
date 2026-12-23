# Logix Prime

A standalone, portrait-mode Android logistics simulator built in **Java 17** and **libGDX**.
Offline-first and deterministic: every number has an inspectable cause, and the simulation core runs headless with zero Android or libGDX dependencies.

## Status
- **Phase 1 — Simulation Core (`:sim`)**: Complete (tick engine, `SplitMix64` RNG, contracts/orders lifecycle, inventory conservation, prepaid procurement with lead-time variance & defects, append-only ledger, EOQ/SS/ROP formulas, reorder rules, holding costs, invariant verifier, random command bot, CLI runner, JUnit 5 suite `T01`–`T24`, and replay verifier).
- **Phase 2+ — Vertical Slice (`:core`, `:android`, `:assets`)**: Module skeletons ready.

## Repository Layout
```text
logix-prime/
  sim/      Pure Java 17 simulation core, CLI runner, JUnit 5 tests (T01-T24)
  core/     libGDX game screens, map rendering, Scene2D UI (Phase 2+)
  android/  Portrait Android launcher, SQLite save boundary (Phase 2+)
  assets/   Art, audio, and versioned JSON datasets
  docs/     Game design plan and Phase 1 specification
```

## Quick Commands

Run all tests (including `T01`–`T24`, the 100-seed × 1,000-day soak test, and `verifySimIsolation`):
```bash
gradle check
```

Run the headless CLI simulator and verify deterministic replay:
```bash
gradle :sim:run --args="--seed 42 --days 1000 --bot --check-invariants --verify-replay"
```

Include the `:android` module skeleton when an Android SDK is configured:
```bash
gradle -PincludeAndroid=true tasks
```

## Design Documents
- [Game Design and Build Plan](docs/game-design-plan.md)
- [Phase 1 Simulation Core Spec](docs/phase-1-sim-spec.md)

## License
See [LICENSE](LICENSE).

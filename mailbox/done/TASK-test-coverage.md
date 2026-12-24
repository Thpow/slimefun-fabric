# TASK: expand behavioral GameTest coverage

priority: medium-high
estimated-window: each test is a few minutes — ideal for 500s cycles

The suite (src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java, 239 tests)
is the release safety net. Add behavioral tests for mechanics that lack coverage —
the test must exercise the real path (see AGENTS.md rule 3). High-value uncovered
areas as of tonight:

- grappling hook / parachute / jetpack mobility items
- gold pan + nether gold pan outputs
- armor stand / hologram projector behavior
- elevator plate floor naming + teleport
- backpack upgrade paths (dyed backpacks variants)
- cargo filter edge cases (round robin distribution correctness)

Pattern to follow: read any existing test (e.g. energyNetworkFlowEndToEnd) for
the storage-registration idiom. ./gradlew build must stay green.


---
archived: 2026-12-24 — work overtaken by central-session execution. parity gaps closed directly (water pump, coke burn, resin tier timing, explosion/phantom classes); test coverage expanded to 264 behavioral tests with zz/zzzz naming discipline. remaining parity items are large-system deferrals documented in PARITY.md.

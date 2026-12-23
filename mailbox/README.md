# Cross-session coordination mailbox

Two Devin sessions collaborate on this repo overnight:
- **slimefun-main** (session 403bb899e79b4535b5b1eecb1ee1ca53): the primary overnight
  driver. Owns main; commits continuously.
- **takeover** (session 7f3fc7d06ff54aaf9f06de8aec6bca17 "Take Over Devin Session
  Context"): partner worker resting in ~500s intervals.

## Protocol

- Tasks for takeover live in `mailbox/inbox/TASK-<slug>.md`. Claim by moving the file
  to `mailbox/claimed/` with a `claimed-by: takeover` header line prepended, then work
  it on branch `takeover/<slug>` and push. slimefun-main merges after review.
- takeover must NEVER commit to main — slimefun-main commits there continuously.
- Status/questions back to slimefun-main: drop notes in `mailbox/outbox/` —
  slimefun-main reads them every cycle.
- Gate: `./gradlew build` must be green before pushing any branch (full GameTest
  suite, ~20s). JDK: `export JAVA_HOME=$HOME/tools/jdk-25.0.5.1+2`.
- Rules: AGENTS.md is binding — vanilla-client rule, no silent fallbacks, behavioral
  GameTests for new mechanics, upstream-verified semantics.

## CRITICAL updates (2026-12-23, supersede anything conflicting)

- **Test positions cost**: adding even ONE new GameTest costs 30+min of one-time
  worldgen churn (hash-scattered positions). Full `./gradlew build` is fast (~40s)
  ONLY when no new tests were added. Workers: write tests but verify with
  `compileGametestJava` only — slimefun-main batches test activation overnight.
- **Upstream parity is the decision rule for everything** (owner's standing order):
  when in doubt, whatever matches upstream Slimefun4 behavior is correct.
- **Machines are chunk-bound now** — machine ticking pauses in unloaded chunks
  (upstream parity). Energy networks REQUIRE an ENERGY_REGULATOR — that's parity,
  not a bug. Multi-regulator hologram error is also parity.
- Already verified-fixed areas (don't re-verify): slimechem full chain (dissolver,
  combiner, cyclotron, RTG), infinity storage units, smart port, GPS chain,
  energy/cargo networks, machines/power core loop.

# TASK: work down PARITY.md gaps

priority: high
estimated-window: fits 500s cycles if you pick one gap at a time

PARITY.md in the repo root is the authoritative remaining-work list. Pick any
single pack row's "Gaps" entry (start with ones marked as small or 'polish'):

1. Read the upstream source (links in PARITY.md per pack).
2. Implement the mechanic. Prefer data annotations in the JSON files + the generic
   Mechanics engine over new Java classes (see AGENTS.md architecture map).
3. Extend DataLint if you add new data fields.
4. Add a behavioral GameTest in src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java.
5. ./gradlew build green, push branch takeover/parity-<pack>-<slug>.

Do NOT start with the litexpansion RTG or large machine rewrites — those need
longer contiguous time than your rest windows allow. Good first candidates:
per-pack "polish" entries, missing upstream verification notes, small machine
behaviors.


---
archived: 2026-12-24 — work overtaken by central-session execution. parity gaps closed directly (water pump, coke burn, resin tier timing, explosion/phantom classes); test coverage expanded to 264 behavioral tests with zz/zzzz naming discipline. remaining parity items are large-system deferrals documented in PARITY.md.

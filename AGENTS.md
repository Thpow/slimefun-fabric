# slimefun-fabric runtime — agent guide

Server-side Fabric port of Slimefun4 + 37 addon packs for **Minecraft 26.3**, package
`com.slimefun.fabric`. Plain Gradle (not the parent's Kotlin DSL. Everything runs on
The task is to complete LiteXpansion solar panel + generator tier runtime parity in this Fabric port.

First read PARITY.md section for litexpansion and src/main/resources/slimefun/addons/litexpansion.json.
Upstream source is at C:/Users/thoma/omniworkers/upstream/litexpansion — read the actual Java for solar panels and generators before writing anything. Do not invent behavior; where you must deviate document it in the pack description.

Required work:
1. Verify electric.generators entries in litexpansion.json match upstream exactly (ADVANCED/HYBRID/ULTIMATE solar day+night rates, plus other generator types upstream defines: MAGMA_GENERATOR, CARBONADO_GENERATOR or whatever upstream actually has — verify by reading upstream source).
2. Implement any generator KIND not yet handled by the runtime in src/main/java/com/slimefun/fabric/electric/Electric.java: solar (exists — verify day window logic matches upstream LiteXpansion: upstream uses world time 0-12300 day, skylight 15, dimension logic), fuel-burning generators if upstream has them (upstream LiteXpansion DOES have fuel-based generators — check).
3. If solar panels already generate correctly through the generic runtime, write the missing piece instead: nether=always-day/end=always-night dimension nuance IF upstream does that (verify in upstream code first!).
4. Add behavioral GameTest methods in src/gametest/java/com/slimefun/fabric/SlimefunGameTest.java — but DO NOT modify existing tests. New @GameTest methods must have unique names prefixed litexGen.

HARD RULES (from AGENTS.md — read it):
- Never edit SlimefunMod.java, fabric.mod.json, slimefun.mixins.json, Mechanics.java — report wiring needs in ===NOTES=== instead.
- No hidden custom_data state. No invented behavior.
- Java package com.slimefun.fabric. Minecraft 26.3 API — check existing code for exact API usage patterns before writing new code.

CRITICAL FILE RULE: your pack data file is exactly src/main/resources/slimefun/addons/litexpansion.json — EDIT IN PLACE. Never create any new .json file. Files that do not exist yet are rejected automatically, so writes to invented paths waste your iterations.

CTX: AGENTS.md
CTX: src/main/java/com/slimefun/fabric/electric/Electric.java
CTX: src/main/resources/slimefun/addons/litexpansion.json

CONTEXT FILES:
... (truncated)

The context files got truncated. I need to read the actual files fully. Let me read:
1. PARITY.md (already have)
2. litexpansion.json (need full)
3. Electric.java (need full)
4. Upstream source at C:/Users/thoma/omniworkers/upstream/litexpansion

Let me read these files.I need to read the full files and the upstream source. Let me start by reading the key files.

# Core audit — worker/w20_coreaudit

Compared four gameplay paths with local Slimefun4 revision 5374034. Source references are relative to its Java source tree.

## Charge distribution

`core/networks/energy/EnergyNet.java` (157–250), `implementation/items/electric/machines/ElectricFurnace.java`, and `me/mrCookieSlime/Slimefun/Objects/SlimefunItem/abstractItems/AContainer.java` (350–405).

- Removed the pre-consumption capacitor ceiling that discarded generation on capacitor-free networks. Include buffered provider charge and saturate supply/demand instead of wrapping integers.
- Demand now measures missing consumer capacity rather than one tick of consumption. Partial deliveries persist locally and work draws from that buffer.
- Store surplus in capacitors first, then providers; exclude destroyed generators. Idle electric furnaces no longer advance or draw charge without a smelting recipe.
- `coreauditEnergyBuffers`: exercises regulator ticks with fuel, an idle furnace, then a nearly full capacitor and stored generator charge.

## Cargo channels and filters

`core/networks/cargo/{CargoNet,CargoNetworkTask,ItemFilter}.java`, `implementation/items/cargo/{AbstractCargoNode,AbstractFilterNode}.java`, `utils/SlimefunUtils.java`.

- Channels 0–15 and wraparound already agreed. Fixed loose comparisons accepting unrelated vanilla materials via two null IDs or distinct SF items sharing a base. Compare material and identity, then vanilla name and optional lore rather than all components.
- Basic outputs bypass filters. Explicit empty whitelists now reject everything; empty blacklists pass everything.
- `coreauditCargoChannelFilter`: real chest transfer, empty whitelist, isolation between 0 and 15, and material selection with lore disabled.
- Remaining difference: upstream initializes whitelist on placement. Fabric initializes it on first menu open; unconfigured empty nodes retain the existing pass-through behavior exercised by `cargoRoutesItems`. Legacy filters with entries retain whitelist semantics.

## Ancient Altar

`implementation/listeners/AncientAltarListener.java` (128–257, 311–359), `implementation/tasks/AncientAltarTask.java`.

- Reject short, oversized or incomplete rings before indexing. Check ingredient counts, retaining clockwise rotation and typed spawner handling.
- Prevent a second activation and pedestal withdrawals during the ritual by checking active positions in the same dimension.
- `coreauditAltarLocksRing`: incomplete ring, real catalyst use, duplicate attempt, locked pedestal and timed consumption.


## Talismans

`implementation/items/magical/talismans/{Talisman,MagicianTalisman,EnderTalisman}.java`, `implementation/listeners/TalismanListener.java`, `implementation/setup/SlimefunItemSetup.java` (talisman constructors), and `resources/tags/{miner,farmer,caveman}_talisman_triggers.json`.

- Corrected Magician metadata in `talismans.json`: upstream is non-consumable, non-canceling, 80% chance, with the `magician` message suffix (the port had consumable/canceling/100%).
- Implemented `Talisman.canEffectsBeApplied`: if any potion effect granted by that talisman is already active, activation fails before inventory lookup, so no item is consumed and no message/effect refresh occurs.
- Matched upstream's exact chance edge (`nextInt(100) > chance`; a roll equal to the configured chance still activates) and upstream's parent-research check when using an ender-infused variant.
- Removed `ancient_debris` from Miner triggers (it belongs only to Caveman upstream); Miner/Farmer doubling now uses the actual freshly spawned drop entities and counts instead of rolling block loot a second time, and sends the activation message only when a non-block drop was actually doubled.
- Hunter no longer doubles equipment, chested-horse inventory/chest items, or non-ravager saddles; ravager saddle drops remain eligible as upstream.
- Magician now follows upstream ordering and selection: build a uniform pool of individual enchantment/level combinations, do nothing (and do not trigger the talisman) when no enchantment applies, exclude books under the default `allow-enchantment-books=false`, and only then roll activation. Whirlwind no longer copies crit-arrow state, which upstream does not copy.
- Tests: `coreauditTalismanActiveEffectPreventsConsumption`, `coreauditTalismanChanceBoundary`, `coreauditMagicianBooksExcludedByDefault`, and `coreauditMinerDoublesActualFreshDrops`; the pre-existing magician test was corrected to deterministic upstream behavior.

## Verification and boundaries

JDK 25.0.2, `./gradlew build --no-daemon`: 83 required tests passed; DataLint 0 issues across 8,904 items. No new JSON fields. This review covers distribution, channel filtering, recipe activation and talisman triggers; network topology, full machine scheduling and ritual interruption/refunds were not exhaustively audited. The Anvil talisman uses the existing pre-break Fabric hook rather than upstream's post-`PlayerItemBreakEvent` restore tick, with the same player-visible durability outcome. `ENDER_<type>_TALISMAN` item entries are absent from the extracted item data entirely, so ender variants cannot currently be obtained even though trigger semantics are implemented.

## WIRING

Existing registrations cover the Java behavior changes. No startup or mixin additions. The extracted item table still needs the sixteen `ENDER_<type>_TALISMAN` entries (plus research membership in `ender_talismans`) generated or added by the integrator; adding them inside this worker's JSON-only additive-annotation scope would require inventing full item/model entries. To initialize new filtering nodes at placement, the integrator can add the following after registration in `SlimefunBlocks.resolve`, using its dimension/position key: `if ("CARGO_NODE_INPUT".equals(p.sfId()) || "CARGO_NODE_OUTPUT_ADVANCED".equals(p.sfId())) storage.machineState("cargo:" + key).putString("filter_type", "whitelist");`.

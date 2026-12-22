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

## Programmable androids

`implementation/items/androids/{ProgrammableAndroid,Instruction,MinerAndroid,WoodcutterAndroid,FarmerAndroid,FishermanAndroid,ButcherAndroid}.java`, `implementation/listeners/ButcherAndroidListener.java`, `me/mrCookieSlime/Slimefun/Objects/SlimefunItem/abstractItems/MachineFuel.java`, and `resources/config.yml` (`URID.custom-ticker-delay: 10`).

- Corrected the action cadence from 40 server ticks to upstream's default 10 server ticks per Slimefun tick. Doubled every fuel duration because upstream `MachineFuel` constructor arguments are seconds and are stored as `seconds * 2` Slimefun ticks (coal 16, coal block 160, lava bucket 200, fuel bucket 1000, uranium 5000, etc.).
- Matched `ProgrammableAndroid.tick` ordering: paused androids do not consume fuel; when fuel is empty, consuming one item and returning the empty bucket for liquid fuel consumes the entire action tick; fuel is decremented before instruction validation; invalid or type-unsupported instructions cost fuel but do not advance the script index.
- Corrected instruction gating: movement instructions are `NON_FIGHTER`, while both interface instructions are `NONE` and therefore usable by every android type.
- `MOVE_AND_DIG_*` now attempts movement even when the target is air or otherwise has no drops, as upstream does. Movement itself rejects occupied, out-of-height, or out-of-world-border targets. Miner digging uses a diamond pickaxe as the effective tool, skips blocks without drops/unbreakable blocks, checks the world border before breaking, and never breaks blocks carrying Slimefun data.
- Woodcutters now scan up to 160 connected logs but break exactly one log per `CHOP_TREE` action, collecting the log block itself rather than loot-table rolls. `CHOP_TREE` repeats without advancing while any in-bounds log remains and advances only after the faced block is no longer a log; bottom-log replanting behavior is retained, including dropping the sapling and still removing the log when the soil is unsuitable.
- Farmers now use upstream's fixed produce table rather than vanilla crop loot (wheat 1-2; potatoes/carrots/beetroots/cocoa/nether wart/sweet berries 1-3; no seeds), require the crop to be at maximum age and inside the world border, insert into output first, and reset age only when the produce stack fits completely.
- Fishermen now require water directly below the android, use upstream's 10%-per-tier catch chance, and use upstream's custom weighted table (four fish at weight 25 each, the listed junk items, saddle/name tag/nautilus shell at weight 1) rather than the vanilla fishing loot table or nearby-water scan.
- Butchers now use upstream targeting and damage: radius `4 + tier`, damage `4 * tier` (20 at tier 3), one valid non-player/non-armor-stand entity per action, only in the faced horizontal half-space. Kills collect nearby item drops, add the wither-skull/blaze-rod/vindicator-emerald bonus rules, and spawn the bonus 1-6 xp orb instead of instant-discarding victims.
- Android item/fuel interfaces now act only when the faced dispenser is the corresponding Slimefun `ANDROID_INTERFACE_ITEMS`/`ANDROID_INTERFACE_FUEL` block, matching upstream's `BlockStorage.check` guard. Output insertion now permits partial stacking across slots and reports only complete insertion to farmer logic.
- Tests: `coreauditAndroidFuelTimingAndPause`, `coreauditAndroidInvalidInstructionDoesNotAdvance`, `coreauditAndroidMoveAndDigMovesThroughAir`, `coreauditAndroidWoodcutterOneLogPerAction`, `coreauditAndroidFarmerFixedCropDrops`, `coreauditAndroidButcherTieredDamage`, and `coreauditAndroidFishermanCustomLootTable`.
- Remaining architectural difference: upstream has one fuel slot (menu slot 43), while Fabric exposes the shared two-input machine menu and scans both stored input slots. Upstream interface refuelling can move even invalid items into that single fuel slot; Fabric only pulls items valid for the android fuel class. Infinite-block-generator reduced-update optimization and protection-plugin/event cancellation hooks have no equivalent in this server-side port.

## Verification and boundaries

JDK 25.0.2, `./gradlew build --no-daemon`: 90 required tests passed; DataLint 0 issues across 8,904 items. No new JSON fields. This review covers distribution, channel filtering, recipe activation and talisman triggers; network topology, full machine scheduling and ritual interruption/refunds were not exhaustively audited. The Anvil talisman uses the existing pre-break Fabric hook rather than upstream's post-`PlayerItemBreakEvent` restore tick, with the same player-visible durability outcome. `ENDER_<type>_TALISMAN` item entries are absent from the extracted item data entirely, so ender variants cannot currently be obtained even though trigger semantics are implemented.

## WIRING

Existing registrations cover the Java behavior changes. No startup or mixin additions. The extracted item table still needs the sixteen `ENDER_<type>_TALISMAN` entries (plus research membership in `ender_talismans`) generated or added by the integrator; adding them inside this worker's JSON-only additive-annotation scope would require inventing full item/model entries. To initialize new filtering nodes at placement, the integrator can add the following after registration in `SlimefunBlocks.resolve`, using its dimension/position key: `if ("CARGO_NODE_INPUT".equals(p.sfId()) || "CARGO_NODE_OUTPUT_ADVANCED".equals(p.sfId())) storage.machineState("cargo:" + key).putString("filter_type", "whitelist");`.

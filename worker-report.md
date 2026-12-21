# FoxyMachines Port Report

## Summary
Ported the remaining un-implemented mechanics for the **FoxyMachines** addon pack based on upstream `foxymachines` reference implementations.

## Ported Features
- **Wands**: `POSITION_SELECTOR`, `FILL_WAND`, and `SPONGE_WAND` with charged block placements/removals and area volume limits.
- **Electric Machines**: `IMPROVEMENT_FORGE`, `POTION_MIXER`, `ELECTRIC_GOLD_REFINERY`, and `FORCEFIELD_DOME` routed via `FoxyElectricMixin` and `FoxyProduction` / `FoxyField`.
- **Combat & Weapons**: `CURSED_SWORD`, `CELESTIAL_SWORD`, and `ELUCIDATOR` on-hit bonuses (overheal absorption, status effects, armor-bypassing damage share, lightning strikes, self-harm risks).
- **Sacrificial Altar**: Multi-block pressure plate activation and mob sacrifice drop table integration.

## Upstream References
- `me.gallowsdove.foxymachines.implementation.tools.*`
- `me.gallowsdove.foxymachines.implementation.machines.*`
- `me.gallowsdove.foxymachines.implementation.weapons.*`
- `me.gallowsdove.foxymachines.listeners.SacrificialAltarListener`

## Deviations
- Used Fabric-native data component APIs for potion contents and lore updates instead of Bukkit item meta wrappers.

## Test List
- `foxyMachinesProductionAndWandsTest` in `SlimefunGameTest.java`.

## Wiring Required in Shared Files
1. `SlimefunMod.java`: ensure `new FoxyMachinesMechanics().onInitialize();` is invoked (already wired).
2. `slimefun.mixins.json`: register `FoxyElectricMixin`.

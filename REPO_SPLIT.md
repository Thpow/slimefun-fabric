# Repo architecture decision — unified monorepo (decided 2026-12-22)

The original plan was a per-addon repo split (core engine + 37 separate addon
repos + resourcepack repo). The split was designed, piloted and **proven
end-to-end**: six addons (dyedbackpacks, luckyblocks, slimytreetaps,
miniblocks, extragear, sfcalc) were fully extracted and ran composed from
external jars — including java-bearing composition with `/sfcalc` arriving
from the external jar, verified by the GameTest suite.

After the proof, the decision was made to **consolidate back to one unified
repository and one mod jar**, because:

- everything is one data-driven engine — addons share storage, machine
  runtime, mixins, HUD and pack generation, so independence was mostly nominal
- the single atomic GameTest suite across all 37 packs catches cross-pack
  regressions that isolated per-repo testing cannot see
- zero version skew and one release artifact for server owners vs 38 release
  pipelines and compile-against-stale-core friction
- extraction cost days of grind with zero user-facing benefit, plus a
  permanent per-refactor tax

**Kept from the experiment**: the composable data layer (per-addon electric
configs live in their own pack files and hot-merge — see `Addons` /
`SlimefunData.merge`), the classpath `slimefun-addon.json` loading mechanism
(external data addons still work for anyone who wants to write one), and the
data-quality fixes the extraction surfaced (44 sf-item reference fixes,
class-name alignment, `REACTOR_COOLANT_CELL` restoration, DataLint
machineRecipes validation).

**Kept separate**: `slimefun-fabric-resourcepack` — genuinely independent
(pure asset zip, no code coupling).

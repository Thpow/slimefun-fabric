# Per-addon repo split — design

Enduring objective: split the monorepo into per-addon repos under github.com/Thpow,
keeping the core engine in `slimefun-fabric`.

## Current state (why this is non-trivial)

- One gradle module, package `com.slimefun.fabric`, ~3.1 MB of Java across ~120 classes.
- Content is already data-driven: 37 addon JSON packs in `resources/slimefun/addons/*.json`
  (items, recipes, machine configs). Those move easily.
- Mechanics Java does NOT split cleanly: e.g. `CrystamaeHistoriaMechanics` uses
  `SlimefunStorage`, `MachineMenu`, `Mechanics` engine hooks, mixins. Cross-addon
  coupling exists (networks <-> electric runtime, infinity <-> core crafting).
- Mixins are global: 36 mixins in one `slimefun.mixins.json`; several serve multiple
  addons (`SlimefunBlockDropMixin`, carrier mixin).

## Recommended architecture

**slimefun-fabric (core)** — stays the main repo. Contains:
- Engine: data loading, item/block registry, storage, electric runtime, machine menus,
  guide, HUD, carriers, resource-pack generation, DataLint, GameTest harness.
- Core Slimefun content itself (the base pack — it is also "just an addon" data-wise).
- Published as a maven artifact `com.slimefun:slimefun-fabric-core:<version>`
  (GitHub Packages under Thpow) + a stable addon API module.

**Addon API surface** (to be designed as part of the split):
- `SlimefunAddon` entrypoint interface (exists) + registration hooks for:
  items/blocks/recipes/machine configs (data), interact/tick/break handlers,
  menu factories, mixin discovery per addon jar.
- Key decision: **mixins per-addon jar** — each addon jar carries its own
  `mixins.json`; fabric picks them up via `fabric.mod.json`. Mixin classes that are
  truly shared infrastructure stay in core.

**Per-addon repos** — `slimefun-fabric-<addon>` (37 repos). Each:
- Depends on the published core artifact (gradle `implementation`).
- Ships its JSON pack + addon-specific mechanics Java + its own mixins.
- Independent versioning, independent releases for MC 26.3 — servers compose
  the mod set they want; core + any subset of addons must plug together.

**slimefun-fabric-resourcepack** — the unified merged resource pack in its own
repo with its own release. Generated from core + all addon pack fragments at
release time; servers download one zip regardless of which addons they run
(glyphs/models for absent addons are simply unused).

**README** — the core repo README expands on every addon in the family and
links all repos. Final deliverable: all repos public under github.com/Thpow
with 26.3 releases, links listed.

## Migration plan (phased, each phase green-buildable)

1. **API extraction** — define the addon-facing API in core; refactor the worst
   coupling points (direct static references between addon mechanics classes) behind
   interfaces. No behavior change; full GameTest suite green throughout.
2. **Core artifact publishing** — gradle maven-publish to GitHub Packages; version
   scheme; CI workflow.
3. **Pilot addon extraction** — one self-contained addon first (candidate:
   `dyedbackpacks` or `sfcalc` — small, few hooks). New repo, builds against published
   core,GameTest smoke. Validates the whole pipeline end to end.
4. **Wave extraction** — remaining addons in order of coupling complexity:
   leaf addons first (hotbarpets, soundmuffler, slimefunorechunks, ...),
   deep-integration addons last (networks, infinity, slimetinker, supreme).
5. **Monorepo slimming** — as each addon leaves, its JSON + Java is deleted here;
   the monorepo becomes core + core slimefun content.

## Cost estimate / risks

- Phase 1 is the heavy lift: addon mechanics currently reach into core internals
  freely; designing API boundaries without behavior drift is careful work.
- Electric machine configs in `electric.json` mix all addons' machines in one file —
  needs per-addon splitting of the energy runtime config.
- The merged resource pack is generated from ALL content at once — needs a compose-step
  that merges per-addon pack fragments at server assembly time.
- Honest effort: multiple sessions. The pilot (phases 1-3) is the critical proof.

## Alternative considered

Per-addon gradle modules in ONE repo (no maven publishing, no 37 repos) — much cheaper,
but does not deliver independent versioning/releases. Rejected per objective wording.

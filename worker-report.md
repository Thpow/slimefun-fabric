# SlimefunWarfare Worker Report

- **Ported Machines / Mechanics**:
  - `BULLET_PRESS` (`BulletPress.java`): Electric press machine mapping inputs like iron/lead/uranium/gold ingots to bullet sets, and pyro powder to trinitrobulletene bullets.
  - `EXPLOSIVE_SYNTHESIZER` (`ExplosiveSynthesizer.java`): Pressure chamber mapping liquid nitrogen + kelp/coal/oil/sulfate inputs to high-tier explosives/compounds (Azidoazide Azide, Nitrogen Triiodide, Thioacetone).
  - `BOOMINATOR_9000` (`Boominator9000.java`): Electric smeltery mapping boosted uranium to enriched uranium.
  - `ELEMENTAL_REACTOR` (`ElementalReactor.java`): High-tier generator producing 16,384 J/t powered by Unpatentablium (4 hours) and Segganesson (1 hour).

- **Upstream References**:
  - `io.github.seggan.slimefunwarfare.machines.BulletPress`
  - `io.github.seggan.slimefunwarfare.machines.ExplosiveSynthesizer`
  - `io.github.seggan.slimefunwarfare.machines.Boominator9000`
  - `io.github.seggan.slimefunwarfare.machines.ElementalReactor`

- **Deviations**:
  - Leveraged the core generic Electric engine (`Electric.java`) via data-driven `machineRecipes` and `fuels` entries in `slimefunwarfare.json` rather than subclassing separate Java classes for each, preserving native Fabric serialization and performance.

- **GameTest List**:
  - `warfareElectricMachines`: exercises Bullet Press, Explosive Synthesizer, and Boominator 9000 recipes and progress ticks.
  - `warfareElementalReactor`: exercises fuel consumption and energy production rates for Segganesson and Unpatentablium.

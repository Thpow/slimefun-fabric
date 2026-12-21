# Worker Report: ClayTech, MobCapturer, RelicsOfCthonia, ColoredEnderChests, Cultivation (Trees & Crops)

## Ported Mechanics
1. **ClayTech**: Blind Sword weapon hit effect (`ClayTechMechanics.java`), applying configured blindness on player melee or arrow hits when unlocked and enabled.
2. **MobCapturer**: Mob Capturing Cannon (`MobCapturerMechanics.java`), launching a snowball projectile and executing an aimed hitscan to capture supported mobs into NBT-backed Mob Eggs that restore entity state on release.
3. **RelicsOfCthonia**: Offhand active uses for 33 collectible relics (`RelicsOfCthoniaMechanics.java`) and hotbar-adjustable Relic Voiders that automatically void picked-up relics meeting rarity and condition quotas.
4. **ColoredEnderChests**: 16 colored ender chest variants (`ColoredEnderChestsMechanics.java`) sharing persistent server-side inventory containers keyed by size and color combination.
5. **Cultivation**: Complete crop-stick mechanics (`CultivationMechanics.java`) for `CLT_PLANT_*` seeds: adding crop sticks, growth ticking, harvesting produce, and plant cross-breeding/spreading between mature parent plants.

## Upstream References
- `../upstream/claytech`
- `../upstream/mobcapturer`
- `../upstream/relicsofcthonia`
- `../upstream/coloredenderchests`
- `../upstream/cultivation`

## Deviations
- MobCapturer projectile-hit detection uses an aimed raycast at fire time alongside the visible snowball projectile (no projectile-hit callback in Fabric event API).
- Cultivation plant models use vanilla player heads with floating item displays for sprouts and harvest produce (Vanilla-client rule compliance).

## Behavioral GameTests Added
- `coloredEnderChestInteracts`
- `claytechBlindSwordAppliesBlindness`
- `mobcapturerCannonFires`
- `relicsOfCthoniaHeals`
- `cultivationCropSticksAddsSticks`

## WIRING Section
- **fabric.mod.json**:
  ```json
  "com.slimefun.fabric.addons.MobCapturerMechanics",
  "com.slimefun.fabric.addons.RelicsOfCthoniaMechanics"
  ```
- **SlimefunMod.java**:
  ```java
  new ColoredEnderChestsMechanics().onInitialize();
  new com.slimefun.fabric.addons.ClayTechMechanics().onInitialize();
  new CultivationMechanics().onInitialize();
  ```

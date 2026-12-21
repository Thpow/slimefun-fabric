package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * CrystamaeHistoria magic system: Liquefaction Basin, Charged Plates,
 * Stave Configurator, Stave casting (8 upstream-verified tier1 spells),
 * and Chronicler Panel storied items.
 *
 * <p>Verified against upstream Sefiraat/CrystamaeHistoria:
 * {@code InstancePlate}, {@code InstanceStave}, {@code SpellCastListener},
 * {@code ChroniclerPanelCache}, and tier1 spells: Heal, Fireball,
 * CallLightning, Launch, FireNova, FrostNova, HealingMist, AirNova.
 */
public final class CrystamaeHistoriaMagic implements ModInitializer {

    static final String SLOT_PREFIX = "Right Click / ";
    static final String SLOT_CRYSTA = " / Crysta: ";
    static final String PLATE_PREFIX = "Spell: ";
    static final String PLATE_CRYSTA = "Crysta: ";
    static final String LEGACY_PLATE = "Heal / Crysta: ";
    static final String STORIED_PREFIX = "Storied: ";

    private static final int[] BASIN_CAPS = {500, 1250, 2500, 5000, 10000};
    private static final Map<String, Integer> CRYSTAL_VALUES = Map.of(
            "COMMON", 1, "UNCOMMON", 3, "RARE", 10, "EPIC", 25, "MYTHICAL", 50, "UNIQUE", 2);
    private static final List<String> ELEMENTS = List.of(
            "ELEMENTAL", "MECHANICAL", "ALCHEMICAL", "HISTORICAL", "HUMAN",
            "ANIMAL", "CELESTIAL", "VOID", "PHILOSOPHICAL");

    /** Upstream tier1 spell definitions (recipe elements, cooldown, cost). */
    record SpellDef(
            String id,
            String displayName,
            Set<String> elements,
            double cooldownSeconds,
            boolean cooldownDivided,
            int crystaCost,
            boolean crystaMultiplied,
            double range) {

        int costFor(int tier) {
            return crystaMultiplied ? crystaCost * tier : crystaCost;
        }

        long cooldownMillisFor(int tier) {
            double cd = cooldownDivided ? cooldownSeconds / tier : cooldownSeconds;
            return (long) (cd * 1000L);
        }
    }

    static final Map<String, SpellDef> SPELLS = buildSpells();
    private static final Map<String, SpellDef> SPELLS_BY_NAME = buildSpellsByName();

    private static Map<String, SpellDef> buildSpells() {
        Map<String, SpellDef> map = new LinkedHashMap<>();
        register(map, "HEAL", "Heal", Set.of("HUMAN", "CELESTIAL", "PHILOSOPHICAL"), 10, true, 10, true, 0);
        register(map, "FIREBALL", "Fireball", Set.of("ELEMENTAL", "HUMAN", "CELESTIAL"), 0.5, false, 1, true, 0);
        register(map, "CALL_LIGHTNING", "Call Lightning", Set.of("ELEMENTAL", "MECHANICAL", "HISTORICAL"), 50, true, 5, true, 100);
        register(map, "LAUNCH", "Launch", Set.of("MECHANICAL", "CELESTIAL", "VOID"), 60, false, 15, true, 5);
        register(map, "FIRE_NOVA", "Fire Nova", Set.of("ELEMENTAL", "CELESTIAL", "VOID"), 20, true, 10, false, 10);
        register(map, "FROST_NOVA", "Frost Nova", Set.of("ELEMENTAL", "MECHANICAL", "VOID"), 20, true, 10, false, 10);
        register(map, "HEALING_MIST", "Healing Mist", Set.of("CELESTIAL", "VOID", "PHILOSOPHICAL"), 100, true, 10, true, 10);
        register(map, "AIR_NOVA", "Air Nova", Set.of("ELEMENTAL", "MECHANICAL", "ANIMAL"), 20, true, 10, false, 10);
        return Map.copyOf(map);
    }

    private static void register(Map<String, SpellDef> map, String id, String name,
            Set<String> elements, double cd, boolean cdDiv, int cost, boolean costMult, double range) {
        map.put(id, new SpellDef(id, name, elements, cd, cdDiv, cost, costMult, range));
    }

    private static Map<String, SpellDef> buildSpellsByName() {
        Map<String, SpellDef> map = new LinkedHashMap<>();
        for (SpellDef s : SPELLS.values()) {
            map.put(s.displayName(), s);
        }
        return Map.copyOf(map);
    }

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND
                    || !Addons.isEnabled("crystamaehistoria")) {
                return InteractionResult.PASS;
            }
            return useMachine(sp, hit.getBlockPos());
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND
                    || player.isShiftKeyDown() || !Addons.isEnabled("crystamaehistoria")) {
                return InteractionResult.PASS;
            }
            return castFromStave(sp, player.getMainHandItem());
        });
    }

    static InteractionResult castFromStave(ServerPlayer sp, ItemStack stave) {
        String id = SlimefunItems.idOf(stave);
        int tier = staveTier(id);
        if (tier == 0 || stave.getCount() != 1) {
            return InteractionResult.PASS;
        }
        var lines = new ArrayList<>(stave.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).getString();
            if (!line.startsWith(SLOT_PREFIX)) {
                continue;
            }
            int sep = line.indexOf(SLOT_CRYSTA, SLOT_PREFIX.length());
            if (sep < 0) {
                return InteractionResult.FAIL;
            }
            String spellName = line.substring(SLOT_PREFIX.length(), sep);
            SpellDef spell = SPELLS_BY_NAME.get(spellName);
            if (spell == null) {
                return InteractionResult.FAIL;
            }
            int charge;
            try {
                charge = Integer.parseInt(line.substring(sep + SLOT_CRYSTA.length()));
            } catch (NumberFormatException ex) {
                return InteractionResult.FAIL;
            }
            int cost = spell.costFor(tier);
            long now = System.currentTimeMillis();
            CustomData data = stave.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
            if (charge < cost) {
                sp.sendSystemMessage(Component.literal("Cast failed: Not enough Crysta (" + cost + " required)."), true);
                return InteractionResult.FAIL;
            }
            if (data.copyTag().getLongOr("cry_right_ready", 0L) > now) {
                sp.sendSystemMessage(Component.literal("Cast failed: Spell is on cooldown."), true);
                return InteractionResult.FAIL;
            }
            executeSpell(sp, spell, tier);
            lines.set(i, Component.literal(SLOT_PREFIX + spell.displayName() + SLOT_CRYSTA + (charge - cost)));
            stave.set(DataComponents.LORE, new ItemLore(lines));
            stave.set(DataComponents.CUSTOM_DATA,
                    data.update(tag -> tag.putLong("cry_right_ready", now + spell.cooldownMillisFor(tier))));
            sp.sendSystemMessage(Component.literal("Casting spell: " + spell.id()), true);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static void executeSpell(ServerPlayer sp, SpellDef spell, int tier) {
        ServerLevel level = sp.level();
        switch (spell.id()) {
            case "HEAL" -> {
                sp.heal(2 * tier);
                level.sendParticles(ParticleTypes.HEART, sp.getX(), sp.getY() + 1, sp.getZ(), 10, 0.4, 0.4, 0.4, 0);
            }
            case "FIREBALL" -> {
                Vec3 look = sp.getLookAngle().normalize();
                Vec3 spawn = sp.getEyePosition().add(look.scale(1.0));
                SmallFireball fireball = new SmallFireball(level, sp, look.scale(1.5));
                fireball.setPos(spawn.x, spawn.y, spawn.z);
                level.addFreshEntity(fireball);
            }
            case "CALL_LIGHTNING" -> {
                Vec3 start = sp.getEyePosition();
                Vec3 end = start.add(sp.getLookAngle().scale(spell.range()));
                HitResult hit = level.clip(new ClipContext(
                        start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp));
                if (hit.getType() == HitResult.Type.BLOCK) {
                    Vec3 loc = hit.getLocation();
                    LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
                    if (bolt != null) {
                        bolt.setPos(loc.x, loc.y, loc.z);
                        level.addFreshEntity(bolt);
                    }
                }
            }
            case "LAUNCH" -> {
                Vec3 vel = sp.getLookAngle().normalize().scale(spell.range() * tier);
                sp.setDeltaMovement(vel);
                sp.markHurt();
            }
            case "FIRE_NOVA" -> {
                AABB area = sp.getBoundingBox().inflate(spell.range());
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != sp && e.isAlive())) {
                    target.hurtServer(level, level.damageSources().magic(), 3.0F * tier);
                    target.igniteForTicks(80);
                    level.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1, target.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
                }
                level.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 1, sp.getZ(), 24, 2.0, 0.4, 2.0, 0.05);
            }
            case "FROST_NOVA" -> {
                AABB area = sp.getBoundingBox().inflate(spell.range());
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != sp && e.isAlive())) {
                    target.hurtServer(level, level.damageSources().magic(), 2.0F * tier);
                    target.setTicksFrozen(target.getTicksFrozen() + 60);
                    level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY() + 1, target.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
                }
                level.sendParticles(ParticleTypes.SNOWFLAKE, sp.getX(), sp.getY() + 1, sp.getZ(), 24, 2.0, 0.4, 2.0, 0.05);
            }
            case "HEALING_MIST" -> {
                AABB area = sp.getBoundingBox().inflate(spell.range());
                for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, area, ServerPlayer::isAlive)) {
                    target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1));
                    level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + 1, target.getZ(), 5, 0.4, 0.4, 0.4, 0);
                    level.sendParticles(ParticleTypes.CLOUD, target.getX(), target.getY() + 1, target.getZ(), 4, 0.5, 0.5, 0.5, 0);
                }
            }
            case "AIR_NOVA" -> {
                AABB area = sp.getBoundingBox().inflate(spell.range());
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, e -> e != sp && e.isAlive())) {
                    target.hurtServer(level, level.damageSources().magic(), 1.0F * tier);
                    Vec3 push = target.position().subtract(sp.position()).normalize().scale(1.2);
                    target.setDeltaMovement(target.getDeltaMovement().add(push.x, 0.4, push.z));
                    target.markHurt();
                    level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY() + 1, target.getZ(), 3, 0.2, 0.2, 0.2, 0);
                }
            }
            default -> {}
        }
    }

    static InteractionResult useMachine(ServerPlayer player, BlockPos pos) {
        var level = player.level();
        String machine = SlimefunBlocks.idAt(level, pos);
        if (machine == null) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getMainHandItem();
        String id = SlimefunItems.idOf(held);

        // Chronicler Panel: mark held item as storied.
        if (machine.matches("CRY_CHRONICLER_PANEL_[1-5]") && !held.isEmpty() && held.getCount() == 1) {
            int panelTier = machine.charAt(machine.length() - 1) - '0';
            var lore = new ArrayList<>(held.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            if (lore.stream().anyMatch(l -> l.getString().startsWith(STORIED_PREFIX))) {
                player.sendSystemMessage(Component.literal("Crystamae Historia: This item is already storied."));
                return InteractionResult.FAIL;
            }
            lore.add(Component.literal(STORIED_PREFIX + "Tier " + panelTier));
            held.set(DataComponents.LORE, new ItemLore(lore));
            player.sendSystemMessage(Component.literal("Crystamae Historia: Chronicled " + held.getHoverName().getString() + " (Tier " + panelTier + ")."));
            return InteractionResult.SUCCESS;
        }

        // Stave Configurator: bind charged plate in offhand to stave in main hand.
        if ("CRY_STAVE_CONFIGURATOR".equals(machine) && staveTier(id) > 0 && held.getCount() == 1) {
            ItemStack plate = player.getOffhandItem();
            var lines = new ArrayList<>(held.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            if (lines.stream().anyMatch(l -> l.getString().startsWith(SLOT_PREFIX))) {
                return InteractionResult.FAIL;
            }
            if (!"CRY_CHARGED_PLATE_1".equals(SlimefunItems.idOf(plate))) {
                return InteractionResult.FAIL;
            }
            SpellDef spell = plateSpell(plate);
            int charge = plateCharge(plate);
            if (spell == null || charge < 0) {
                return InteractionResult.FAIL;
            }
            lines.add(Component.literal(SLOT_PREFIX + spell.displayName() + SLOT_CRYSTA + charge));
            held.set(DataComponents.LORE, new ItemLore(lines));
            plate.shrink(1);
            player.sendSystemMessage(Component.literal("Crystamae Historia: Bound " + spell.displayName() + " to Right Click slot."));
            return InteractionResult.SUCCESS;
        }

        // Liquefaction Basin: dissolve crystals or craft/recharge charged plates.
        if (!machine.matches("CRY_LIQUEFACTION_BASIN_[1-5]")) {
            return InteractionResult.PASS;
        }
        var storage = SlimefunStorage.get(level.getServer());
        String key = basinKey(level, pos);
        var contents = storage.machineState(key);
        int total = ELEMENTS.stream().mapToInt(e -> contents.getIntOr(e, 0)).sum();
        if (held.isEmpty()) {
            player.sendSystemMessage(Component.literal("Basin: " + total + " crysta. " + contents));
            return InteractionResult.SUCCESS;
        }
        if (id == null) {
            return InteractionResult.PASS;
        }
        String[] parts = id.split("_");
        if (parts.length == 4 && parts[0].equals("CRY") && parts[1].equals("CRYSTAL")
                && CRYSTAL_VALUES.containsKey(parts[2]) && ELEMENTS.contains(parts[3])) {
            int volume = CRYSTAL_VALUES.get(parts[2]) * held.getCount();
            int cap = BASIN_CAPS[machine.charAt(machine.length() - 1) - '1'];
            if (total + volume > cap) {
                return InteractionResult.FAIL;
            }
            contents.putInt(parts[3], contents.getIntOr(parts[3], 0) + volume);
            storage.touchMachines();
            held.shrink(held.getCount());
            return InteractionResult.SUCCESS;
        }
        boolean recharge = id.equals("CRY_CHARGED_PLATE_1");
        if (!recharge && !id.equals("CRY_SPELL_PLATE_1")) {
            return InteractionResult.PASS;
        }
        List<String> top = ELEMENTS.stream()
                .filter(e -> contents.getIntOr(e, 0) > 0)
                .sorted(Comparator.comparingInt((String e) -> contents.getIntOr(e, 0)).reversed())
                .limit(3)
                .toList();
        if (top.size() < 3) {
            return InteractionResult.FAIL;
        }
        SpellDef matched = matchRecipe(top);
        if (matched == null) {
            return InteractionResult.FAIL;
        }
        int previous = 0;
        if (recharge) {
            SpellDef existing = plateSpell(held);
            if (existing == null || !existing.id().equals(matched.id())) {
                return InteractionResult.FAIL;
            }
            previous = plateCharge(held);
        }
        if (previous < 0 || previous > Integer.MAX_VALUE - total) {
            return InteractionResult.FAIL;
        }
        storage.clearMachineState(key);
        storage.touchMachines();
        ItemStack output = SlimefunItems.stack("CRY_CHARGED_PLATE_1");
        var lore = new ArrayList<>(output.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.add(Component.literal(PLATE_PREFIX + matched.displayName()));
        lore.add(Component.literal(PLATE_CRYSTA + (previous + total)));
        output.set(DataComponents.LORE, new ItemLore(lore));
        held.shrink(1);
        if (held.isEmpty()) {
            player.setItemInHand(InteractionHand.MAIN_HAND, output);
        } else if (!player.getInventory().add(output)) {
            player.drop(output, false, Prediction.SERVER_ONLY);
        }
        player.sendSystemMessage(Component.literal("Crystamae Historia: Charged plate with " + matched.displayName() + " (" + (previous + total) + " crysta)."));
        return InteractionResult.SUCCESS;
    }

    static SpellDef matchRecipe(List<String> topThree) {
        if (topThree.size() < 3) {
            return null;
        }
        for (SpellDef spell : SPELLS.values()) {
            if (topThree.containsAll(spell.elements())) {
                return spell;
            }
        }
        return null;
    }

    static int staveTier(String id) {
        if (id == null) {
            return 0;
        }
        return switch (id) {
            case "CRY_STAVE_1" -> 1;
            case "CRY_STAVE_2" -> 2;
            case "CRY_STAVE_3" -> 3;
            default -> 0;
        };
    }

    static String basinKey(Level level, BlockPos pos) {
        return "cry_basin:" + level.dimension().identifier() + ";" + pos.asLong();
    }

    static SpellDef plateSpell(ItemStack plate) {
        for (var line : plate.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(PLATE_PREFIX)) {
                return SPELLS_BY_NAME.get(text.substring(PLATE_PREFIX.length()));
            }
            if (text.startsWith(LEGACY_PLATE)) {
                return SPELLS.get("HEAL");
            }
        }
        return null;
    }

    static int plateCharge(ItemStack plate) {
        for (var line : plate.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(PLATE_CRYSTA)) {
                try {
                    return Integer.parseInt(text.substring(PLATE_CRYSTA.length()));
                } catch (NumberFormatException ignored) {
                    return -1;
                }
            }
            if (text.startsWith(LEGACY_PLATE)) {
                try {
                    return Integer.parseInt(text.substring(LEGACY_PLATE.length()));
                } catch (NumberFormatException ignored) {
                    return -1;
                }
            }
        }
        return -1;
    }
}

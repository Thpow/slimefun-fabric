package com.slimefun.fabric;

import java.util.ArrayList;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Stave spell casting, following upstream InstancePlate/InstanceStave/SpellType.
 *  Spell semantics per upstream tier1 spell classes: cost/cooldown scaling verified
 *  against SpellCoreBuilder(cooldownSeconds, cooldownDivided, range, rangeMultiplied,
 *  crystaCost, crystaMultiplied). */
public final class CrystamaeHistoriaMagic implements ModInitializer {
    /** Upstream SpellType tier1 parameters for the implemented instant/ simple spells. */
    record SpellDef(String id, double cooldownSeconds, boolean cooldownDivided, double range,
                    boolean rangeMultiplied, int crystaCost, boolean crystaMultiplied,
                    java.util.List<String> recipeElements) {
        double cost(int tier) { return crystaMultiplied ? crystaCost * tier : crystaCost; }
        long cooldownMillis(int tier) {
            double cd = cooldownDivided ? cooldownSeconds / tier : cooldownSeconds;
            return (long) (cd * 1000);
        }
        double range(int tier) { return rangeMultiplied ? range * tier : range; }
    }

    static final java.util.Map<String, SpellDef> SPELLS = new java.util.LinkedHashMap<>();
    static {
        // upstream tier1 recipes: RecipeSpell(tier, element1, element2, element3)
        SPELLS.put("HEAL", new SpellDef("HEAL", 10, true, 0, false, 10, true,
                java.util.List.of("HUMAN", "CELESTIAL", "PHILOSOPHICAL")));
        SPELLS.put("LAUNCH", new SpellDef("LAUNCH", 60, false, 5, true, 15, true,
                java.util.List.of("MECHANICAL", "CELESTIAL", "VOID")));
        SPELLS.put("TELEPORT", new SpellDef("TELEPORT", 20, true, 20, false, 5, true,
                java.util.List.of("ELEMENTAL", "HISTORICAL", "VOID")));
        SPELLS.put("SQUALL", new SpellDef("SQUALL", 2000, true, 0, false, 10, true,
                java.util.List.of("ALCHEMICAL", "HISTORICAL", "VOID")));
        SPELLS.put("HEALING_MIST", new SpellDef("HEALING_MIST", 100, true, 10, false, 10, true,
                java.util.List.of("CELESTIAL", "VOID", "PHILOSOPHICAL")));
        SPELLS.put("CHILL_WIND", new SpellDef("CHILL_WIND", 120, true, 7, false, 25, true,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "VOID")));
        SPELLS.put("CALL_LIGHTNING", new SpellDef("CALL_LIGHTNING", 50, true, 100, false, 5, true,
                java.util.List.of("ELEMENTAL", "MECHANICAL", "HISTORICAL")));
        SPELLS.put("ESCAPE_ROPE", new SpellDef("ESCAPE_ROPE", 3600, true, 0, false, 30, false,
                java.util.List.of("HISTORICAL", "CELESTIAL", "VOID")));
        SPELLS.put("BRIGHT", new SpellDef("BRIGHT", 2000, true, 0, false, 10, false,
                java.util.List.of("ALCHEMICAL", "HISTORICAL", "CELESTIAL")));
        SPELLS.put("GROW_UP", new SpellDef("GROW_UP", 360, false, 5, true, 50, true,
                java.util.List.of("MECHANICAL", "ANIMAL", "VOID")));
        SPELLS.put("HEARTHSTONE", new SpellDef("HEARTHSTONE", 300, true, 0, false, 25, false,
                java.util.List.of("MECHANICAL", "HUMAN", "PHILOSOPHICAL")));
        SPELLS.put("BLOOD_MAGICS", new SpellDef("BLOOD_MAGICS", 100, true, 7, false, 20, false,
                java.util.List.of("ALCHEMICAL", "HISTORICAL", "PHILOSOPHICAL")));
        SPELLS.put("BREAK", new SpellDef("BREAK", 10, true, 50, true, 5, true,
                java.util.List.of("ELEMENTAL", "MECHANICAL", "ALCHEMICAL")));
        SPELLS.put("ENDERMANS_VEIL", new SpellDef("ENDERMANS_VEIL", 20, true, 20, false, 20, true,
                java.util.List.of("ELEMENTAL", "HISTORICAL", "PHILOSOPHICAL")));
        SPELLS.put("SHROUD", new SpellDef("SHROUD", 40, true, 10, true, 5, true,
                java.util.List.of("ALCHEMICAL", "HUMAN", "VOID")));
        SPELLS.put("PHILOSOPHERS_STONE", new SpellDef("PHILOSOPHERS_STONE", 10, true, 50, true, 5, true,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "PHILOSOPHICAL")));
        SPELLS.put("LOVE_POTION", new SpellDef("LOVE_POTION", 60, true, 5, true, 25, true,
                java.util.List.of("ALCHEMICAL", "ANIMAL", "CELESTIAL")));
        SPELLS.put("WITHER_WEATHER", new SpellDef("WITHER_WEATHER", 5, true, 0, false, 20, true,
                java.util.List.of("HUMAN", "ANIMAL", "VOID")));
        SPELLS.put("OVIPAROUS", new SpellDef("OVIPAROUS", 20, true, 10, true, 5, true,
                java.util.List.of("MECHANICAL", "ANIMAL", "PHILOSOPHICAL")));
        SPELLS.put("FIREBALL", new SpellDef("FIREBALL", 0.5, false, 0, false, 1, true,
                java.util.List.of("ELEMENTAL", "HUMAN", "CELESTIAL")));
        SPELLS.put("FIRE_NOVA", new SpellDef("FIRE_NOVA", 20, true, 10, false, 10, false,
                java.util.List.of("ELEMENTAL", "CELESTIAL", "VOID")));
        SPELLS.put("FROST_NOVA", new SpellDef("FROST_NOVA", 20, true, 10, false, 10, false,
                java.util.List.of("ELEMENTAL", "MECHANICAL", "VOID")));
        SPELLS.put("AIR_NOVA", new SpellDef("AIR_NOVA", 20, true, 10, false, 10, false,
                java.util.List.of("ELEMENTAL", "MECHANICAL", "ANIMAL")));
        SPELLS.put("ETHEREAL_FLOW", new SpellDef("ETHEREAL_FLOW", 720, true, 0, false, 10, false,
                java.util.List.of("HISTORICAL", "VOID", "PHILOSOPHICAL")));
        SPELLS.put("TEMPEST", new SpellDef("TEMPEST", 200, true, 20, false, 10, true,
                java.util.List.of("ELEMENTAL", "MECHANICAL", "VOID")));
        SPELLS.put("GYROSCOPIC", new SpellDef("GYROSCOPIC", 40, true, 15, false, 25, true,
                java.util.List.of("MECHANICAL", "ANIMAL", "CELESTIAL")));
        SPELLS.put("PUSH", new SpellDef("PUSH", 100, true, 30, false, 5, true,
                java.util.List.of("MECHANICAL", "HUMAN", "CELESTIAL")));
        SPELLS.put("VACUUM", new SpellDef("VACUUM", 100, true, 30, false, 10, true,
                java.util.List.of("MECHANICAL", "HUMAN", "VOID")));
        SPELLS.put("GRAVITY", new SpellDef("GRAVITY", 300, true, 0, false, 25, false,
                java.util.List.of("MECHANICAL", "ALCHEMICAL", "CELESTIAL")));
        // upstream FanOfArrows: SpellCoreBuilder(10,true,20,true,10,false) elements MECHANICAL/HISTORICAL/HUMAN
        SPELLS.put("FAN_OF_ARROWS", new SpellDef("FAN_OF_ARROWS", 10, true, 20, true, 10, false,
                java.util.List.of("MECHANICAL", "HISTORICAL", "HUMAN")));
        // upstream EarthNova: (20,true,10,false,10,false) elements ELEMENTAL/MECHANICAL/PHILOSOPHICAL
        SPELLS.put("EARTH_NOVA", new SpellDef("EARTH_NOVA", 20, true, 10, false, 10, false,
                java.util.List.of("ELEMENTAL", "MECHANICAL", "PHILOSOPHICAL")));
        // upstream PoisonNova: (20,true,20,true,10,true) elements ALCHEMICAL/ANIMAL/VOID
        SPELLS.put("POISON_NOVA", new SpellDef("POISON_NOVA", 20, true, 20, true, 10, true,
                java.util.List.of("ALCHEMICAL", "ANIMAL", "VOID")));
        // upstream AncientDefence: (60,true,5,false,20,true) elements ELEMENTAL/HISTORICAL/HUMAN
        SPELLS.put("ANCIENT_DEFENCE", new SpellDef("ANCIENT_DEFENCE", 60, true, 5, false, 20, true,
                java.util.List.of("ELEMENTAL", "HISTORICAL", "HUMAN")));
        // upstream Compass: (10,false,20,true,10,true) ticking elements MECHANICAL/ALCHEMICAL/HUMAN
        SPELLS.put("COMPASS", new SpellDef("COMPASS", 10, false, 20, true, 10, true,
                java.util.List.of("MECHANICAL", "ALCHEMICAL", "HUMAN")));
        // summon batch — upstream all instant, count = stave level, temporary mobs
        SPELLS.put("FLAME_SPRITE", new SpellDef("FLAME_SPRITE", 5, true, 0, false, 25, true,
                java.util.List.of("ELEMENTAL", "ANIMAL", "VOID")));
        SPELLS.put("AIR_SPRITE", new SpellDef("AIR_SPRITE", 5, true, 0, false, 25, true,
                java.util.List.of("ELEMENTAL", "ANIMAL", "CELESTIAL")));
        SPELLS.put("HOLY_COW", new SpellDef("HOLY_COW", 5, true, 0, false, 25, true,
                java.util.List.of("ANIMAL", "CELESTIAL", "VOID")));
        SPELLS.put("SUMMON_GOLEM", new SpellDef("SUMMON_GOLEM", 5, true, 0, false, 15, true,
                java.util.List.of("MECHANICAL", "HUMAN", "ANIMAL")));
        SPELLS.put("SPAWN_FIENDS", new SpellDef("SPAWN_FIENDS", 5, true, 0, false, 25, true,
                java.util.List.of("ANIMAL", "VOID", "PHILOSOPHICAL")));
        SPELLS.put("TIME_COMPRESSION", new SpellDef("TIME_COMPRESSION", 40, true, 10, false, 25, true,
                java.util.List.of("HISTORICAL", "ANIMAL", "VOID")));
        SPELLS.put("TIME_DILATION", new SpellDef("TIME_DILATION", 40, true, 10, false, 25, true,
                java.util.List.of("HISTORICAL", "ANIMAL", "CELESTIAL")));
        SPELLS.put("KNOWLEDGE_SHARE", new SpellDef("KNOWLEDGE_SHARE", 360, true, 15, false, 10, true,
                java.util.List.of("HISTORICAL", "HUMAN", "CELESTIAL")));
        SPELLS.put("HARVEST_MOON", new SpellDef("HARVEST_MOON", 40, true, 5, true, 30, true,
                java.util.List.of("ELEMENTAL", "HUMAN", "ANIMAL")));
        SPELLS.put("BATTERING_RAM", new SpellDef("BATTERING_RAM", 5, true, 3, true, 25, true,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "ANIMAL")));
        SPELLS.put("PHANTOMS_FLIGHT", new SpellDef("PHANTOMS_FLIGHT", 5, true, 0, false, 30, true,
                java.util.List.of("HUMAN", "ANIMAL", "PHILOSOPHICAL")));
        SPELLS.put("RAVAGE", new SpellDef("RAVAGE", 5, true, 0, false, 25, true,
                java.util.List.of("MECHANICAL", "ALCHEMICAL", "ANIMAL")));
        SPELLS.put("REMNANT_OF_WAR", new SpellDef("REMNANT_OF_WAR", 5, true, 0, false, 25, true,
                java.util.List.of("HISTORICAL", "HUMAN", "VOID")));
        SPELLS.put("ABSTRACT_VOID", new SpellDef("ABSTRACT_VOID", 25, false, 7, true, 10, true,
                java.util.List.of("MECHANICAL", "VOID", "PHILOSOPHICAL")));
        SPELLS.put("PRISM", new SpellDef("PRISM", 25, true, 0, false, 75, true,
                java.util.List.of("ALCHEMICAL", "HISTORICAL", "HUMAN")));
        SPELLS.put("LAVA_LAKE", new SpellDef("LAVA_LAKE", 60, true, 4, true, 25, true,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "HISTORICAL")));
        SPELLS.put("TUNNEL_BORE", new SpellDef("TUNNEL_BORE", 50, true, 1, true, 30, true,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "ANIMAL")));
        SPELLS.put("EASTER_EGG", new SpellDef("EASTER_EGG", 600, false, 5, false, 1, true,
                java.util.List.of("ANIMAL", "CELESTIAL", "PHILOSOPHICAL")));
        SPELLS.put("TRACER", new SpellDef("TRACER", 10, false, 40, true, 10, true,
                java.util.List.of("MECHANICAL", "HISTORICAL", "ANIMAL")));
        SPELLS.put("CURIFICATION_RITUAL", new SpellDef("CURIFICATION_RITUAL", 60, false, 10, true, 25, true,
                java.util.List.of("HUMAN", "ANIMAL", "CELESTIAL")));
        SPELLS.put("DEITY", new SpellDef("DEITY", 600, true, 0, false, 500, true,
                java.util.List.of("ELEMENTAL", "ANIMAL", "PHILOSOPHICAL")));
        SPELLS.put("ANTI_PRISM", new SpellDef("ANTI_PRISM", 10, true, 0, false, 50, true,
                java.util.List.of("ALCHEMICAL", "HISTORICAL", "ANIMAL")));
        SPELLS.put("LEECH_BOMB", new SpellDef("LEECH_BOMB", 5, true, 0, false, 25, true,
                java.util.List.of("HISTORICAL", "ANIMAL", "PHILOSOPHICAL")));
        SPELLS.put("ANIMANIACS", new SpellDef("ANIMANIACS", 60, true, 0, false, 10, false,
                java.util.List.of("ALCHEMICAL", "ANIMAL", "PHILOSOPHICAL")));
        SPELLS.put("BOBULATE", new SpellDef("BOBULATE", 60, true, 0, false, 10, false,
                java.util.List.of("MECHANICAL", "ALCHEMICAL", "PHILOSOPHICAL")));
        SPELLS.put("CASCADA", new SpellDef("CASCADA", 60, true, 0, false, 30, false,
                java.util.List.of("MECHANICAL", "HISTORICAL", "PHILOSOPHICAL")));
        SPELLS.put("CHAOS", new SpellDef("CHAOS", 10, true, 6, false, 40, true,
                java.util.List.of("MECHANICAL", "HISTORICAL", "VOID")));
        SPELLS.put("HELLSCAPE", new SpellDef("HELLSCAPE", 20, true, 10, false, 10, false,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "PHILOSOPHICAL")));
        SPELLS.put("IMBUE_VOID", new SpellDef("IMBUE_VOID", 240, false, 3, false, 30, true,
                java.util.List.of("HUMAN", "VOID", "PHILOSOPHICAL")));
        SPELLS.put("PLUTOS_DECENT", new SpellDef("PLUTOS_DECENT", 25, false, 60, false, 75, true,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "HUMAN")));
        SPELLS.put("QUAKE", new SpellDef("QUAKE", 100, true, 30, false, 20, true,
                java.util.List.of("HISTORICAL", "HUMAN", "PHILOSOPHICAL")));
        SPELLS.put("RAIN_OF_FIRE", new SpellDef("RAIN_OF_FIRE", 100, true, 20, false, 20, true,
                java.util.List.of("ELEMENTAL", "HUMAN", "VOID")));
        SPELLS.put("STARFALL", new SpellDef("STARFALL", 100, true, 7, true, 20, true,
                java.util.List.of("ALCHEMICAL", "CELESTIAL", "PHILOSOPHICAL")));
        SPELLS.put("STRIP_MINE", new SpellDef("STRIP_MINE", 5, true, 10, true, 10, true,
                java.util.List.of("MECHANICAL", "ALCHEMICAL", "HISTORICAL")));
        SPELLS.put("PROTECTORATE", new SpellDef("PROTECTORATE", 40, true, 7, false, 25, true,
                java.util.List.of("MECHANICAL", "HISTORICAL", "CELESTIAL")));
        SPELLS.put("HARMONYS_SONATA", new SpellDef("HARMONYS_SONATA", 60, true, 10, true, 10, true,
                java.util.List.of("ELEMENTAL", "ALCHEMICAL", "CELESTIAL")));
    }

    /** Ticking-spell parameters from upstream makeTickingSpell: spell id ->
     *  {numberOfTicks, tickIntervalTicks, ticksMultiplied, intervalMultiplied}.
     *  Multiplied values scale with stave tier (xN for counts, /N for intervals
     *  per upstream SpellCore#getNumberOfTicks/getTickInterval). */
    private static final java.util.Map<String, int[]> TICKING = new java.util.HashMap<>(java.util.Map.of(
            "PUSH", new int[]{5, 20, 0, 0},
            "VACUUM", new int[]{5, 20, 0, 0},
            "GRAVITY", new int[]{1, 20, 0, 0},
            "ETHEREAL_FLOW", new int[]{30, 1, 1, 0},
            "GYROSCOPIC", new int[]{20, 5, 1, 0}));
        static {
            // upstream Compass: makeTickingSpell(handler, 10 ticks multiplied, 20 interval fixed)
            TICKING.put("COMPASS", new int[]{10, 20, 1, 0});
            TICKING.put("KNOWLEDGE_SHARE", new int[]{5, 2, 0, 0});
            TICKING.put("TRACER", new int[]{10, 20, 1, 0});
            TICKING.put("HELLSCAPE", new int[]{10, 5, 1, 0});
            TICKING.put("IMBUE_VOID", new int[]{10, 5, 1, 0});
            TICKING.put("QUAKE", new int[]{10, 20, 1, 0});
            TICKING.put("STRIP_MINE", new int[]{10, 5, 1, 0});
            TICKING.put("PROTECTORATE", new int[]{10, 20, 1, 0});
        }

    /** Knockback per push/pull tick: upstream makeDamagingSpell(0,false,0.2,true). */
    private static double knockback(int tier) {
        return 0.2 * tier;
    }

    /** Active ticking spells: one entry per running cast. */
    private static final java.util.List<Ticker> TICKERS = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

    private static final class Ticker {
        final String spell;
        final java.util.UUID caster;
        final int tier;
        int ticksLeft;
        long nextTickMillis;
        final long intervalMillis;
        Ticker(String spell, java.util.UUID caster, int tier, int ticks, long intervalMillis) {
            this.spell = spell;
            this.caster = caster;
            this.tier = tier;
            this.ticksLeft = ticks;
            this.intervalMillis = intervalMillis;
            this.nextTickMillis = System.currentTimeMillis();
        }
    }

    /** Flight grants from GRAVITY: player uuid -> expiry millis. */
    private static final java.util.Map<java.util.UUID, Long> FLIGHT_EXPIRY = new java.util.concurrent.ConcurrentHashMap<>();

    private static void tickTickers(net.minecraft.server.MinecraftServer server) {
        long now = System.currentTimeMillis();
        java.util.List<Ticker> finished = new java.util.ArrayList<>();
        synchronized (TICKERS) {
            for (Ticker t : new java.util.ArrayList<>(TICKERS)) {
                if (now < t.nextTickMillis) continue;
                var player = server.getPlayerList().getPlayer(t.caster);
                if (player == null) {
                    finished.add(t);
                    continue;
                }
                tickEffect(t, player);
                t.ticksLeft--;
                t.nextTickMillis = now + t.intervalMillis;
                if (t.ticksLeft <= 0) {
                    finished.add(t);
                }
            }
            TICKERS.removeAll(finished);
        }
        for (Ticker t : finished) {
            var player = server.getPlayerList().getPlayer(t.caster);
            if (player != null) afterTicks(t, player);
        }
        // gravity flight expiry
        for (var en : FLIGHT_EXPIRY.entrySet()) {
            if (now > en.getValue()) {
                var player = server.getPlayerList().getPlayer(en.getKey());
                if (player != null && !player.isCreative() && !player.isSpectator()) {
                    player.getAbilities().mayfly = false;
                    player.getAbilities().flying = false;
                    player.onUpdateAbilities();
                }
                FLIGHT_EXPIRY.remove(en.getKey());
            }
        }
    }

    private static void tickEffect(Ticker t, net.minecraft.server.level.ServerPlayer sp) {
        switch (t.spell) {
            case "PUSH", "VACUUM" -> pushPull(sp, t.spell.equals("PUSH") ? 1 : -1, knockback(t.tier));
            case "GRAVITY" -> {
                var look = sp.getLookAngle();
                sp.setDeltaMovement(look.x, look.y + 5, look.z);
                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
            }
            case "ETHEREAL_FLOW" -> {
                // upstream: world time += 50*staveLevel every tick; 26.3 routes
                // time through the server clock manager
                var server = sp.level().getServer();
                var clock = server.registryAccess()
                        .lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                        .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD);
                server.overworld().clockManager().addTicks(clock, 50 * t.tier);
            }
            case "HELLSCAPE" -> {
                // upstream: fiery spiral — fireballs fired in rotating rings each tick wave
                double angle = (t.ticksLeft * 36) % 360 * Math.PI / 180;
                var fireball = new net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball(
                        net.minecraft.world.entity.EntityTypes.SMALL_FIREBALL, sp.level());
                fireball.setPos(sp.getX() + Math.cos(angle) * 2, sp.getY() + 1.5, sp.getZ() + Math.sin(angle) * 2);
                var dir = new net.minecraft.world.phys.Vec3(Math.cos(angle), -0.1, Math.sin(angle)).normalize();
                fireball.setDeltaMovement(dir.scale(1.2));
                sp.level().addFreshEntity(fireball);
                sp.level().sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                        sp.getX(), sp.getY() + 1, sp.getZ(), 1, 0.3, 0.3, 0.3, 0.0);
            }
            case "IMBUE_VOID" -> {
                // upstream: void aura — entities in 3*tier range get dragged toward the
                // caster and take void-flavored damage over the channel
                double range = 3.0 * t.tier;
                var area = sp.getBoundingBox().inflate(range);
                for (var target : sp.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e.isAlive() && e != sp)) {
                    var pull = sp.position().subtract(target.position()).normalize().scale(0.3);
                    target.setDeltaMovement(target.getDeltaMovement().add(pull));
                    target.hurtServer(sp.level(), sp.level().damageSources().magic(), 1.0F);
                }
                sp.level().sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,
                        sp.getX(), sp.getY() + 1, sp.getZ(), 10, 0.5, 1, 0.5, 0.0);
            }
            case "QUAKE" -> {
                // upstream: earthquake — entities within 30 blocks take damage and are
                // launched upward each wave while the spell channels
                double range = 30.0;
                var area = sp.getBoundingBox().inflate(range);
                for (var target : sp.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e.isAlive() && e != sp && e.onGround())) {
                    target.hurtServer(sp.level(), sp.level().damageSources().magic(), (float) t.tier);
                    target.setDeltaMovement(target.getDeltaMovement().add(0, 0.6, 0));
                }
                sp.level().sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                        sp.getX(), sp.getY() + 0.5, sp.getZ(), 30, range * 0.4, 0.5, range * 0.4, 0.0);
            }
            case "STRIP_MINE" -> {
                // upstream: mines a 3x3 tunnel forward in the caster's horizontal look
                // direction, one segment per wave
                var look = sp.getLookAngle();
                var horizontal = new net.minecraft.world.phys.Vec3(look.x, 0, look.z).normalize();
                int depth = (int) Math.ceil((10 - t.ticksLeft) / 5.0) + 1;
                var base = sp.blockPosition().offset(
                        (int) Math.round(horizontal.x) * depth, -1, (int) Math.round(horizontal.z) * depth);
                for (int dy = 0; dy < 3; dy++) {
                    for (int off = -1; off <= 1; off++) {
                        var dig = horizontal.x != 0
                                ? base.offset(0, dy + 1, off)
                                : base.offset(off, dy + 1, 0);
                        var state = sp.level().getBlockState(dig);
                        if (!state.isAir() && state.getDestroySpeed(sp.level(), dig) >= 0
                                && state.getDestroySpeed(sp.level(), dig) < 50) {
                            sp.level().destroyBlock(dig, true, sp);
                        }
                    }
                }
            }
            case "PROTECTORATE" -> {
                // upstream: entities in range are marked invulnerable for ~1s per wave
                // (deviation: resistance 255 approximates invulnerability — 26.3 has no
                // entity damage-cancel event without a new mixin)
                double range = 7.0 * 0.75 * t.tier;
                var area = sp.getBoundingBox().inflate(range);
                for (var target : sp.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e.isAlive())) {
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.RESISTANCE, 40, 254));
                    sp.level().sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                            target.getX(), target.getY() + 1, target.getZ(), 3, 0.3, 0.5, 0.3, 0.0);
                }
            }
            case "TRACER" -> {
                // upstream: color-coded dust particles on every living entity in 40*tier range —
                // players white-ish, bosses pink, monsters red, water blue, animals green
                double range = 40.0 * t.tier;
                var area = sp.getBoundingBox().inflate(range);
                for (var entity : sp.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e.isAlive() && e != sp)) {
                    int color;
                    if (entity instanceof net.minecraft.world.entity.player.Player) {
                        color = 0xFFFFFF;
                    } else if (entity instanceof net.minecraft.world.entity.boss.wither.WitherBoss
                            || entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) {
                        color = 0xFF69B4;
                    } else if (entity instanceof net.minecraft.world.entity.monster.Monster) {
                        color = 0xFF0000;
                    } else if (entity instanceof net.minecraft.world.entity.animal.axolotl.Axolotl
                            || entity instanceof net.minecraft.world.entity.animal.fish.AbstractFish) {
                        color = 0x0000FF;
                    } else {
                        color = 0x00FF00;
                    }
                    sp.level().sendParticles(new net.minecraft.core.particles.DustParticleOptions(color, 1.0F),
                            entity.getX(), entity.getY() + entity.getBbHeight() / 2, entity.getZ(),
                            3, 0.2, 0.4, 0.2, 0.0);
                }
            }
            case "KNOWLEDGE_SHARE" -> {
                // upstream: drains up to 50*tier of the caster's xp per tick wave,
                // scattering 5-xp orbs 20 blocks above random points in range
                int exp = Math.min(sp.totalExperience, 50 * t.tier);
                int waves = exp / 5;
                for (int i = 0; i < waves; i++) {
                    double xo = java.util.concurrent.ThreadLocalRandom.current().nextDouble(-15, 15);
                    double zo = java.util.concurrent.ThreadLocalRandom.current().nextDouble(-15, 15);
                    var orb = new net.minecraft.world.entity.ExperienceOrb(sp.level(), sp.getX() + xo, sp.getY() + 20, sp.getZ() + zo, 5);
                    sp.level().addFreshEntity(orb);
                    sp.giveExperiencePoints(-5);
                }
            }
            case "COMPASS" -> {
                // upstream: scans a cube of range around the caster for the block type
                // in the offhand; draws a dust line to the first match, angry particles if none
                var offhand = sp.getOffhandItem();
                if (!offhand.isEmpty() && offhand.getItem() instanceof net.minecraft.world.item.BlockItem bi) {
                    int range = (int) (20 * t.tier);
                    var origin = net.minecraft.core.BlockPos.containing(sp.position());
                    net.minecraft.core.BlockPos found = null;
                    outer:
                    for (int dx = -range; dx < range; dx++) {
                        for (int dy = -range; dy < range; dy++) {
                            for (int dz = -range; dz < range; dz++) {
                                var pos = origin.offset(dx, dy, dz);
                                if (sp.level().getBlockState(pos).is(bi.getBlock())) {
                                    found = pos;
                                    break outer;
                                }
                            }
                        }
                    }
                    var from = sp.position().add(0, 1.5, 0).add(sp.getLookAngle());
                    if (found == null) {
                        sp.level().sendParticles(net.minecraft.core.particles.ParticleTypes.ANGRY_VILLAGER,
                                from.x, from.y, from.z, 10, 0.1, 0.1, 0.1, 0.0);
                    } else {
                        // dust line to the block (0.2 spacing upstream)
                        var to = net.minecraft.world.phys.Vec3.atCenterOf(found);
                        double dist = from.distanceTo(to);
                        for (double d = 0; d < dist; d += 0.2) {
                            var point = from.add(to.subtract(from).normalize().scale(d));
                            sp.level().sendParticles(new net.minecraft.core.particles.DustParticleOptions(0xFFAA00, 1.0F),
                                    point.x, point.y, point.z, 1, 0, 0, 0, 0);
                        }
                    }
                }
            }
            case "GYROSCOPIC" -> {
                // upstream: entities within range*0.75 are rotated 10 degrees per tick
                double range = 15.0;
                var area = sp.getBoundingBox().inflate(range * 0.75);
                for (var entity : sp.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e != sp && e.isAlive())) {
                    entity.setYRot(entity.getYRot() + 10F);
                    entity.setYHeadRot(entity.getYHeadRot() + 10F);
                }
            }
            default -> { }
        }
    }

    private static void afterTicks(Ticker t, net.minecraft.server.level.ServerPlayer sp) {
        switch (t.spell) {
            case "PUSH", "VACUUM" -> pushPull(sp, t.spell.equals("PUSH") ? 1 : -1, knockback(t.tier) * 3);
            case "GRAVITY" -> {
                // upstream: grants survival flight for 30s x stave tier
                sp.getAbilities().mayfly = true;
                sp.getAbilities().flying = true;
                sp.onUpdateAbilities();
                FLIGHT_EXPIRY.put(sp.getUUID(), System.currentTimeMillis() + t.tier * 30_000L);
            }
            default -> { }
        }
    }

    /** upstream GeneralUtils.pushEntity/pullEntity: velocity along (entity - source) or its inverse. */
    private static void pushPull(net.minecraft.server.level.ServerPlayer sp, int direction, double amount) {
        double range = 30;
        var level = sp.level();
        var box = new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(range, 2, range);
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box)) {
            if (entity.getUUID().equals(sp.getUUID())) continue;
            var vec = entity.position().subtract(sp.position());
            double len = Math.max(0.1, Math.sqrt(vec.x * vec.x + vec.z * vec.z));
            double scale = amount * direction / len;
            entity.push(vec.x * scale, 0.2 * direction * Math.abs(amount), vec.z * scale);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT, entity.getX(), entity.getY() + 1, entity.getZ(), 10, .3, .3, .3, 0);
        }
    }

    /** Slot line format: "<slot label> / <SPELL> / Crysta: <n>" — one visible lore line
     *  per stave slot. Upstream spreads this over three hidden-PDC-backed lines; visible
     *  lore is used instead per the vanilla-client rule. */
    static final String SLOT_PREFIX = "Right Click / ";
    static final java.util.List<String> SLOT_LABELS = java.util.List.of(
            "Right Click", "Shift Right Click", "Left Click", "Shift Left Click");
    @Override public void onInitialize() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(CrystamaeHistoriaMagic::tickTickers);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND || !Addons.isEnabled("crystamaehistoria")) return InteractionResult.PASS;
            return useMachine(sp, hit.getBlockPos());
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND
                    || !Addons.isEnabled("crystamaehistoria")) return InteractionResult.PASS;
            return tryCastSlot(sp, player.isShiftKeyDown() ? "Shift Right Click" : "Right Click",
                    player.isShiftKeyDown() ? "cry_sright_ready" : "cry_right_ready");
        });
        // Left-click slots fire on entity attacks (upstream also supports air-clicks via
        // the client swing packet — not detectable server-side, documented deviation).
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND
                    || !Addons.isEnabled("crystamaehistoria")) return InteractionResult.PASS;
            tryCastSlot(sp, player.isShiftKeyDown() ? "Shift Left Click" : "Left Click",
                    player.isShiftKeyDown() ? "cry_sleft_ready" : "cry_left_ready");
            return InteractionResult.PASS; // never consume the attack itself
        });
    }

    /** Upstream InstancePlate.tryCastSpell: crysta check, then cooldown check, then cast.
     *  Reads the visible lore line for the given slot label. */
    private static InteractionResult tryCastSlot(ServerPlayer sp, String slotLabel, String cooldownKey) {
        ItemStack stave = sp.getMainHandItem();
        String id = SlimefunItems.idOf(stave);
        int tier = switch (id == null ? "" : id) {
            case "CRY_STAVE_1" -> 1; case "CRY_STAVE_2" -> 2; case "CRY_STAVE_3" -> 3; default -> 0;
        };
        if (tier == 0 || stave.getCount() != 1) return InteractionResult.PASS;
        String prefix = slotLabel + " / ";
        var lines = new ArrayList<>(stave.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).getString();
            if (!line.startsWith(prefix)) continue;
            String rest = line.substring(prefix.length());
            int sep = rest.indexOf(" / Crysta: ");
            if (sep < 0) continue;
            SpellDef spell = SPELLS.get(rest.substring(0, sep).toUpperCase(java.util.Locale.ROOT).replace(" ", "_"));
            if (spell == null) continue;
            int charge;
            try { charge = Integer.parseInt(rest.substring(sep + " / Crysta: ".length())); }
            catch (NumberFormatException ex) { return InteractionResult.FAIL; }
            long now = System.currentTimeMillis();
            var data = stave.get(DataComponents.CUSTOM_DATA);
            if (charge < spell.cost(tier) || data.copyTag().getLongOr(cooldownKey, 0L) > now) return InteractionResult.FAIL;
            castSpell(spell, sp, tier);
            lines.set(i, Component.literal(prefix + spell.id() + " / Crysta: " + (charge - (int) spell.cost(tier))));
            stave.set(DataComponents.LORE, new ItemLore(lines));
            stave.set(DataComponents.CUSTOM_DATA, data.update(tag -> tag.putLong(cooldownKey, now + spell.cooldownMillis(tier))));
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static final String PLATE_PREFIX = "Spell: ";
    private static final java.util.Map<String,Integer> VALUES = java.util.Map.of(
            "COMMON",1,"UNCOMMON",3,"RARE",10,"EPIC",25,"MYTHICAL",50,"UNIQUE",2);
    private static final java.util.List<String> ELEMENTS = java.util.List.of("ELEMENTAL","MECHANICAL","ALCHEMICAL","HISTORICAL","HUMAN","ANIMAL","CELESTIAL","VOID","PHILOSOPHICAL");

    /** Upstream-faithful instant spell effects (tier1). Ticking/projectile spells are
     *  simplified to their instant core effect — deviations documented in the pack. */
    static void castSpell(SpellDef spell, ServerPlayer sp, int tier) {
        var level = sp.level();
        switch (spell.id()) {
            case "HEAL" -> {
                sp.heal((float) (2 * tier));
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, sp.getX(), sp.getY() + 1, sp.getZ(), 10, .4, .4, .4, 0);
            }
            case "FAN_OF_ARROWS" -> {
                // upstream: ring of arrows at radius 3 fired outward to radius=range,
                // 1 damage per stave tier on entity hit
                double sizeEnd = spell.range(tier);
                var middle = sp.position().add(0, 1, 0);
                for (double i = 0; i < 360; i += 5) {
                    double angle = i * Math.PI / 180;
                    double sx = 3 * Math.cos(angle);
                    double sz = 3 * Math.sin(angle);
                    double dx = sizeEnd * Math.cos(angle);
                    double dz = sizeEnd * Math.sin(angle);
                    var spawn = middle.add(sx, 0, sz);
                    var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(
                            level, sp, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW), null);
                    arrow.setPos(spawn.x, spawn.y, spawn.z);
                    var dest = middle.add(dx, 5, dz);
                    var vel = dest.subtract(spawn).normalize();
                    arrow.setDeltaMovement(vel);
                    level.addFreshEntity(arrow);
                    CrystaSpellObjects.onProjectileHit(arrow, sp.getUUID(), (lvl, hit, pos) -> {
                        if (hit != null) {
                            hit.hurtServer(lvl, lvl.damageSources().magic(), (float) (1 * tier));
                        }
                    });
                }
            }
            case "EARTH_NOVA", "POISON_NOVA" -> {
                // upstream: ring of ender pearls at radius sizeCast fired outward;
                // earth: aoe magic damage 2*tier+1 + slowness; poison: poison or kill at 1hp
                boolean earth = spell.id().equals("EARTH_NOVA");
                double sizeEnd = spell.range(tier);
                int sizeCast = earth ? 3 : 2;
                int step = earth ? 5 : 3;
                var middle = sp.position().add(0, 1, 0);
                for (double i = 0; i < 360; i += step) {
                    double angle = i * Math.PI / 180;
                    double sx = sizeCast * Math.cos(angle);
                    double sz = sizeCast * Math.sin(angle);
                    double dx = sizeEnd * Math.cos(angle);
                    double dz = sizeEnd * Math.sin(angle);
                    var spawn = middle.add(sx, 0, sz);
                    var pearl = new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl(
                            net.minecraft.world.entity.EntityTypes.ENDER_PEARL, level);
                    pearl.setPos(spawn.x, spawn.y, spawn.z);
                    var dest = middle.add(dx, earth ? 0 : 1, dz);
                    pearl.setDeltaMovement(dest.subtract(spawn).normalize());
                    level.addFreshEntity(pearl);
                    CrystaSpellObjects.onProjectileHit(pearl, sp.getUUID(), (lvl, hit, pos) -> {
                        if (hit == null) {
                            return;
                        }
                        if (earth) {
                            // upstream: damage targets within projectile aoe + apply slowness
                            var area = hit.getBoundingBox().inflate(2.0);
                            for (var target : lvl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                                    area, e -> e.isAlive() && !e.getUUID().equals(sp.getUUID()))) {
                                target.hurtServer(lvl, lvl.damageSources().magic(), (float) (2 * tier + 1));
                                target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                        net.minecraft.world.effect.MobEffects.SLOWNESS, 20 * 20, 1));
                                lvl.sendParticles(net.minecraft.core.particles.ParticleTypes.SPORE_BLOSSOM_AIR,
                                        target.getX(), target.getY() + 1, target.getZ(), 2, 0.3, 0.3, 0.3, 0.0);
                            }
                        } else {
                            // upstream poison nova: kill at exactly 1hp, otherwise heavy poison
                            if (hit.getHealth() <= 1.0F) {
                                hit.hurtServer(lvl, lvl.damageSources().magic(), (float) tier);
                            } else {
                                hit.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                        net.minecraft.world.effect.MobEffects.POISON, tier * 100, tier - 1));
                            }
                            lvl.sendParticles(net.minecraft.core.particles.ParticleTypes.CRIMSON_SPORE,
                                    hit.getX(), hit.getY() + 1, hit.getZ(), 10, 0.3, 0.3, 0.3, 0.0);
                        }
                    });
                }
            }
            case "ANCIENT_DEFENCE" -> {
                // upstream: hollow sphere shell of red stained glass at radius=range,
                // air-only replacement, removed after 5 seconds
                double range = spell.range(tier);
                int density = 50;
                var center = sp.position();
                var removed = new java.util.ArrayList<net.minecraft.core.BlockPos>();
                for (double height = 0; height <= Math.PI; height += Math.PI / density) {
                    double r = range * Math.sin(height);
                    double y = range * Math.cos(height);
                    for (double a = 0; a < Math.PI * 2; a += Math.PI / density) {
                        double x = Math.cos(a) * r;
                        double z = Math.sin(a) * r;
                        var pos = net.minecraft.core.BlockPos.containing(center.add(x, y, z));
                        if (level.getBlockState(pos).isAir()) {
                            level.setBlock(pos, net.minecraft.world.level.block.Blocks.STAINED_GLASS.red().defaultBlockState(), 3);
                            removed.add(pos.immutable());
                        }
                    }
                }
                scheduleBlockRemoval(level, removed, 100);
            }
            case "FLAME_SPRITE", "AIR_SPRITE", "HOLY_COW", "SPAWN_FIENDS" -> {
                // upstream: stave-level temporary hostile/passive mobs, 30s default
                // (fiends 180s), BoringGoal/FiendGoal combat vs owner's target
                net.minecraft.world.entity.EntityType<?> type = switch (spell.id()) {
                    case "FLAME_SPRITE" -> net.minecraft.world.entity.EntityTypes.BLAZE;
                    case "AIR_SPRITE" -> net.minecraft.world.entity.EntityTypes.VEX;
                    case "SPAWN_FIENDS" -> net.minecraft.world.entity.EntityTypes.PHANTOM;
                    default -> net.minecraft.world.entity.EntityTypes.COW;
                };
                int seconds = spell.id().equals("SPAWN_FIENDS") ? 180 : 30;
                for (int i = 0; i < tier; i++) {
                    double ox = (java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3));
                    double oz = (java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3));
                    var entity = type.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                    if (!(entity instanceof net.minecraft.world.entity.Mob mob)) {
                        continue;
                    }
                    mob.setPos(sp.getX() + ox, sp.getY(), sp.getZ() + oz);
                    if (mob instanceof net.minecraft.world.entity.monster.Phantom phantom) {
                        phantom.setPhantomSize(2);
                        // upstream: fiends do not burn in daylight
                        mob.setPersistenceRequired();
                    }
                    var particleType = switch (spell.id()) {
                        case "FLAME_SPRITE" -> net.minecraft.core.particles.ParticleTypes.FLAME;
                        case "AIR_SPRITE" -> net.minecraft.core.particles.ParticleTypes.CLOUD;
                        default -> net.minecraft.core.particles.ParticleTypes.HEART;
                    };
                    CrystaSpellObjects.summonTemporaryMob(mob, sp.getUUID(), level, seconds, view -> {
                        if (view.mob() != null) {
                            level.sendParticles(particleType, view.mob().getX(), view.mob().getY() + 0.5,
                                    view.mob().getZ(), 2, 0.2, 0.2, 0.2, 0.0);
                            // deviation: upstream uses custom goals; we retarget the mob
                            // at the caster's last attack target each tick
                            var attacker = sp.getLastHurtMob();
                            if (attacker != null && attacker.isAlive() && view.mob() != attacker) {
                                view.mob().setTarget(attacker);
                            }
                        }
                    });
                }
            }
            case "ANIMANIACS" -> {
                // upstream: no-gravity snowball; hit converts animals within 7 blocks into
                // random other farm-animal types, keeping custom names
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir.scale(2));
                var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                        net.minecraft.world.entity.EntityTypes.SNOWBALL, level);
                snowball.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                snowball.setDeltaMovement(dir.scale(1.5));
                snowball.setNoGravity(true);
                level.addFreshEntity(snowball);
                CrystaSpellObjects.onProjectileHit(snowball, sp.getUUID(), (lvl, hit, pos) -> {
                    net.minecraft.world.entity.EntityType<?>[] convertible = {
                            net.minecraft.world.entity.EntityTypes.COW, net.minecraft.world.entity.EntityTypes.PIG,
                            net.minecraft.world.entity.EntityTypes.SHEEP, net.minecraft.world.entity.EntityTypes.CHICKEN,
                            net.minecraft.world.entity.EntityTypes.RABBIT, net.minecraft.world.entity.EntityTypes.HORSE};
                    var area = net.minecraft.world.phys.AABB.ofSize(pos, 14, 14, 14);
                    for (var target : lvl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                            area, e -> e.isAlive() && e instanceof net.minecraft.world.entity.animal.Animal)) {
                        var type = convertible[java.util.concurrent.ThreadLocalRandom.current().nextInt(convertible.length)];
                        var replacement = type.create(lvl, net.minecraft.world.entity.EntitySpawnReason.CONVERSION);
                        if (replacement != null) {
                            replacement.setPos(target.getX(), target.getY(), target.getZ());
                            if (target.hasCustomName()) {
                                replacement.setCustomName(target.getCustomName());
                            }
                            target.discard();
                            lvl.addFreshEntity(replacement);
                        }
                    }
                });
            }
            case "CASCADA" -> {
                // upstream: no-gravity snowball; hit turns the blocks in a sphere of
                // radius aoe+tier into water
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir.scale(2));
                var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                        net.minecraft.world.entity.EntityTypes.SNOWBALL, level);
                snowball.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                snowball.setDeltaMovement(dir.scale(1.5));
                snowball.setNoGravity(true);
                level.addFreshEntity(snowball);
                CrystaSpellObjects.onProjectileHit(snowball, sp.getUUID(), (lvl, hit, pos) -> {
                    int range = 2 + tier;
                    var center = net.minecraft.core.BlockPos.containing(pos);
                    for (int y = -range; y < range; y++) {
                        for (int x = -range; x < range; x++) {
                            for (int z = -range; z < range; z++) {
                                if (x * x + y * y + z * z <= range * range) {
                                    var bp = center.offset(x, y, z);
                                    if (!lvl.getBlockState(bp).isAir()
                                            && lvl.getBlockState(bp).getDestroySpeed(lvl, bp) >= 0
                                            && lvl.getBlockState(bp).getDestroySpeed(lvl, bp) < 50) {
                                        lvl.setBlock(bp, net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 3);
                                    }
                                }
                            }
                        }
                    }
                });
            }
            case "BOBULATE" -> {
                // upstream: no-gravity splash potion; hit scrambles the blocks inside the
                // aoe sphere, swapping each with another random block from the sphere
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir.scale(2));
                var potion = new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion(
                        net.minecraft.world.entity.EntityTypes.SPLASH_POTION, level);
                potion.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                potion.setDeltaMovement(dir.scale(1.5));
                potion.setNoGravity(true);
                level.addFreshEntity(potion);
                CrystaSpellObjects.onProjectileHit(potion, sp.getUUID(), (lvl, hit, pos) -> {
                    int range = 3 + tier;
                    var center = net.minecraft.core.BlockPos.containing(pos);
                    java.util.List<net.minecraft.core.BlockPos> sphere = new java.util.ArrayList<>();
                    java.util.List<net.minecraft.world.level.block.state.BlockState> states = new java.util.ArrayList<>();
                    for (int y = -range; y <= range; y++) {
                        for (int x = -range; x <= range; x++) {
                            for (int z = -range; z <= range; z++) {
                                if (x * x + y * y + z * z <= range * range) {
                                    var bp = center.offset(x, y, z).immutable();
                                    var state = lvl.getBlockState(bp);
                                    if (!state.isAir() && state.getDestroySpeed(lvl, bp) >= 0
                                            && state.getDestroySpeed(lvl, bp) < 50) {
                                        sphere.add(bp);
                                        states.add(state);
                                    }
                                }
                            }
                        }
                    }
                    java.util.Collections.shuffle(states);
                    for (int i = 0; i < sphere.size(); i++) {
                        lvl.setBlock(sphere.get(i), states.get(i), 3);
                    }
                });
            }
            case "CHAOS" -> {
                // upstream: 10 arrows fired in an expanding spiral around the caster,
                // each dealing magic damage on hit
                var middle = sp.position().add(0, 1.5, 0);
                for (int shot = 0; shot < 10; shot++) {
                    double angle = shot * Math.PI / 5;
                    double radius = 1 + spell.range(tier) * shot / 10.0;
                    var spawn = middle.add(Math.cos(angle) * 1, 0, Math.sin(angle) * 1);
                    var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(
                            net.minecraft.world.entity.EntityTypes.ARROW, level);
                    arrow.setPos(spawn.x, spawn.y, spawn.z);
                    var vel = new net.minecraft.world.phys.Vec3(Math.cos(angle), 0.2, Math.sin(angle)).normalize();
                    arrow.setDeltaMovement(vel.scale(1.5));
                    level.addFreshEntity(arrow);
                    CrystaSpellObjects.onProjectileHit(arrow, sp.getUUID(), (lvl, hit, pos) -> {
                        if (hit != null) {
                            hit.hurtServer(lvl, lvl.damageSources().magic(), (float) (2 * tier));
                        }
                    });
                }
            }
            case "STARFALL" -> {
                // upstream: projectile; on hit fireballs rain down in the aoe
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir.scale(2));
                var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                        net.minecraft.world.entity.EntityTypes.SNOWBALL, level);
                snowball.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                snowball.setDeltaMovement(dir.scale(1.5));
                snowball.setNoGravity(true);
                level.addFreshEntity(snowball);
                CrystaSpellObjects.onProjectileHit(snowball, sp.getUUID(), (lvl, hit, pos) -> {
                    double aoe = spell.range(tier);
                    for (int i = 0; i < tier * 4; i++) {
                        double fx = pos.x + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-aoe, aoe);
                        double fz = pos.z + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-aoe, aoe);
                        var fireball = new net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball(
                                net.minecraft.world.entity.EntityTypes.SMALL_FIREBALL, lvl);
                        fireball.setPos(fx, pos.y + 15, fz);
                        fireball.setDeltaMovement(0, -1.5, 0);
                        lvl.addFreshEntity(fireball);
                    }
                });
            }
            case "RAIN_OF_FIRE" -> {
                // upstream: projectile; hit ignites and damages entities in the aoe
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir.scale(2));
                var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                        net.minecraft.world.entity.EntityTypes.SNOWBALL, level);
                snowball.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                snowball.setDeltaMovement(dir.scale(1.5));
                snowball.setNoGravity(true);
                level.addFreshEntity(snowball);
                CrystaSpellObjects.onProjectileHit(snowball, sp.getUUID(), (lvl, hit, pos) -> {
                    double aoe = spell.range(tier) * 0.5;
                    var area = net.minecraft.world.phys.AABB.ofSize(pos, aoe * 2, aoe * 2, aoe * 2);
                    for (var target : lvl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                            area, e -> e.isAlive() && e != sp)) {
                        target.igniteForSeconds(5 * tier);
                        target.hurtServer(lvl, lvl.damageSources().onFire(), (float) (2 * tier));
                    }
                    lvl.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,
                            pos.x, pos.y + 1, pos.z, 60, aoe * 0.5, 1, aoe * 0.5, 0.0);
                });
            }
            case "PLUTOS_DECENT" -> {
                // upstream: projectile; on hit a huge devastation — high magic damage plus
                // heavy knockup in a wide aoe (75 crysta cost, range-scaled 60)
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir.scale(2));
                var snowball = new net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball(
                        net.minecraft.world.entity.EntityTypes.SNOWBALL, level);
                snowball.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                snowball.setDeltaMovement(dir.scale(1.0));
                snowball.setNoGravity(true);
                level.addFreshEntity(snowball);
                CrystaSpellObjects.onProjectileHit(snowball, sp.getUUID(), (lvl, hit, pos) -> {
                    double aoe = 5 + 3 * tier;
                    var area = net.minecraft.world.phys.AABB.ofSize(pos, aoe * 2, aoe * 2, aoe * 2);
                    for (var target : lvl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                            area, e -> e.isAlive() && e != sp)) {
                        target.hurtServer(lvl, lvl.damageSources().magic(), (float) (6 * tier));
                        target.setDeltaMovement(target.getDeltaMovement().add(0, 1.5, 0));
                    }
                    lvl.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION_EMITTER,
                            pos.x, pos.y + 1, pos.z, 3, 1, 1, 1, 0.0);
                });
            }
            case "HARMONYS_SONATA" -> {
                // upstream (HarmonysSonata): pacifies hostiles in range — clears their
                // attack targets and grants brief regeneration (deviation: no custom AI lock)
                double range = spell.range(tier);
                var area = sp.getBoundingBox().inflate(range);
                for (var target : level.getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class,
                        area, e -> e.isAlive())) {
                    target.setTarget(null);
                    target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.REGENERATION, 10 * 20, 0));
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.NOTE,
                            target.getX(), target.getY() + 1.5, target.getZ(), 4, 0.4, 0.4, 0.4, 0.0);
                }
            }
            case "ANTI_PRISM" -> {
                // upstream: splash-potion projectile; on hit, entities in the aoe get the
                // full negative-effect cascade (bad-omen/blindness/nausea/harm/hunger/poison/
                // slowness/mining-fatigue/unluck/weakness/wither)
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir.scale(2));
                var potion = new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion(
                        net.minecraft.world.entity.EntityTypes.SPLASH_POTION, level);
                potion.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                potion.setDeltaMovement(dir.scale(0.5));
                level.addFreshEntity(potion);
                CrystaSpellObjects.onProjectileHit(potion, sp.getUUID(), (lvl, hit, pos) -> {
                    double aoe = 3.0 * tier;
                    var area = net.minecraft.world.phys.AABB.ofSize(pos, aoe * 2, aoe * 2, aoe * 2);
                    net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>[] negatives = new net.minecraft.core.Holder[]{
                            net.minecraft.world.effect.MobEffects.BAD_OMEN,
                            net.minecraft.world.effect.MobEffects.BLINDNESS,
                            net.minecraft.world.effect.MobEffects.NAUSEA,
                            net.minecraft.world.effect.MobEffects.INSTANT_DAMAGE,
                            net.minecraft.world.effect.MobEffects.HUNGER,
                            net.minecraft.world.effect.MobEffects.POISON,
                            net.minecraft.world.effect.MobEffects.SLOWNESS,
                            net.minecraft.world.effect.MobEffects.MINING_FATIGUE,
                            net.minecraft.world.effect.MobEffects.UNLUCK,
                            net.minecraft.world.effect.MobEffects.WEAKNESS,
                            net.minecraft.world.effect.MobEffects.WITHER};
                    for (var target : lvl.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                            area, e -> e.isAlive() && e != sp)) {
                        for (var effect : negatives) {
                            target.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, 30 * 20, 0));
                        }
                        lvl.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                                target.getX(), target.getY() + 1, target.getZ(), 8, 0.4, 0.6, 0.4, 0.0);
                    }
                });
            }
            case "LEECH_BOMB" -> {
                // upstream: egg projectile; on hit spawns staveLevel*2 silverfish leeches
                // living 60s*tier, retargeted at the caster's victim each tick
                var dir = sp.getLookAngle();
                var spawnPos = sp.position().add(0, 1.5, 0).add(dir);
                var egg = new net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg(
                        net.minecraft.world.entity.EntityTypes.EGG, level);
                egg.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
                egg.setDeltaMovement(dir.scale(1.5));
                level.addFreshEntity(egg);
                CrystaSpellObjects.onProjectileHit(egg, sp.getUUID(), (lvl, hit, pos) -> {
                    for (int i = 0; i < tier * 2; i++) {
                        double lx = pos.x + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-1, 1);
                        double lz = pos.z + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-1, 1);
                        var leech = net.minecraft.world.entity.EntityTypes.SILVERFISH.create(lvl, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                        if (leech != null) {
                            leech.setPos(lx, pos.y, lz);
                            CrystaSpellObjects.summonTemporaryMob(leech, sp.getUUID(), lvl, 60 * tier,
                                    view -> {
                                        if (view.mob() != null) {
                                            var attacker = sp.getLastHurtMob();
                                            if (attacker != null && attacker.isAlive() && view.mob() != attacker) {
                                                view.mob().setTarget(attacker);
                                            }
                                        }
                                    });
                        }
                    }
                });
            }
            case "CURIFICATION_RITUAL" -> {
                // upstream: zombie villagers in range begin conversion (100 ticks, credited
                // to the caster); plain zombies take spell damage instead
                double range = spell.range(tier);
                var area = sp.getBoundingBox().inflate(range);
                for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class,
                        area, e -> e.isAlive())) {
                    if (entity instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv) {
                        zv.setVillagerConversionTime(100);
                        level.sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_OFF,
                                zv.getX(), zv.getY() + 1, zv.getZ(), 10, 0.5, 1, 0.5, 0.0);
                    } else {
                        entity.hurt(level.damageSources().magic(), (float) (4 * tier));
                    }
                }
            }
            case "DEITY" -> {
                // upstream: giant summon for 120s with positive effects
                double gx = sp.getX() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                double gz = sp.getZ() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                var giant = net.minecraft.world.entity.EntityTypes.GIANT.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                if (giant != null) {
                    giant.setPos(gx, sp.getY(), gz);
                    giant.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.STRENGTH, 120 * 20, 1));
                    giant.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.RESISTANCE, 120 * 20, 1));
                    CrystaSpellObjects.summonTemporaryMob(giant, sp.getUUID(), level, 120,
                            view -> {
                                if (view.mob() != null) {
                                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                                            view.mob().getX(), view.mob().getY() + 2, view.mob().getZ(), 2, 0.5, 1, 0.5, 0.0);
                                    var attacker = sp.getLastHurtMob();
                                    if (attacker != null && attacker.isAlive() && view.mob() != attacker) {
                                        view.mob().setTarget(attacker);
                                    }
                                }
                            });
                }
            }
            case "ABSTRACT_VOID" -> {
                // upstream: every living entity in range swaps position with another
                // random victim's location
                double range = spell.range(tier);
                var area = sp.getBoundingBox().inflate(range);
                java.util.List<net.minecraft.world.entity.LivingEntity> victims = level.getEntitiesOfClass(
                        net.minecraft.world.entity.LivingEntity.class, area,
                        e -> e.isAlive() && !(e instanceof net.minecraft.world.entity.decoration.ArmorStand));
                java.util.List<net.minecraft.world.phys.Vec3> spots = new java.util.ArrayList<>();
                for (var v : victims) {
                    spots.add(v.position());
                }
                for (var v : victims) {
                    if (!spots.isEmpty()) {
                        var spot = spots.remove(java.util.concurrent.ThreadLocalRandom.current().nextInt(spots.size()));
                        v.teleportTo(spot.x, spot.y, spot.z);
                    }
                }
            }
            case "PRISM" -> {
                // upstream: myriad positive effects amp-scaled for 30s*tier-equivalent
                // (absorption/conduit/resistance/dolphins-grace/haste/health-boost/hero/strength)
                int dur = 30 * 20 * tier;
                net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>[] effects = new net.minecraft.core.Holder[]{
                        net.minecraft.world.effect.MobEffects.ABSORPTION,
                        net.minecraft.world.effect.MobEffects.CONDUIT_POWER,
                        net.minecraft.world.effect.MobEffects.RESISTANCE,
                        net.minecraft.world.effect.MobEffects.DOLPHINS_GRACE,
                        net.minecraft.world.effect.MobEffects.HASTE,
                        net.minecraft.world.effect.MobEffects.HEALTH_BOOST,
                        net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE,
                        net.minecraft.world.effect.MobEffects.STRENGTH};
                for (var effect : effects) {
                    sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, dur, 0));
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH,
                        sp.getX(), sp.getY() + 1, sp.getZ(), 40, 0.5, 1, 0.5, 0.0);
            }
            case "LAVA_LAKE" -> {
                // upstream: replaces air with lava in a size*size square around the cast point,
                // nether brick platform under the caster, both removed after 5-6 minutes
                double size = spell.range(tier);
                var basePos = sp.blockPosition();
                java.util.List<net.minecraft.core.BlockPos> removals = new java.util.ArrayList<>();
                var standing = basePos;
                if (level.getBlockState(standing).isAir()) {
                    level.setBlock(standing, net.minecraft.world.level.block.Blocks.NETHER_BRICKS.defaultBlockState(), 3);
                    removals.add(standing.immutable());
                    sp.teleportTo(sp.getX(), sp.getY() + 1, sp.getZ());
                }
                for (double x = -size; x < size; x++) {
                    for (double z = -size; z < size; z++) {
                        var pos = basePos.offset((int) x, 0, (int) z);
                        if (level.getBlockState(pos).isAir()) {
                            level.setBlock(pos, net.minecraft.world.level.block.Blocks.LAVA.defaultBlockState(), 3);
                            removals.add(pos.immutable());
                        }
                    }
                }
                scheduleBlockRemoval(level, removals, 5 * 60 * 20);
            }
            case "TUNNEL_BORE" -> {
                // upstream: invisible no-gravity endermite flying forward at 2x speed, digging a
                // tunnel along its path for range*20 ticks (deviation: resistance for invulnerable)
                var dir = sp.getLookAngle();
                var bore = net.minecraft.world.entity.EntityTypes.ENDERMITE.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                if (bore != null) {
                    bore.setPos(sp.getX(), sp.getY() + spell.range(tier), sp.getZ());
                    bore.setNoGravity(true);
                    bore.setInvisible(true);
                    bore.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.RESISTANCE, 20 * 60 * 20, 254));
                    bore.setDeltaMovement(dir.scale(0.5));
                    var horizontal = new net.minecraft.world.phys.Vec3(dir.x, 0, dir.z).normalize();
                    CrystaSpellObjects.summonTemporaryMob(bore, sp.getUUID(), level, (int) spell.range(tier),
                            view -> {
                                if (view.mob() == null) {
                                    return;
                                }
                                view.mob().setDeltaMovement(horizontal.scale(0.5));
                                var ahead = view.mob().blockPosition().offset(
                                        (int) Math.round(horizontal.x), 0, (int) Math.round(horizontal.z));
                                for (int dy = 0; dy < 3; dy++) {
                                    var dig = ahead.above(dy);
                                    var state = level.getBlockState(dig);
                                    if (!state.isAir() && state.getDestroySpeed(level, dig) >= 0
                                            && state.getDestroySpeed(level, dig) < 50) {
                                        level.destroyBlock(dig, true, sp);
                                    }
                                }
                            });
                }
            }
            case "EASTER_EGG" -> {
                // upstream: flings random spawn-egg display items around the caster;
                // deviation: real dropped egg items instead of display entities
                net.minecraft.world.item.Item[] eggs = {
                        net.minecraft.world.item.Items.CHICKEN_SPAWN_EGG, net.minecraft.world.item.Items.COW_SPAWN_EGG,
                        net.minecraft.world.item.Items.PIG_SPAWN_EGG, net.minecraft.world.item.Items.SHEEP_SPAWN_EGG,
                        net.minecraft.world.item.Items.ZOMBIE_SPAWN_EGG, net.minecraft.world.item.Items.CREEPER_SPAWN_EGG,
                        net.minecraft.world.item.Items.RABBIT_SPAWN_EGG, net.minecraft.world.item.Items.BEE_SPAWN_EGG};
                for (var egg : eggs) {
                    var drop = new net.minecraft.world.entity.item.ItemEntity(level,
                            sp.getX(), sp.getY() + 1, sp.getZ(), new net.minecraft.world.item.ItemStack(egg));
                    drop.setDeltaMovement(
                            java.util.concurrent.ThreadLocalRandom.current().nextDouble(-0.5, 0.6),
                            0.5,
                            java.util.concurrent.ThreadLocalRandom.current().nextDouble(-0.5, 0.6));
                    drop.setPickUpDelay(40);
                    level.addFreshEntity(drop);
                }
            }
            case "BATTERING_RAM" -> {
                // upstream: invulnerable no-gravity goat summon with forward velocity 2x look dir,
                // lifetime = range seconds, rams entities out of the way
                var pos = sp.position().add(sp.getLookAngle().add(0, 1, 0));
                var goat = net.minecraft.world.entity.EntityTypes.GOAT.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                if (goat != null) {
                    goat.setPos(pos.x, pos.y, pos.z);
                    goat.setNoGravity(true);
                    // deviation: 26.3 has no setInvulnerable — resistance 255 approximates it
                    goat.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.RESISTANCE, 20 * 60 * 20, 254));
                    goat.setDeltaMovement(sp.getLookAngle().scale(2));
                    CrystaSpellObjects.summonTemporaryMob(goat, sp.getUUID(), level, (int) spell.range(tier),
                            view -> {
                                if (view.mob() != null) {
                                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                                            view.mob().getX(), view.mob().getY() + 0.5, view.mob().getZ(), 2, 0.3, 0.3, 0.3, 0.0);
                                }
                            });
                }
            }
            case "PHANTOMS_FLIGHT" -> {
                // upstream: invisible invulnerable bat carrying the caster, tier*300 seconds,
                // spore-blossom particles per tick
                double bx = sp.getX() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                double bz = sp.getZ() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                var bat = net.minecraft.world.entity.EntityTypes.BAT.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                if (bat != null) {
                    bat.setPos(bx, sp.getY(), bz);
                    bat.setInvisible(true);
                    bat.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.RESISTANCE, 20 * 60 * 20, 254));
                    CrystaSpellObjects.summonTemporaryMob(bat, sp.getUUID(), level, tier * 300,
                            view -> {
                                if (view.mob() != null) {
                                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPORE_BLOSSOM_AIR,
                                            view.mob().getX(), view.mob().getY(), view.mob().getZ(), 2, 0.5, 0.5, 0.5, 0.0);
                                }
                            });
                    sp.startRiding(bat);
                }
            }
            case "RAVAGE" -> {
                // upstream: ravager summon 300s with positive effects, angry-villager tick particles
                double rx = sp.getX() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                double rz = sp.getZ() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                var ravager = net.minecraft.world.entity.EntityTypes.RAVAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                if (ravager != null) {
                    ravager.setPos(rx, sp.getY(), rz);
                    ravager.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.SPEED, 300 * 20, 1));
                    ravager.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.STRENGTH, 300 * 20, 1));
                    CrystaSpellObjects.summonTemporaryMob(ravager, sp.getUUID(), level, 300,
                            view -> {
                                if (view.mob() != null) {
                                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.ANGRY_VILLAGER,
                                            view.mob().getX(), view.mob().getY() + 1, view.mob().getZ(), 2, 0.5, 0.5, 0.5, 0.0);
                                }
                            });
                }
            }
            case "REMNANT_OF_WAR" -> {
                // upstream: geared zombie summon 180s, gear tier scales with stave level,
                // soul particles per tick
                double zx = sp.getX() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                double zz = sp.getZ() + java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3);
                var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
                if (zombie != null) {
                    zombie.setPos(zx, sp.getY(), zz);
                    zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD,
                            new net.minecraft.world.item.ItemStack(tier >= 3 ? net.minecraft.world.item.Items.DIAMOND_HELMET : tier == 2 ? net.minecraft.world.item.Items.IRON_HELMET : net.minecraft.world.item.Items.LEATHER_HELMET));
                    zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                            new net.minecraft.world.item.ItemStack(tier >= 3 ? net.minecraft.world.item.Items.DIAMOND_SWORD : tier == 2 ? net.minecraft.world.item.Items.IRON_SWORD : net.minecraft.world.item.Items.STONE_SWORD));
                    CrystaSpellObjects.summonTemporaryMob(zombie, sp.getUUID(), level, 180,
                            view -> {
                                if (view.mob() != null) {
                                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL,
                                            view.mob().getX(), view.mob().getY() + 1, view.mob().getZ(), 1, 0.3, 0.5, 0.3, 0.0);
                                }
                            });
                }
            }
            case "TIME_COMPRESSION", "TIME_DILATION" -> {
                // upstream: sphere shell dust particles at radius=range, then effects on
                // entities within range*0.75 — compression: positive speed-family buffs
                // on ALL living incl. caster; dilation: negative slow-family on others
                boolean compress = spell.id().equals("TIME_COMPRESSION");
                double range = spell.range(tier);
                double effectRange = range * 0.75;
                var center = sp.position().add(0, 1, 0);
                int color = compress ? 0x14C878 : 0x7814C8;
                int density = 30;
                for (double height = 0; height <= Math.PI; height += Math.PI / density) {
                    double r = range * Math.sin(height);
                    double y = range * Math.cos(height);
                    for (double a = 0; a < Math.PI * 2; a += Math.PI / density) {
                        var point = center.add(Math.cos(a) * r, y, Math.sin(a) * r);
                        level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(color, 1.0F),
                                point.x, point.y, point.z, 1, 0.1, 0.1, 0.1, 0.0);
                    }
                }
                var area = sp.getBoundingBox().inflate(effectRange);
                for (var target : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e.isAlive())) {
                    if (compress) {
                        // upstream positive effects: jump/speed/haste/dolphins-grace amp 2 (1s base scaled)
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.JUMP_BOOST, 60 * 20, 1));
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.SPEED, 60 * 20, 1));
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.HASTE, 60 * 20, 1));
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.DOLPHINS_GRACE, 60 * 20, 1));
                    } else if (target != sp) {
                        // upstream negative effects: slow/slow-digging amp 2, slow-falling, negative jump
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.SLOWNESS, 60 * 20, 1));
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.MINING_FATIGUE, 60 * 20, 1));
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.SLOW_FALLING, 60 * 20, 1));
                        target.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.JUMP_BOOST, 60 * 20, -3));
                    }
                }
            }
            case "HARVEST_MOON" -> {
                // upstream: wax-off particle shell + bonemeal staveLevel*3 random crops in range
                double range = spell.range(tier);
                int waves = tier * 3;
                for (int i = 0; i < waves; i++) {
                    int x = java.util.concurrent.ThreadLocalRandom.current().nextInt((int) -range, (int) range);
                    int z = java.util.concurrent.ThreadLocalRandom.current().nextInt((int) -range, (int) range);
                    var pos = net.minecraft.core.BlockPos.containing(sp.position().add(x, 0, z));
                    var state = level.getBlockState(pos);
                    if (state.is(net.minecraft.tags.BlockTags.CROPS) && state.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop) {
                        if (crop.isValidBonemealTarget(level, pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION)) {
                            crop.performBonemeal((net.minecraft.server.level.ServerLevel) level, level.getRandom(), pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
                        }
                    }
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_OFF,
                        sp.getX(), sp.getY() + 1, sp.getZ(), 40, range * 0.6, 1, range * 0.6, 0.0);
            }
            case "SUMMON_GOLEM" -> {
                // upstream: one iron golem, 200+100*tier seconds, teleports to owner beyond 50 blocks
                double ox = (java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3));
                double oz = (java.util.concurrent.ThreadLocalRandom.current().nextDouble(-3, 3));
                var golem = new net.minecraft.world.entity.animal.golem.IronGolem(
                        net.minecraft.world.entity.EntityTypes.IRON_GOLEM, level);
                golem.setPos(sp.getX() + ox, sp.getY(), sp.getZ() + oz);
                CrystaSpellObjects.summonTemporaryMob(golem, sp.getUUID(), level, 200 + 100 * tier, view -> {
                    if (view.mob() == null) {
                        return;
                    }
                    if (view.mob().distanceTo(sp) > 50) {
                        view.mob().teleportTo(sp.getX(), sp.getY(), sp.getZ());
                    }
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.ITEM_SLIME,
                            view.mob().getX(), view.mob().getY() + 1, view.mob().getZ(), 3, 0.3, 0.3, 0.3, 0.0);
                    var attacker = sp.getLastHurtMob();
                    if (attacker != null && attacker.isAlive() && view.mob() != attacker) {
                        view.mob().setTarget(attacker);
                    }
                });
            }
            case "FIREBALL" -> {
                // upstream: blaze fireball launched along the caster's eye line
                var look = sp.getLookAngle().normalize();
                var spawn = sp.getEyePosition().add(look.scale(1.0));
                var fireball = new net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball(
                        level, sp, look.scale(1.5));
                fireball.setPos(spawn.x, spawn.y, spawn.z);
                level.addFreshEntity(fireball);
            }
            case "FIRE_NOVA" -> {
                // upstream: magic damage + ignite in radius, flame nova particles
                var area = sp.getBoundingBox().inflate(spell.range(tier));
                for (var target : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e != sp && e.isAlive())) {
                    target.hurtServer(level, level.damageSources().magic(), 3.0F * tier);
                    target.igniteForTicks(80);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,
                            target.getX(), target.getY() + 1, target.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.FLAME,
                        sp.getX(), sp.getY() + 1, sp.getZ(), 24, 2.0, 0.4, 2.0, 0.05);
            }
            case "FROST_NOVA" -> {
                // upstream: magic damage + freezing in radius, snowflake nova particles
                var area = sp.getBoundingBox().inflate(spell.range(tier));
                for (var target : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e != sp && e.isAlive())) {
                    target.hurtServer(level, level.damageSources().magic(), 2.0F * tier);
                    target.setTicksFrozen(target.getTicksFrozen() + 60);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.SNOWFLAKE,
                            target.getX(), target.getY() + 1, target.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.SNOWFLAKE,
                        sp.getX(), sp.getY() + 1, sp.getZ(), 24, 2.0, 0.4, 2.0, 0.05);
            }
            case "AIR_NOVA" -> {
                // upstream: light magic damage + knockback away from the caster in radius
                var area = sp.getBoundingBox().inflate(spell.range(tier));
                for (var target : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        area, e -> e != sp && e.isAlive())) {
                    target.hurtServer(level, level.damageSources().magic(), 1.0F * tier);
                    var push = target.position().subtract(sp.position()).normalize().scale(1.2);
                    target.setDeltaMovement(target.getDeltaMovement().add(push.x, 0.4, push.z));
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK,
                            target.getX(), target.getY() + 1, target.getZ(), 3, 0.2, 0.2, 0.2, 0);
                }
            }
            case "LAUNCH" -> {
                // upstream: player velocity = eye direction * range (no protection)
                var dir = sp.getLookAngle().scale(spell.range(tier));
                sp.setDeltaMovement(dir);
                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(sp));
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, sp.getX(), sp.getY(), sp.getZ(), 10, .3, .3, .3, 0);
            }
            case "TELEPORT" -> {
                // upstream: horizontal direction * range, then scan upwards up to 10 for air
                var look = sp.getLookAngle();
                var flat = new net.minecraft.world.phys.Vec3(look.x, 0, look.z).normalize().scale(spell.range(tier));
                var target = sp.position().add(flat);
                net.minecraft.core.BlockPos tp = net.minecraft.core.BlockPos.containing(target);
                boolean found = false;
                for (int attempt = 0; attempt < 10; attempt++) {
                    if (level.getBlockState(tp).isAir() && level.getBlockState(tp.above()).isAir()) { found = true; break; }
                    tp = tp.above();
                }
                if (found) {
                    sp.teleportTo(tp.getX() + 0.5, tp.getY(), tp.getZ() + 0.5);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1, sp.getZ(), 10, .3, .3, .3, 0);
                } else {
                    sp.sendSystemMessage(Component.literal("No suitable location to teleport to."));
                }
            }
            case "SQUALL" -> {
                // upstream: world thundering + storm
                if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                    var weather = sl.getWeatherData();
                    weather.setClearWeatherTime(0);
                    weather.setRaining(true);
                    weather.setThundering(true);
                    weather.setRainTime(6000);
                    weather.setThunderTime(6000);
                    weather.setDirty();
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, sp.getX(), sp.getY() + 1, sp.getZ(), 30, .5, .5, .5, 0);
            }
            case "HEALING_MIST" -> {
                // upstream: players in range get REGENERATION (amplifier scales with tier) 10s
                double range = spell.range(tier);
                var box = new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(range);
                for (var player : level.getEntitiesOfClass(ServerPlayer.class, box)) {
                    var effect = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse("minecraft:regeneration"));
                    effect.ifPresent(holder -> player.addEffect(new net.minecraft.world.effect.MobEffectInstance(holder, 200, tier)));
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, player.getX(), player.getY() + 1, player.getZ(), 5, .4, .4, .4, 0);
                }
            }
            case "CHILL_WIND" -> {
                // upstream ticking spell simplified to its instant core: entities in
                // effectRange=range*0.75 freeze; fully frozen entities get slowness+mining fatigue
                double range = spell.range(tier);
                double effectRange = range * 0.75;
                var box = new net.minecraft.world.phys.AABB(sp.blockPosition().above()).inflate(effectRange);
                for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box)) {
                    if (entity.getUUID().equals(sp.getUUID())) continue;
                    entity.setTicksFrozen(Math.min(entity.getTicksRequiredToFreeze(), entity.getTicksFrozen() + 20));
                    if (entity.getTicksFrozen() >= entity.getTicksRequiredToFreeze()) {
                        var slow = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse("minecraft:slowness"));
                        var fatigue = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse("minecraft:mining_fatigue"));
                        slow.ifPresent(h -> entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(h, 20, 3)));
                        fatigue.ifPresent(h -> entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(h, 20, 3)));
                    }
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1, sp.getZ(), 20, effectRange / 2, effectRange / 2, effectRange / 2, 0);
            }
            case "ESCAPE_ROPE" -> {
                // upstream: teleport to the highest block at the caster's x/z + 2
                net.minecraft.core.BlockPos top = level.getHeightmapPos(
                        net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, sp.blockPosition());
                sp.teleportTo(top.getX() + 0.5, top.getY() + 2, top.getZ() + 0.5);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.NOTE, sp.getX(), sp.getY() + 1, sp.getZ(), 5, .4, .4, .4, 0);
            }
            case "BRIGHT" -> {
                // upstream: clears thunder and storm
                if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                    var weather = sl.getWeatherData();
                    weather.setRaining(false);
                    weather.setThundering(false);
                    weather.setRainTime(0);
                    weather.setThunderTime(0);
                    weather.setClearWeatherTime(6000);
                    weather.setDirty();
                }
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.FALLING_NECTAR, sp.getX(), sp.getY() + 1, sp.getZ(), 30, .5, .5, .5, 0);
            }
            case "GROW_UP" -> {
                // upstream: babies become adults; slimes and phantoms grow one size
                double range = spell.range(tier);
                var box = new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(range);
                for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box)) {
                    if (entity instanceof net.minecraft.world.entity.AgeableMob ageable && ageable.isBaby()) {
                        ageable.setAge(0);
                        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, entity.getX(), entity.getY() + 1, entity.getZ(), 3, .3, .3, .3, 0);
                    } else if (entity instanceof net.minecraft.world.entity.monster.cubemob.Slime slime) {
                        slime.setSize(slime.getSize() + 1, true);
                    } else if (entity instanceof net.minecraft.world.entity.monster.Phantom phantom) {
                        phantom.setPhantomSize(phantom.getPhantomSize() + 1);
                    }
                }
            }
            case "HEARTHSTONE" -> {
                // upstream: ticking 10s cast then teleport to bed spawn — port casts
                // instantly (deviation documented in pack description)
                var respawnConfig = sp.getRespawnConfig();
                net.minecraft.core.BlockPos bed = respawnConfig != null ? respawnConfig.respawnData().pos() : null;
                if (bed != null && respawnConfig.respawnData().dimension().equals(level.dimension())) {
                    sp.teleportTo(bed.getX() + 0.5, bed.getY() + 1, bed.getZ() + 0.5);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.DRIPPING_HONEY, sp.getX(), sp.getY() + 1, sp.getZ(), 10, .4, .4, .4, 0);
                } else {
                    sp.sendSystemMessage(Component.literal("You have no bed to return to."));
                }
            }
            case "BLOOD_MAGICS" -> {
                // upstream: damages all living entities in range for 2x tier, bypassing armor
                double range = spell.range(tier);
                var box = new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(range);
                for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box)) {
                    if (entity.getUUID().equals(sp.getUUID())) continue;
                    entity.hurtServer((net.minecraft.server.level.ServerLevel) level,
                            sp.damageSources().magic(), (float) (2 * tier));
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.DAMAGE_INDICATOR, entity.getX(), entity.getY() + 1, entity.getZ(), 5, .3, .3, .3, 0);
                }
            }
            case "BREAK" -> {
                // upstream: breaks the exact block the caster targets within range
                var hit = sp.pick(spell.range(tier), 0, false);
                if (hit instanceof net.minecraft.world.phys.BlockHitResult blockHit) {
                    var pos = blockHit.getBlockPos();
                    if (!level.getBlockState(pos).isAir() && level.getBlockState(pos).getDestroySpeed(level, pos) >= 0) {
                        level.destroyBlock(pos, true, sp);
                    }
                }
            }
            case "ENDERMANS_VEIL" -> {
                // upstream: random teleport within +/- range horizontally (enderman-style)
                double range = spell.range(tier);
                var random = level.getRandom();
                for (int attempt = 0; attempt < 10; attempt++) {
                    double dx = (random.nextDouble() * 2 - 1) * range;
                    double dz = (random.nextDouble() * 2 - 1) * range;
                    var target = net.minecraft.core.BlockPos.containing(sp.getX() + dx, sp.getY(), sp.getZ() + dz);
                    // scan upward for air like upstream tryIncreaseY
                    for (int up = 0; up < 10 && !level.getBlockState(target).isAir(); up++) {
                        target = target.above();
                    }
                    if (level.getBlockState(target).isAir() && level.getBlockState(target.above()).isAir()) {
                        sp.teleportTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
                        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1, sp.getZ(), 10, .3, .3, .3, 0);
                        break;
                    }
                }
            }
            case "SHROUD" -> {
                // upstream: blindness 20s + wither 10s on all living entities in range
                double range = spell.range(tier);
                var box = new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(range);
                for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, box)) {
                    if (entity.getUUID().equals(sp.getUUID())) continue;
                    var blindness = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse("minecraft:blindness"));
                    var wither = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(net.minecraft.resources.Identifier.parse("minecraft:wither"));
                    blindness.ifPresent(h -> entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(h, 400, 0)));
                    wither.ifPresent(h -> entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(h, 200, 0)));
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.ITEM_SLIME, entity.getX(), entity.getY() + 1, entity.getZ(), 2, .3, .3, .3, 0);
                }
            }
            case "PHILOSOPHERS_STONE" -> {
                // upstream: transmutes the targeted block into a random material —
                // 5% rare metal blocks, 35% ores, 60% common stone-type materials
                var hit = sp.pick(spell.range(tier), 0, false);
                if (hit instanceof net.minecraft.world.phys.BlockHitResult blockHit) {
                    var pos = blockHit.getBlockPos();
                    var state = level.getBlockState(pos);
                    if (!state.isAir() && state.getDestroySpeed(level, pos) >= 0) {
                        var random = level.getRandom();
                        int roll = random.nextInt(100);
                        net.minecraft.world.level.block.Block result;
                        if (roll > 95) {
                            var rare = new net.minecraft.world.level.block.Block[] {
                                net.minecraft.world.level.block.Blocks.RAW_COPPER_BLOCK, net.minecraft.world.level.block.Blocks.IRON_BLOCK,
                                net.minecraft.world.level.block.Blocks.EMERALD_BLOCK, net.minecraft.world.level.block.Blocks.DIAMOND_BLOCK,
                                net.minecraft.world.level.block.Blocks.GOLD_BLOCK};
                            result = rare[random.nextInt(rare.length)];
                        } else if (roll > 60) {
                            var uncommon = new net.minecraft.world.level.block.Block[] {
                                net.minecraft.world.level.block.Blocks.COAL_ORE, net.minecraft.world.level.block.Blocks.IRON_ORE,
                                net.minecraft.world.level.block.Blocks.COPPER_ORE, net.minecraft.world.level.block.Blocks.GOLD_ORE,
                                net.minecraft.world.level.block.Blocks.REDSTONE_ORE, net.minecraft.world.level.block.Blocks.LAPIS_ORE,
                                net.minecraft.world.level.block.Blocks.DIAMOND_ORE, net.minecraft.world.level.block.Blocks.EMERALD_ORE};
                            result = uncommon[random.nextInt(uncommon.length)];
                        } else {
                            var common = new net.minecraft.world.level.block.Block[] {
                                net.minecraft.world.level.block.Blocks.STONE, net.minecraft.world.level.block.Blocks.COBBLESTONE,
                                net.minecraft.world.level.block.Blocks.DIRT, net.minecraft.world.level.block.Blocks.GRAVEL,
                                net.minecraft.world.level.block.Blocks.SAND, net.minecraft.world.level.block.Blocks.ANDESITE,
                                net.minecraft.world.level.block.Blocks.DIORITE, net.minecraft.world.level.block.Blocks.GRANITE};
                            result = common[random.nextInt(common.length)];
                        }
                        level.setBlockAndUpdate(pos, result.defaultBlockState());
                    }
                }
            }
            case "LOVE_POTION" -> {
                // upstream: breedable adults in range enter love mode for 120 ticks
                double range = spell.range(tier);
                var box = new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(range);
                for (var animal : level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box)) {
                    if (!animal.isBaby() && animal.canFallInLove()) {
                        animal.setInLove(null);
                        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, animal.getX(), animal.getY() + 1, animal.getZ(), 5, .3, .3, .3, 0);
                    }
                }
            }
            case "WITHER_WEATHER" -> {
                // upstream: spawns one wither skeleton per stave tier near the caster,
                // each targeting the caster (a dangerous self-summon)
                for (int i = 0; i < tier; i++) {
                    var random = level.getRandom();
                    double x = sp.getX() + random.nextDouble() * 3;
                    double z = sp.getZ() + random.nextDouble() * 3;
                    net.minecraft.world.entity.monster.skeleton.WitherSkeleton skeleton = new net.minecraft.world.entity.monster.skeleton.WitherSkeleton(
                            net.minecraft.world.entity.EntityTypes.WITHER_SKELETON, level);
                    skeleton.setPos(x, sp.getY(), z);
                    level.addFreshEntity(skeleton);
                    if (skeleton instanceof net.minecraft.world.entity.monster.Monster monster) {
                        monster.setTarget(sp);
                    }
                }
            }
            case "OVIPAROUS" -> {
                // upstream: chickens in range drop eggs + hop; turtles lay eggs on sand
                double range = spell.range(tier);
                var box = new net.minecraft.world.phys.AABB(sp.blockPosition()).inflate(range);
                for (var chicken : level.getEntitiesOfClass(net.minecraft.world.entity.animal.chicken.Chicken.class, box)) {
                    var egg = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EGG);
                    var drop = new net.minecraft.world.entity.item.ItemEntity(level, chicken.getX(), chicken.getY(), chicken.getZ(), egg);
                    level.addFreshEntity(drop);
                    chicken.setDeltaMovement(0, 1, 0);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, chicken.getX(), chicken.getY() + 1, chicken.getZ(), 3, .3, .3, .3, 0);
                }
            }
            case "PUSH", "VACUUM", "GRAVITY", "ETHEREAL_FLOW", "GYROSCOPIC" -> {
                int[] tp = TICKING.get(spell.id());
                int ticks = tp[2] == 1 ? tp[0] * tier : tp[0];
                long interval = (long) ((tp[3] == 1 ? tp[1] / (double) tier : tp[1]) * 50L);
                TICKERS.add(new Ticker(spell.id(), sp.getUUID(), tier, ticks, interval));
            }
            case "TEMPEST" -> {
                // upstream: 5*staveLevel lightning strikes at random positions in range
                var random = level.getRandom();
                for (int i = 0; i < 5 * tier; i++) {
                    double range = spell.range(tier);
                    double x = sp.getX() + (random.nextDouble() * 2 - 1) * range;
                    double z = sp.getZ() + (random.nextDouble() * 2 - 1) * range;
                    int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                            (int) x, (int) z);
                    net.minecraft.world.entity.LightningBolt bolt = new net.minecraft.world.entity.LightningBolt(
                            net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, level);
                    bolt.setPos(x, y, z);
                    level.addFreshEntity(bolt);
                }
            }
            case "CALL_LIGHTNING" -> {
                // upstream: strikes lightning at the targeted block within range
                var hit = sp.pick(spell.range(tier), 0, false);
                var pos = net.minecraft.core.BlockPos.containing(hit.getLocation());
                net.minecraft.world.entity.LightningBolt lightning = new net.minecraft.world.entity.LightningBolt(
                        net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, level);
                lightning.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
                level.addFreshEntity(lightning);
            }
            default -> { }
        }
    }

    static InteractionResult useMachine(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        var level = player.level();
        String machine = SlimefunBlocks.idAt(level, pos);
        ItemStack held = player.getMainHandItem();
        String id = SlimefunItems.idOf(held);
        if ("CRY_STAVE_CONFIGURATOR".equals(machine)) {
            // upstream StaveConfigurator is a MenuBlock: clicking opens the 45-slot
            // chest menu (stave input, 4 plate slots, remove/save buttons). The menu
            // covers all interactions; the interact-driven fill/pop is retired.
            CrystamaeConfigurator.open(player, level, pos);
            return InteractionResult.SUCCESS;
        }
        if (machine == null || !machine.matches("CRY_LIQUEFACTION_BASIN_[1-5]")) return InteractionResult.PASS;
        var storage = SlimefunStorage.get(level.getServer());
        String key = basinKey(level, pos);
        var contents = storage.machineState(key);
        int total = ELEMENTS.stream().mapToInt(e -> contents.getIntOr(e,0)).sum();
        if (held.isEmpty()) {
            player.sendSystemMessage(Component.literal("Basin: " + total + " crysta. " + contents));
            return InteractionResult.SUCCESS;
        }
        if (id == null) return InteractionResult.PASS;
        String[] parts = id.split("_");
        if (parts.length == 4 && parts[0].equals("CRY") && parts[1].equals("CRYSTAL") && VALUES.containsKey(parts[2]) && ELEMENTS.contains(parts[3])) {
            int volume = VALUES.get(parts[2]) * held.getCount();
            int cap = new int[]{500,1250,2500,5000,10000}[machine.charAt(machine.length()-1)-'1'];
            if (total + volume > cap) return InteractionResult.FAIL;
            contents.putInt(parts[3], contents.getIntOr(parts[3],0) + volume);
            storage.touchMachines();
            held.shrink(held.getCount());
            return InteractionResult.SUCCESS;
        }
        // Item crafting (upstream LiquefactionBasinCache#processOtherItem): the held
        // item matches a LIQUEFACTION_CRAFTING input and the basin's dominant trio
        // covers the recipe liquid cost — consume 1, drop output, empty the basin.
        LiquefactionRecipe craft = matchLiquefaction(held, id, contents);
        if (craft != null) {
            ItemStack out = craft.output().copy();
            held.shrink(1);
            storage.clearMachineState(key);
            storage.touchMachines();
            var dropPos = net.minecraft.world.phys.Vec3.atCenterOf(pos);
            var drop = new net.minecraft.world.entity.item.ItemEntity(
                    level, dropPos.x, dropPos.y + 0.5, dropPos.z, out);
            level.addFreshEntity(drop);
            return InteractionResult.SUCCESS;
        }
        boolean recharge = id.equals("CRY_CHARGED_PLATE_1");
        if (!recharge && !id.equals("CRY_SPELL_PLATE_1")) return InteractionResult.PASS;
        var top = ELEMENTS.stream().filter(contents::contains).sorted(java.util.Comparator.comparingInt((String e) -> contents.getIntOr(e,0)).reversed()).limit(3).toList();
        if (top.size() < 3) return InteractionResult.FAIL;
        int previous = recharge ? plateCharge(held) : 0;
        // upstream RecipeSpell: the dominant element trio determines the spell imbued
        SpellDef matched = null;
        for (SpellDef def : SPELLS.values()) {
            if (top.containsAll(def.recipeElements()) && def.recipeElements().containsAll(top)) {
                matched = def;
                break;
            }
        }
        if (matched == null || previous < 0 || previous > Integer.MAX_VALUE - total) return InteractionResult.FAIL;
        storage.clearMachineState(key);
        storage.touchMachines();
        var output = SlimefunItems.stack("CRY_CHARGED_PLATE_1");
        var lore = new ArrayList<>(output.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.add(Component.literal(PLATE_PREFIX + matched.id() + " / Crysta: " + (previous + total)));
        output.set(DataComponents.LORE,new ItemLore(lore));
        held.shrink(1);
        if (held.isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND,output);
        else if (!player.getInventory().add(output)) player.drop(output,false,net.minecraft.util.Prediction.SERVER_ONLY);
        return InteractionResult.SUCCESS;
    }

    static String basinKey(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        return "cry_basin:" + level.dimension().identifier() + ";" + pos.asLong();
    }

    // ---------------- liquefaction item crafting ----------------

    record LiquefactionRecipe(String inputSf, String inputItem,
            java.util.Map<String, Integer> liquid, ItemStack output) { }

    private static volatile java.util.List<LiquefactionRecipe> liquefactionRecipes;

    private static java.util.List<LiquefactionRecipe> liquefactionRecipes() {
        var cached = liquefactionRecipes;
        if (cached != null) return cached;
        java.util.List<LiquefactionRecipe> list = new ArrayList<>();
        for (var el : com.slimefun.fabric.SlimefunData.recipes) {
            if (!el.isJsonObject()) continue;
            var obj = el.getAsJsonObject();
            if (!obj.has("type") || !"LIQUEFACTION_CRAFTING".equals(obj.get("type").getAsString())) continue;
            var liqObj = obj.has("liquefaction") && obj.get("liquefaction").isJsonObject()
                    ? obj.getAsJsonObject("liquefaction") : null;
            if (liqObj == null || !liqObj.has("liquid") || !liqObj.get("liquid").isJsonObject()) continue;
            java.util.Map<String, Integer> liquid = new java.util.HashMap<>();
            for (var e : liqObj.getAsJsonObject("liquid").entrySet()) {
                liquid.put(e.getKey(), e.getValue().getAsInt());
            }
            if (liquid.size() < 3) continue;
            String inputSf = null;
            String inputItem = null;
            if (obj.has("grid") && obj.get("grid").isJsonArray()) {
                for (var g : obj.getAsJsonArray("grid")) {
                    if (!g.isJsonObject()) continue;
                    var go = g.getAsJsonObject();
                    if (go.has("sf")) { inputSf = go.get("sf").getAsString(); break; }
                    if (go.has("item")) { inputItem = go.get("item").getAsString(); break; }
                }
            }
            if (inputSf == null && inputItem == null) continue;
            int outCount = obj.has("outCount") ? obj.get("outCount").getAsInt() : 1;
            String outId = obj.has("out") ? obj.get("out").getAsString() : null;
            if (outId == null) continue;
            ItemStack outStack = SlimefunItems.stack(outId);
            if (outStack.isEmpty()) continue;
            outStack = outStack.copy();
            outStack.setCount(outCount);
            list.add(new LiquefactionRecipe(inputSf, inputItem, liquid, outStack));
        }
        liquefactionRecipes = list;
        return list;
    }

    /** Upstream RecipeItem#recipeMatches: the basin's dominant trio must be exactly
     *  the recipe's liquid keys with basin amounts covering the recipe cost. */
    private static LiquefactionRecipe matchLiquefaction(ItemStack held, String heldSf,
            net.minecraft.nbt.CompoundTag contents) {
        var recipes = liquefactionRecipes();
        if (recipes.isEmpty() || held.isEmpty()) return null;
        String vanillaId = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(held.getItem()).toString();
        String vanillaPath = net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(held.getItem()).getPath();
        for (LiquefactionRecipe recipe : recipes) {
            boolean inputMatches = recipe.inputSf() != null
                    ? recipe.inputSf().equals(heldSf)
                    : recipe.inputItem().equalsIgnoreCase(vanillaPath)
                        || recipe.inputItem().equalsIgnoreCase(vanillaId);
            if (!inputMatches) continue;
            var top = ELEMENTS.stream().filter(contents::contains)
                    .sorted(java.util.Comparator.comparingInt(
                            (String e) -> contents.getIntOr(e, 0)).reversed())
                    .limit(3).toList();
            if (top.size() < 3) continue;
            boolean liquidOk = true;
            for (String type : top) {
                Integer need = recipe.liquid().get(type);
                if (need == null || need > contents.getIntOr(type, 0)) {
                    liquidOk = false;
                    break;
                }
            }
            if (liquidOk) return recipe;
        }
        return null;
    }

    /** Plate lore format: "Spell: <ID> / Crysta: <charge>". */
    private static int plateCharge(ItemStack plate) {
        for (var line : plate.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(PLATE_PREFIX)) {
                int sep = text.indexOf(" / Crysta: ");
                if (sep < 0) return -1;
                try { return Integer.parseInt(text.substring(sep + " / Crysta: ".length())); }
                catch (NumberFormatException ignored) { return -1; }
            }
        }
        return -1;
    }

    private static String plateSpell(ItemStack plate) {
        for (var line : plate.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(PLATE_PREFIX)) {
                int sep = text.indexOf(" / Crysta: ");
                if (sep < 0) return null;
                String id = text.substring(PLATE_PREFIX.length(), sep);
                return SPELLS.containsKey(id) ? id : null;
            }
        }
        return null;
    }

    // ---- spell block removal scheduler (upstream GeneralUtils.markBlockForRemoval) ----
    private record ScheduledRemoval(long dueTick, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim,
                                    java.util.List<net.minecraft.core.BlockPos> positions) {}
    private static final java.util.List<ScheduledRemoval> REMOVALS = new java.util.ArrayList<>();

    static void scheduleBlockRemoval(net.minecraft.world.level.Level level,
                                     java.util.List<net.minecraft.core.BlockPos> positions, int ticks) {
        var server = level.getServer();
        if (server == null) {
            return;
        }
        REMOVALS.add(new ScheduledRemoval(server.getTickCount() + ticks, level.dimension(), positions));
    }

    private static void tickRemovals(net.minecraft.server.MinecraftServer server) {
        if (REMOVALS.isEmpty()) {
            return;
        }
        long now = server.getTickCount();
        var it = REMOVALS.iterator();
        while (it.hasNext()) {
            var removal = it.next();
            if (now < removal.dueTick()) {
                continue;
            }
            var level = server.getLevel(removal.dim());
            if (level != null) {
                for (var pos : removal.positions()) {
                    if (level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.STAINED_GLASS.red())) {
                        level.removeBlock(pos, false);
                    }
                }
            }
            it.remove();
        }
    }

    static {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(CrystamaeHistoriaMagic::tickRemovals);
        CrystaSpellObjects.register();
    }
}

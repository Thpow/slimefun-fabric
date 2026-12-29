package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Rank passives (slices 1 + 4). Personal and bounded: no items, no energy, no
 * machine throughput.
 *
 * Rank 1: hunger drains 20% slower — implemented as a 20% refund chance per
 *   shank lost, so it never creates food, only slows the drain. Listen triggers
 *   after three consecutive still sneaking ticks and outlines nearby mobs only
 *   for the listener through per-player entity-metadata packets.
 * Rank 2: +50% sneaking speed while sneaking; farmland trample protection lives
 *   in {@code mixin/StillTrampleMixin} (integrator wiring).
 * Rank 3: bonemeal used by hand never spends itself on a failed roll for a
 *   tracked slimefun plant, hand harvests inside the keeper's own sanctuary
 *   yield one extra produce, and Tend — right-clicking a plant with an empty
 *   hand gives it one growth tick, at most 30 per server day; tending also
 *   feeds the {@code tendStreak} vow counter. Vanilla bonemealable plants get
 *   a real growth tick; ExoticGarden plants get their ripening timer advanced.
 *   The garden-lean flourish on a successful tend lives in {@link StillLean}.
 * Rank 4: hand-brewed tea buffs last 2x — applied where the ceremonial tea's
 *   effects are granted ({@link #teaDurationFactor}) — and Serve lets the
 *   keeper right-click another player with ceremonial tea to give them the tea.
 */
public final class StillSiddhi {

    private StillSiddhi() {}

    private static final Identifier SNEAK_MOD =
            Identifier.fromNamespaceAndPath("slimefun", "still_sneak_speed");
    private static final Map<UUID, Integer> lastFood = new HashMap<>();
    private static final Map<UUID, Long> lastSwing = new HashMap<>();
    private static final int GLOWING_FLAG_MASK = 0x40;
    private static final net.minecraft.network.syncher.EntityDataAccessor<Byte> SHARED_FLAGS =
            new net.minecraft.network.syncher.EntityDataAccessor<>(0,
                    net.minecraft.network.syncher.EntityDataSerializers.BYTE);
    private static final Map<UUID, ListenProgress> listenProgress = new HashMap<>();
    private static final Map<UUID, List<ListenGlow>> listenGlows = new HashMap<>();

    private static int tick = 0;

    private static boolean eventsRegistered = false;

    /** Interaction and death-event wiring, called once from StillPath.ensureInitialized. */
    public static synchronized void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        // Bonemeal has to be intercepted before the generic plant/harvest
        // handlers: those own the same click but must not swallow a rank-3
        // infallible growth use. This phase ordering is local to Still Path
        // wiring and does not touch shared startup files.
        var bonemealPhase = Identifier.fromNamespaceAndPath("slimefun", "still_bonemeal");
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.addPhaseOrdering(
                bonemealPhase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register(bonemealPhase,
                (player, level, hand, hit) -> {
                    if (!level.isClientSide() && player instanceof ServerPlayer sp
                            && level instanceof net.minecraft.server.level.ServerLevel sl
                            && tryInfallibleBonemeal(sp, sl, hit.getBlockPos(), hand)) {
                        return net.minecraft.world.InteractionResult.SUCCESS;
                    }
                    return net.minecraft.world.InteractionResult.PASS;
                });
        var servePhase = Identifier.fromNamespaceAndPath("slimefun", "still_serve_tea");
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.addPhaseOrdering(
                servePhase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register(servePhase,
                (player, level, hand, entity, hit) -> {
                    if (!level.isClientSide() && player instanceof ServerPlayer keeper
                            && entity instanceof ServerPlayer guest
                            && serveTea(keeper, guest, hand)) {
                        return net.minecraft.world.InteractionResult.SUCCESS;
                    }
                    return net.minecraft.world.InteractionResult.PASS;
                });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer sp)
                    || !(level instanceof net.minecraft.server.level.ServerLevel sl)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            var heldItem = player.getItemInHand(hand);
            if ("STILL_SHEARS".equals(com.slimefun.fabric.SlimefunItems.idOf(heldItem))
                    && StillBonsai.prune(sp, sl, hit.getBlockPos(), hand)) {
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            if (!heldItem.isEmpty() || com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return net.minecraft.world.InteractionResult.PASS;
            }
            if (tend(sp, sl, hit.getBlockPos())) {
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            if (sp.isShiftKeyDown() && tryGazeMark(sp, hit.getBlockPos())) {
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getEntity() instanceof ServerPlayer sp) {
                StillVows.onPlayerKill(sp);
                lastCombat.put(sp.getUUID(), System.currentTimeMillis());
                dropCalm(sp.getUUID(), 10);
            }
        });
        // rank 11: immune to void and suffocation damage
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register(
                (player, world, hand, pos, direction) -> {
                    if (player instanceof ServerPlayer sp) {
                        lastSwing.put(sp.getUUID(), System.currentTimeMillis());
                    }
                    return net.minecraft.world.InteractionResult.PASS;
                });
        net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.register(
                (player, world, hand, entity, hit) -> {
                    if (player instanceof ServerPlayer sp) {
                        lastSwing.put(sp.getUUID(), System.currentTimeMillis());
                    }
                    return net.minecraft.world.InteractionResult.PASS;
                });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register(
                (entity, source, amount) -> {
                    if (!(entity instanceof ServerPlayer sp)) {
                        return true;
                    }
                    // rank 8 Mirror: a calm keeper turns the first hostile
                    // projectile of every half minute back at its shooter
                    if (StillPresence.tryMirrorReflect(sp, source)) {
                        return false;
                    }
                    SlimefunStorage storage = SlimefunStorage.get(sp.level().getServer());
                    if (StillPath.rank(storage, sp.getUUID()) < 11) {
                        return true;
                    }
                    boolean voidHit = source.is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD);
                    if (!voidHit && !source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)
                            && !source.is(net.minecraft.world.damagesource.DamageTypes.CRAMMING)) {
                        return true;
                    }
                    if (voidHit) {
                        // immunity without a way back would trap the player falling
                        // forever — the void returns them to their consecrated seat
                        rescueFromVoid(sp, storage);
                    }
                    return false;
                });
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register(
                (entity, source, base, taken, blocked) -> {
                    if (entity instanceof ServerPlayer sp && taken > 0) {
                        lastCombat.put(sp.getUUID(), System.currentTimeMillis());
                        dropCalm(sp.getUUID(), 15);
                    }
                });
    }

    /** The rank-4 tea multiplier: 2x buff duration for a keeper of the tea. */
    public static int teaDurationFactor(net.minecraft.world.entity.LivingEntity entity, String sfId) {
        if (!"STILL_CEREMONIAL_TEA".equals(sfId) || !(entity instanceof ServerPlayer sp)) {
            return 1;
        }
        SlimefunStorage storage = SlimefunStorage.get(sp.level().getServer());
        return effectiveRank(sp, storage) >= 4 ? 2 : 1;
    }

    /** Rank-4 Serve: offer one ceremonial tea to another player by hand. The
     *  tea keeps its normal duration for the guest; the rank-4 long-tea passive
     *  belongs to drinking keepers. */
    public static boolean serveTea(ServerPlayer keeper, ServerPlayer guest,
            net.minecraft.world.InteractionHand hand) {
        if (keeper == guest || guest.isSpectator() || !guest.isAlive()) {
            return false;
        }
        var held = keeper.getItemInHand(hand);
        if (!"STILL_CEREMONIAL_TEA".equals(com.slimefun.fabric.SlimefunItems.idOf(held))) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(keeper.level().getServer());
        if (StillPath.rank(storage, keeper.getUUID()) < 4) {
            return false;
        }
        var def = com.slimefun.fabric.SlimefunItems.get("STILL_CEREMONIAL_TEA");
        if (def == null || def.effects().isEmpty()) {
            return false;
        }
        if (!keeper.getAbilities().instabuild) {
            held.shrink(1);
            var bottle = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE);
            if (!keeper.getInventory().add(bottle) && !bottle.isEmpty()) {
                keeper.drop(bottle, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
        com.slimefun.fabric.Consumables.applyItemEffects(def, guest, 1);
        guest.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "§6" + keeper.getGameProfile().name() + " serves you ceremonial tea."), true);
        keeper.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "§6You serve the tea to " + guest.getGameProfile().name() + "."), true);
        if (keeper.level() instanceof net.minecraft.server.level.ServerLevel level) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                    guest.getX(), guest.getY() + 1.0, guest.getZ(), 8, 0.35, 0.5, 0.35, 0.0);
            level.playSound(null, guest.blockPosition(), net.minecraft.sounds.SoundEvents.BELL_BLOCK,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.45f, 1.55f);
        }
        return true;
    }

    /** Extra hand-harvest produce granted at rank 3 inside the keeper's own
     *  consecrated sanctuary. This is the design's explicit garden passive,
     *  not machine/item generation. */
    public static int handHarvestBonus(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        if (!(player.level() instanceof net.minecraft.server.level.ServerLevel)) {
            return 0;
        }
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        return effectiveRank(player, storage) >= 3
                && StillSanctuary.insideOwnSanctuary(player, pos, storage) ? 1 : 0;
    }

    /** Rank-3 infallible hand bonemeal on a tracked slimefun plant. Vanilla
     *  still decides what one successful application means (usually a stage
     *  advance); this only removes the random no-op outcome and consumes the
     *  one use through the same survival rules. */
    public static boolean tryInfallibleBonemeal(ServerPlayer player,
            net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (!held.is(net.minecraft.world.item.Items.BONE_MEAL)) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        if (effectiveRank(player, storage) < 3) {
            return false;
        }
        String sfId = com.slimefun.fabric.SlimefunBlocks.idAt(level, pos);
        if (sfId == null) {
            return false;
        }
        var data = com.slimefun.fabric.SlimefunData.items.getAsJsonObject(sfId);
        if (data == null || !data.has("plant")) {
            return false;
        }
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bonemealable)
                || !bonemealable.isValidBonemealTarget(level, pos, state,
                        net.minecraft.world.level.block.BonemealSource.INTERACTION)) {
            return false;
        }
        bonemealable.performBonemeal(level, level.getRandom(), pos, state,
                net.minecraft.world.level.block.BonemealSource.INTERACTION);
        if (!player.getAbilities().instabuild) {
            held.shrink(1);
        }
        // vanilla bonemeal's client particles/sound event
        level.levelEvent(1505, pos, 0);
        return true;
    }

    /**
     * Tend: one growth tick by hand, at most 30 per server day. Returns true when
     * the click tended something.
     */
    public static boolean tend(ServerPlayer player, net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        if (StillPath.rank(storage, player.getUUID()) < 3) {
            return false;
        }
        var state = level.getBlockState(pos);
        String sfId = com.slimefun.fabric.SlimefunBlocks.idAt(level, pos);
        boolean exoticPlant = sfId != null && (sfId.endsWith("_BUSH") || sfId.endsWith("_PLANT"));
        boolean bonemealable = state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bn
                && bn.isValidBonemealTarget(level, pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
        if (!exoticPlant && !bonemealable) {
            return false;
        }
        // rank 9 Bloom: sneaking turns the tend click into a bloom ring —
        // 12-block growth aura for 60 seconds, once per hour, only while the
        // player stands inside it
        if (player.isShiftKeyDown() && StillPath.rank(storage, player.getUUID()) >= 9) {
            return tryBloom(player, level, pos);
        }
        boolean[] allowed = {false};
        storage.stillUpdate(player.getUUID(), still -> {
            com.slimefun.fabric.still.StillBudget.rollover(still, StillPath.dayOf(level));
            int used = still.getIntOr("tendedToday", 0);
            if (used < 30) {
                still.putInt("tendedToday", used + 1);
                // the tend streak: consecutive server days with a tending action
                int day = StillPath.dayOf(level);
                int lastDay = still.getIntOr("tendDay", -1);
                if (lastDay == day - 1) {
                    still.putInt("tendStreak", still.getIntOr("tendStreak", 0) + 1);
                } else if (lastDay != day) {
                    still.putInt("tendStreak", 1);
                }
                still.putInt("tendDay", day);
                allowed[0] = true;
            }
        });
        if (!allowed[0]) {
            player.sendSystemMessage(net.minecraft.network.chat.Component
                    .literal("§8The hands are tired. Thirty tendings a day."), true);
            return true;
        }
        if (bonemealable) {
            ((net.minecraft.world.level.block.BonemealableBlock) state.getBlock())
                    .performBonemeal(level, level.getRandom(), pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
        } else {
            // exotic plant: advance the ripening timer by five minutes of growth
            String key = "plant:" + level.dimension().identifier() + ";"
                    + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
            var plantState = storage.machineState(key);
            if (plantState.contains("t")) {
                plantState.putLong("t", plantState.getLongOr("t", level.getGameTime()) - 6000);
                storage.touchMachines();
            }
        }
        if (!Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                    pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 3, 0.25, 0.25, 0.25, 0);
        }
        // the design's garden lean: a cosmetic flourish on the real growth
        // tick only — refused, capped and bloom clicks reach none of it
        StillLean.onTended(player, level, pos);
        return true;
    }

    // ---- calm (design 9.1): in-memory 0-100, auras need calm above 50 ----
    private static final Map<UUID, Integer> calm = new HashMap<>();
    private static final Map<UUID, Long> lastCombat = new HashMap<>();

    /** Current calm 0-100; players start at 60 so auras are on until disturbed. */
    public static int calm(UUID player) {
        return calm.getOrDefault(player, 60);
    }

    /** test hook: set calm directly */
    public static void setCalm(UUID player, int value) {
        calm.put(player, Math.max(0, Math.min(100, value)));
    }

    private static void dropCalm(UUID player, int amount) {
        calm.put(player, Math.max(0, calm(player) - amount));
    }

    // ---- rank 9 Bloom ----
    private static final Map<UUID, long[]> bloomCooldown = new HashMap<>(); // last activation ms
    private static final Map<UUID, BloomRing> activeBlooms = new HashMap<>();

    private record BloomRing(String dim, net.minecraft.core.BlockPos centre, long expiresAt, int radius) {}

    static boolean tryBloom(ServerPlayer player, net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.BlockPos pos) {
        long now = System.currentTimeMillis();
        long last = bloomCooldown.getOrDefault(player.getUUID(), new long[]{0L})[0];
        if (now - last < 3_600_000L) {
            return false; // on cooldown: fall through to a normal tend
        }
        bloomCooldown.put(player.getUUID(), new long[]{now});
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        int rank = StillPath.rank(storage, player.getUUID());
        int radius = auraRadius(12, rank, storage.still(player.getUUID()).getIntOr("kalpa", 0));
        activeBlooms.put(player.getUUID(), new BloomRing(
                level.dimension().identifier().toString(), pos.immutable(), now + 60_000L, radius));
        player.sendSystemMessage(net.minecraft.network.chat.Component
                .literal("§aThe garden blooms around you."), true);
        return true;
    }

    private static void tickBloom(ServerPlayer player, net.minecraft.server.level.ServerLevel level) {
        BloomRing ring = activeBlooms.get(player.getUUID());
        if (ring == null) {
            return;
        }
        if (System.currentTimeMillis() > ring.expiresAt()
                || !level.dimension().identifier().toString().equals(ring.dim())
                || player.blockPosition().distSqr(ring.centre()) > (double) ring.radius() * ring.radius()) {
            activeBlooms.remove(player.getUUID());
            return;
        }
        // a few growth ticks per second across the circle — real random ticks,
        // never item creation
        var rng = level.getRandom();
        for (int i = 0; i < 6; i++) {
            int span = ring.radius() * 2 + 1;
            int dx = rng.nextInt(span) - ring.radius();
            int dz = rng.nextInt(span) - ring.radius();
            int dy = rng.nextInt(7) - 3;
            var pos = ring.centre().offset(dx, dy, dz);
            var state = level.getBlockState(pos);
            if (state.getBlock() instanceof net.minecraft.world.level.block.BonemealableBlock bn
                    && bn.isValidBonemealTarget(level, pos, state,
                            net.minecraft.world.level.block.BonemealSource.INTERACTION)) {
                bn.performBonemeal(level, rng, pos, state,
                        net.minecraft.world.level.block.BonemealSource.INTERACTION);
            } else if (state.isRandomlyTicking()) {
                state.randomTick(level, pos, rng);
            }
        }
    }

    // ---- rank 11 Gaze: mark a block within 64, teleport after a sitting ----
    private static final Map<UUID, long[]> gazeCooldown = new HashMap<>();
    private static final Map<UUID, GazeMark> gazeMarks = new HashMap<>();

    private record GazeMark(String dim, net.minecraft.core.BlockPos pos, long markedAt) {}

    /** sneak + empty-hand click marks the block for the next completed sitting. */
    public static boolean tryGazeMark(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        if (StillPath.rank(storage, player.getUUID()) < 11) {
            return false;
        }
        if (!player.getInventory().getItem(player.getInventory().getSelectedSlot()).isEmpty()) {
            return false;
        }
        if (pos.distSqr(player.blockPosition()) > 64.0 * 64.0) {
            return false;
        }
        gazeMarks.put(player.getUUID(), new GazeMark(
                player.level().dimension().identifier().toString(), pos.immutable(),
                System.currentTimeMillis()));
        StillGazeVisuals.onMark(player);
        player.sendSystemMessage(net.minecraft.network.chat.Component
                .literal("§8The gaze holds the place. Finish a sitting to go there."), true);
        return true;
    }

    /** True while this keeper holds a gaze mark; package-visible for the mote poll. */
    static boolean gazeMarkHeld(UUID player) {
        return gazeMarks.containsKey(player);
    }

    /** called from practice completion: a fresh mark sends the player to it,
     *  subject to the 5-minute cooldown. Returns true when a teleport happened. */
    public static boolean completeGaze(ServerPlayer player) {
        GazeMark mark = gazeMarks.remove(player.getUUID());
        if (mark == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - mark.markedAt() > 300_000L
                || now - gazeCooldown.getOrDefault(player.getUUID(), new long[]{0L})[0] < 300_000L) {
            return false;
        }
        if (!player.level().dimension().identifier().toString().equals(mark.dim())) {
            return false;
        }
        var pos = mark.pos();
        gazeCooldown.put(player.getUUID(), new long[]{now});
        var from = player.position();
        player.teleportTo(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
        StillGazeVisuals.onComplete(player, from, pos);
        player.sendSystemMessage(net.minecraft.network.chat.Component
                .literal("§8The gaze arrives."), true);
        return true;
    }

    /** rank 6 Toll: sneak-ringing a bell clears negative effects within 16
     *  blocks, once per hour per player. Returns true when the ring was a toll. */
    public static boolean tryToll(ServerPlayer player, net.minecraft.core.BlockPos bell) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        if (StillPath.rank(storage, player.getUUID()) < 6) {
            return false;
        }
        long now = System.currentTimeMillis();
        long last = tollCooldown.getOrDefault(player.getUUID(), 0L);
        if (now - last < 3_600_000L) {
            player.sendSystemMessage(net.minecraft.network.chat.Component
                    .literal("§8The bell is still silent from the last toll."), true);
            return true;
        }
        tollCooldown.put(player.getUUID(), now);
        int cleared = 0;
        for (ServerPlayer other : player.level().players()) {
            int tollRadius = auraRadius(16, StillPath.rank(storage, player.getUUID()),
                    storage.still(player.getUUID()).getIntOr("kalpa", 0));
            if (other.blockPosition().distSqr(bell) <= (double) tollRadius * tollRadius) {
                var negatives = other.getActiveEffects().stream()
                        .filter(e -> !e.getEffect().value().isBeneficial())
                        .map(e -> e.getEffect())
                        .toList();
                for (var effect : negatives) {
                    other.removeEffect(effect);
                    cleared++;
                }
            }
        }
        if (player.level() instanceof net.minecraft.server.level.ServerLevel level
                && StillVisuals.on(storage, player.getUUID(), StillVisuals.Visual.TOLL)) {
            int fxRadius = auraRadius(16, StillPath.rank(storage, player.getUUID()),
                    storage.still(player.getUUID()).getIntOr("kalpa", 0));
            StillTollFx.start(level, bell, fxRadius);
        }
        player.sendSystemMessage(net.minecraft.network.chat.Component
                .literal("§6The toll carries. " + cleared + " afflictions lifted."), true);
        return true;
    }

    private static final Map<UUID, Long> tollCooldown = new HashMap<>();

    private static final Identifier SAFE_FALL_MOD =
            Identifier.fromNamespaceAndPath("slimefun", "still_safe_fall");
    private static final Identifier STEP_MOD =
            Identifier.fromNamespaceAndPath("slimefun", "still_step_height");
    private static final Identifier GRAVITY_MOD =
            Identifier.fromNamespaceAndPath("slimefun", "still_gravity");

    private static void attribute(ServerPlayer player,
            net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
            Identifier id, double amount, AttributeModifier.Operation op, boolean active) {
        var instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        boolean has = instance.getModifier(id) != null;
        if (active && !has) {
            instance.addTransientModifier(new AttributeModifier(id, amount, op));
        } else if (!active && has) {
            instance.removeModifier(id);
        }
    }

    /** test-visible wrapper for the calm/aura pass */
    public static void tickCalmAndAurasPublic(ServerPlayer player, SlimefunStorage storage, int rank) {
        tickCalmAndAuras(player, storage, rank);
    }

    /** one calm + aura pass per second per player */
    private static void tickCalmAndAuras(ServerPlayer player, SlimefunStorage storage, int rank) {
        UUID id = player.getUUID();
        long now = System.currentTimeMillis();
        boolean inCombat = now - lastCombat.getOrDefault(id, 0L) < 5000;
        int c = calm(id);
        // rank 13: calm no longer decays outside combat. Sprinting and powered
        // tools still cost calm for lower ranks; damage and kills always cost it.
        boolean undecaying = rank >= 13 && !inCombat;
        if (player.isSprinting() && !undecaying) {
            c = Math.max(0, c - 2);
        } else if (!inCombat) {
            c = Math.min(100, c + 4);
        }
        // powered tools cost calm while they are actively swung (design 9.1) —
        // the gadget table in electric.json is the powered-tool registry
        if (!undecaying && now - lastSwing.getOrDefault(id, 0L) < 1500
                && isPoweredTool(player.getMainHandItem())) {
            c = Math.max(0, c - 2);
        }
        calm.put(id, c);

        boolean calmAura = c > 50;
        // rank 5 Lantern: nearby hostile mobs lose aggro on the calm player
        if (rank >= 5 && calmAura) {
            var box = new net.minecraft.world.phys.AABB(player.blockPosition()).inflate(
                    auraRadius(8, rank, storage.still(player.getUUID()).getIntOr("kalpa", 0)));
            for (var mob : player.level().getEntitiesOfClass(
                    net.minecraft.world.entity.Mob.class, box)) {
                if (mob.getTarget() == player) {
                    mob.setTarget(null);
                }
            }
        }
        // rank 6 attributes: safe fall +8, step height 1 (additive to the default 0.6)
        boolean r6 = rank >= 6;
        attribute(player, Attributes.SAFE_FALL_DISTANCE, SAFE_FALL_MOD, 8.0,
                AttributeModifier.Operation.ADD_VALUE, r6);
        attribute(player, Attributes.STEP_HEIGHT, STEP_MOD, 0.4,
                AttributeModifier.Operation.ADD_VALUE, r6);
        // rank 7: gravity x0.6 while calm (cloud-step proper — walking on air —
        // is deferred; documented deviation in the pack description)
        attribute(player, Attributes.GRAVITY, GRAVITY_MOD, -0.4,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, rank >= 7 && calmAura);
        // rank 9: regeneration in water and rain; water walking while calm
        if (rank >= 9) {
            if ((player.isInWaterOrRain()) && player.getHealth() < player.getMaxHealth()
                    && player.tickCount % 40 == 0) {
                player.heal(1.0f);
            }
            if (calmAura && player.isInWater() && !player.isUnderWater()) {
                // buoyancy: walking on water while calm — hold the surface
                var pos = player.blockPosition();
                var below = player.level().getBlockState(pos.below());
                if (below.getFluidState().isSource() || player.level().getBlockState(pos)
                        .getFluidState().isSource()) {
                    player.setDeltaMovement(player.getDeltaMovement().x,
                            Math.max(player.getDeltaMovement().y, 0.0),
                            player.getDeltaMovement().z);
                    player.resetFallDistance();
                }
            }
        }
        // rank 10: creative-style flight inside any consecrated sanctuary radius
        boolean inSanctuary = rank >= 10 && insideSanctuary(player, storage);
        var abilities = player.getAbilities();
        if (inSanctuary && !abilities.mayfly) {
            abilities.mayfly = true;
            player.onUpdateAbilities();
            flightGranted.add(id);
        } else if (!inSanctuary && flightGranted.remove(id)) {
            abilities.mayfly = false;
            abilities.flying = false;
            player.onUpdateAbilities();
        }
        // rank 10 slow fall everywhere: soft gravity override while airborne and falling fast
        if (rank >= 10 && !player.onGround() && player.getDeltaMovement().y < -0.4
                && !abilities.flying) {
            player.setDeltaMovement(player.getDeltaMovement().x, -0.4,
                    player.getDeltaMovement().z);
            player.resetFallDistance();
        }
        // rank 10 Sky-seat: sneaking while airborne holds the player in place —
        // seated in mid-air. The personal-sky packet layer (dawn for the seated
        // player only) is a documented deferral to the polish slice.
        if (rank >= 10 && player.isShiftKeyDown() && !player.onGround() && !abilities.flying
                && player.getDeltaMovement().y < 0) {
            player.setDeltaMovement(player.getDeltaMovement().x, 0.0,
                    player.getDeltaMovement().z);
            player.resetFallDistance();
        }
        if (player.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            tickBloom(player, sl);
        }
    }

    private static final java.util.Set<UUID> flightGranted = new java.util.HashSet<>();

    /** true while inside the radius of a consecrated sanctuary (any tier). */
    public static boolean insideSanctuary(ServerPlayer player, SlimefunStorage storage) {
        String dim = player.level().dimension().identifier().toString();
        for (String key : sanctuaryCoreKeys(storage)) {
            BlockPosCore pos = BlockPosCore.parse(key, dim);
            if (pos == null) {
                continue;
            }
            var state = storage.machineStateOrNull(key);
            if (state == null || !state.getBooleanOr("consecrated", false)) {
                continue;
            }
            int tier = state.getIntOr("tier", 1);
            StillData.load();
            var def = StillData.sanctuaries.get(tier);
            double radius = def != null ? def.radius() : 8;
            if (pos.pos().distSqr(player.blockPosition()) <= radius * radius) {
                return true;
            }
        }
        return false;
    }

    private static java.util.List<String> sanctuaryCoreKeys(SlimefunStorage storage) {
        var out = new java.util.ArrayList<String>();
        for (String id : new String[]{"STILL_BELL_BRONZE", "STILL_BELL_SILVER",
                "STILL_BELL_VOID", "STILL_CUSHION"}) {
            for (String key : storage.keysWithId(id)) {
                out.add(key);
            }
        }
        return out;
    }

    /** small core-position parser (dimension-prefixed keys) */
    private record BlockPosCore(net.minecraft.core.BlockPos pos) {
        static BlockPosCore parse(String key, String dim) {
            String[] parts = key.split(";");
            if (parts.length != 4 || !parts[0].equals(dim)) {
                return null;
            }
            try {
                return new BlockPosCore(new net.minecraft.core.BlockPos(
                        Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                        Integer.parseInt(parts[3])));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /** rank 11 void immunity rescue: a player falling out of the world is put
     *  back on their consecrated seat (or their respawn point without one). */
    private static void rescueFromVoid(ServerPlayer player, SlimefunStorage storage) {
        String seatKey = storage.still(player.getUUID()).getStringOr("seat", "");
        net.minecraft.core.BlockPos target = null;
        if (!seatKey.isEmpty()) {
            target = StillSanctuary.parseKey(seatKey,
                    player.level().dimension().identifier().toString());
        }
        if (target == null && player.getRespawnConfig() != null) {
            var respawn = player.getRespawnConfig().respawnData();
            if (respawn.dimension().equals(player.level().dimension())) {
                target = respawn.pos();
            }
        }
        if (target == null && player.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            target = sl.getRespawnData().pos();
        }
        if (target != null) {
            player.teleportTo(target.getX() + 0.5, target.getY() + 1.0, target.getZ() + 0.5);
            player.resetFallDistance();
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§7The void declines. You are set back on your feet."), true);
        }
    }

    /** true for the powered gadgets of electric.json — jetpacks, powered tools
     *  and armor pieces with a joule capacity */
    static boolean isPoweredTool(net.minecraft.world.item.ItemStack stack) {
        String id = com.slimefun.fabric.SlimefunItems.idOf(stack);
        if (id == null || com.slimefun.fabric.SlimefunData.electric == null
                || !com.slimefun.fabric.SlimefunData.electric.has("gadgets")) {
            return false;
        }
        return com.slimefun.fabric.SlimefunData.electric.getAsJsonObject("gadgets").has(id);
    }

    // ---- rank 1 Listen: stillness reveals nearby presences ----

    private static final class ListenProgress {
        double x;
        double y;
        double z;
        int stillTicks;
        boolean triggered;
    }

    private record ListenGlow(net.minecraft.world.entity.Entity entity, long expiresAtMillis) {}

    /** One second of the Listen check. The production caller runs this once per
     *  second; tests call it directly with the same contract. Returns the number
     *  of mobs outlined when the ability triggers, otherwise zero. */
    static int tickListen(ServerPlayer player, int actualRank) {
        if (actualRank < 1 || !player.isShiftKeyDown() || player.isSpectator()) {
            listenProgress.remove(player.getUUID());
            return 0;
        }
        boolean motionless = player.getDeltaMovement().lengthSqr() < 1.0E-6;
        if (!motionless) {
            listenProgress.remove(player.getUUID());
            return 0;
        }
        ListenProgress progress = listenProgress.computeIfAbsent(player.getUUID(), id -> {
            ListenProgress created = new ListenProgress();
            created.x = player.getX();
            created.y = player.getY();
            created.z = player.getZ();
            return created;
        });
        double dx = player.getX() - progress.x;
        double dy = player.getY() - progress.y;
        double dz = player.getZ() - progress.z;
        if (dx * dx + dy * dy + dz * dz > 1.0E-4) {
            progress.x = player.getX();
            progress.y = player.getY();
            progress.z = player.getZ();
            progress.stillTicks = 0;
            progress.triggered = false;
        }
        progress.stillTicks++;
        if (progress.triggered || progress.stillTicks < 3) {
            return 0;
        }
        progress.triggered = true;
        return activateListen(player);
    }

    private static int activateListen(ServerPlayer player) {
        if (!(player.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return 0;
        }
        var nearby = level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                player.getBoundingBox().inflate(16.0),
                entity -> entity != player && !(entity instanceof net.minecraft.world.entity.player.Player)
                        && entity.isAlive());
        // the siddhi switch hides the presentation only: the listener still
        // hears how many presences answer, the outlines are what goes dark
        boolean shown = StillVisuals.on(player, StillVisuals.Visual.LISTEN);
        int outlined = 0;
        if (shown) {
            long expires = System.currentTimeMillis() + 10_000L;
            List<ListenGlow> leases = listenGlows.computeIfAbsent(player.getUUID(), id -> new ArrayList<>());
            for (var entity : nearby) {
                if (outlined >= 32) {
                    break;
                }
                sendListenGlow(player, entity, true);
                int entityId = entity.getId();
                leases.removeIf(lease -> lease.entity().getId() == entityId);
                leases.add(new ListenGlow(entity, expires));
                outlined++;
            }
        } else {
            outlined = Math.min(nearby.size(), 32);
        }
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(outlined == 0
                ? "§8You listen. Nothing stirs."
                : "§8You listen. §f" + outlined + " §7presence" + (outlined == 1 ? "" : "s") + " answer."), true);
        if (shown && !Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 0.2, player.getZ(), 8, 0.3, 0.05, 0.3, 0.0);
            level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.35f, 0.8f);
        }
        return outlined;
    }

    /** Sends a client-local entity metadata override. The server entity never
     *  becomes glowing, so only this listener receives the outline. */
    private static void sendListenGlow(ServerPlayer viewer, net.minecraft.world.entity.Entity entity,
            boolean glowing) {
        Byte currentValue = entity.getEntityData().get(SHARED_FLAGS);
        byte current = currentValue == null ? 0 : currentValue;
        byte updated = glowing ? (byte) (current | GLOWING_FLAG_MASK)
                : (byte) (current & ~GLOWING_FLAG_MASK);
        viewer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(
                entity.getId(), java.util.List.of(
                        net.minecraft.network.syncher.SynchedEntityData.DataValue.create(SHARED_FLAGS, updated))));
    }

    private static void expireListenGlows(MinecraftServer server) {
        long now = System.currentTimeMillis();
        var viewers = new ArrayList<>(listenGlows.keySet());
        for (UUID viewerId : viewers) {
            List<ListenGlow> leases = listenGlows.get(viewerId);
            if (leases == null) {
                continue;
            }
            ServerPlayer viewer = server.getPlayerList().getPlayer(viewerId);
            leases.removeIf(lease -> {
                if (lease.expiresAtMillis() > now) {
                    return false;
                }
                if (viewer != null) {
                    sendListenGlow(viewer, lease.entity(), false);
                }
                return true;
            });
            if (leases.isEmpty()) {
                listenGlows.remove(viewerId);
            }
        }
    }

    static int activeListenGlows(UUID viewer) {
        List<ListenGlow> leases = listenGlows.get(viewer);
        return leases == null ? 0 : leases.size();
    }

    /** Switched off mid-listen: lift every live outline from the listener's
     *  client now rather than letting the ten-second leases fade. */
    static void clearListenGlows(ServerPlayer viewer) {
        List<ListenGlow> leases = listenGlows.remove(viewer.getUUID());
        if (leases == null) {
            return;
        }
        for (ListenGlow lease : leases) {
            sendListenGlow(viewer, lease.entity(), false);
        }
    }

    // ---- rank 13 Quiet Sun ----

    private static final long QUIET_SUN_COOLDOWN_MILLIS = 24L * 3600 * 1000;
    private static final long QUIET_SUN_DURATION_MILLIS = 5L * 60 * 1000;

    /** Radii of the path's auras double at rank 13 (design 9.1); Kalpas add
     *  the small diminishing radius bonus of design 9.3. */
    public static int auraRadius(int base, int rank) {
        return auraRadius(base, rank, 0);
    }

    public static int auraRadius(int base, int rank, int kalpaCount) {
        int radius = rank >= 13 ? base * 2 : base;
        return rank >= 13 ? radius + StillData.kalpaAuraBonus(kalpaCount) : radius;
    }

    /** True while this player's Quiet Sun is inside its five-minute active window. */
    public static boolean quietSunActive(ServerPlayer player, SlimefunStorage storage) {
        if (StillPath.rank(storage, player.getUUID()) < 13 || calm(player.getUUID()) <= 50) {
            return false;
        }
        long until = storage.still(player.getUUID()).getLongOr("quietSunUntil", 0);
        return until > System.currentTimeMillis();
    }

    /** True when the player stands inside any active Quiet Sun radius. */
    public static boolean quietSunAffected(ServerPlayer player, SlimefunStorage storage) {
        if (!(player.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return false;
        }
        for (ServerPlayer source : level.players()) {
            if (!quietSunActive(source, storage)) {
                continue;
            }
            int radius = auraRadius(48, StillPath.rank(storage, source.getUUID()),
                    storage.still(source.getUUID()).getIntOr("kalpa", 0));
            if (source.blockPosition().distSqr(player.blockPosition()) <= (double) radius * radius) {
                return true;
            }
        }
        return false;
    }

    private static int quietSunCacheTick = Integer.MIN_VALUE;
    private static long quietSunCacheRevision = -1;
    private static final java.util.Map<String, Boolean> quietSunLevelCache = new java.util.HashMap<>();

    /** Whether any active Quiet Sun exists in this level, cached for one server
     *  tick. Presence/lantern/lotus polls ask this once per online player per
     *  tick; without the cache each of those players scans every other player. */
    private static boolean quietSunActiveInLevel(ServerPlayer player, SlimefunStorage storage) {
        if (!(player.level() instanceof net.minecraft.server.level.ServerLevel level)) {
            return false;
        }
        var server = level.getServer();
        int tick = server.getTickCount();
        long revision = storage.stillRevision();
        if (tick != quietSunCacheTick || revision != quietSunCacheRevision) {
            quietSunCacheTick = tick;
            quietSunCacheRevision = revision;
            quietSunLevelCache.clear();
        }
        String dim = level.dimension().identifier().toString();
        return quietSunLevelCache.computeIfAbsent(dim, key -> {
            for (ServerPlayer source : level.players()) {
                if (quietSunActive(source, storage)) {
                    return true;
                }
            }
            return false;
        });
    }

    /** Effective rank for rank 1-9 passives only: Quiet Sun lends those, never abilities. */
    public static int effectiveRank(ServerPlayer player, SlimefunStorage storage) {
        int actual = StillPath.rank(storage, player.getUUID());
        if (actual >= 9 || !quietSunActiveInLevel(player, storage)) {
            return actual;
        }
        return quietSunAffected(player, storage) ? 9 : actual;
    }

    /** Sneak + empty hand on the Empty Seat: five minutes of shared tier 1-9 passives. */
    public static boolean tryQuietSun(ServerPlayer player, net.minecraft.core.BlockPos seat) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        if (StillPath.rank(storage, player.getUUID()) < 13) {
            return false;
        }
        if (calm(player.getUUID()) <= 50) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§8The sun does not rise in an unsettled mind."), true);
            return true;
        }
        String seatKey = StillSanctuary.keyOf(player.level().dimension().identifier().toString(), seat);
        var seatState = storage.machineStateOrNull(seatKey);
        if (seatState == null || !seatState.getBooleanOr("consecrated", false)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§8The seat has not yet been consecrated."), true);
            return true;
        }
        long now = System.currentTimeMillis();
        long last = storage.still(player.getUUID()).getLongOr("quietSunAt", 0);
        if (now - last < QUIET_SUN_COOLDOWN_MILLIS) {
            long hours = (QUIET_SUN_COOLDOWN_MILLIS - (now - last) + 3_599_000L) / 3_600_000L;
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "§8The Quiet Sun has already risen today. About " + hours + "h remain."), true);
            return true;
        }
        long until = now + QUIET_SUN_DURATION_MILLIS;
        storage.stillUpdate(player.getUUID(), still -> {
            still.putLong("quietSunAt", now);
            still.putLong("quietSunUntil", until);
        });
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "§6The Quiet Sun rises. §fFor five minutes, the garden shares your peace."));
        if (!Boolean.getBoolean("slimefun.gametest")
                && player.level() instanceof net.minecraft.server.level.ServerLevel level) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.6, player.getZ(), 48, 3.0, 1.0, 3.0, 0.01);
        }
        return true;
    }

    /** rank 11: no oxygen need on Galactifun worlds while calm — consulted by
     *  GalactifunSpace's suit-oxygen step */
    public static boolean oxygenFree(ServerPlayer player) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        return StillPath.rank(storage, player.getUUID()) >= 11 && calm(player.getUUID()) > 50;
    }

    public static void tickPassives(MinecraftServer server) {
        if (++tick % 20 != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        expireListenGlows(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            int rank = effectiveRank(player, storage);
            tickCalmAndAuras(player, storage, rank);
            StillPresence.tick(player, storage, rank);
            com.slimefun.fabric.still.StillRituals.tickCeremony(player);
            if (rank >= 1) {
                hungerPassive(player);
            }
            sneakPassive(player, rank >= 2);
            tickListen(player, StillPath.rank(storage, player.getUUID()));
        }
    }

    private static void hungerPassive(ServerPlayer player) {
        int food = player.getFoodData().getFoodLevel();
        Integer last = lastFood.put(player.getUUID(), food);
        if (last != null && food < last) {
            // refund 20% of lost shanks in expectation, never above the previous level
            int lost = last - food;
            for (int i = 0; i < lost; i++) {
                if (player.level().getRandom().nextFloat() < 0.2f) {
                    player.getFoodData().setFoodLevel(Math.min(last, food + 1));
                    break;
                }
            }
        }
    }

    private static void sneakPassive(ServerPlayer player, boolean active) {
        var attribute = player.getAttribute(Attributes.SNEAKING_SPEED);
        if (attribute == null) {
            return;
        }
        boolean present = attribute.getModifier(SNEAK_MOD) != null;
        boolean want = active && player.isShiftKeyDown();
        if (want && !present) {
            attribute.addTransientModifier(new AttributeModifier(SNEAK_MOD, 0.5,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        } else if (!want && present) {
            attribute.removeModifier(SNEAK_MOD);
        }
    }
}

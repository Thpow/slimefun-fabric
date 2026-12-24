package com.slimefun.fabric;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Util;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class InfinityGearMechanics implements ModInitializer {
    private static final String MATRIX = "INFINITY_MATRIX";
    private static final String RUNE = "VEIN_MINER_RUNE";
    private static final String OWNER_PREFIX = "UUID: ";
    private static final String VEIN_LORE = "Veinminer - Crouch to use";
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final Set<String> ARMOR = Set.of(
            "INFINITY_CROWN", "INFINITY_CHESTPLATE", "INFINITY_LEGGINGS", "INFINITY_BOOTS");
    private static final String[] ALLOWED = {
            "_ORE", "_LOG", "_WOOD", "GILDED", "SOUL", "GRAVEL", "MAGMA", "OBSIDIAN",
            "DIORITE", "ANDESITE", "GRANITE", "_LEAVES", "GLASS", "DIRT", "GRASS", "DEBRIS", "GLOWSTONE"};
    private static final int MAX_VEIN = 64;
    private static final long COOLDOWN_MS = 1000;
    private static final double RITUAL_RANGE = 1.5;

    private record Ritual(ResourceKey<Level> dimension, UUID rune, UUID tool, UUID thrower,
                          Vec3 origin, int finishTick) {}

    private final List<Ritual> pending = new ArrayList<>();
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private boolean processingVein;

    @Override
    public void onInitialize() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof Player player
                        && (source.is(DamageTypes.FLY_INTO_WALL) || source.getEntity() instanceof Bee)
                        && wearsInfinityArmor(player)));
        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (!(player instanceof ServerPlayer serverPlayer) || player.isSpectator()) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);
            if (!MATRIX.equals(SlimefunItems.idOf(stack))) {
                return InteractionResult.PASS;
            }
            if (SlimefunItems.disabledFor(serverPlayer.level().getServer(), MATRIX)) {
                return InteractionResult.FAIL;
            }
            useMatrix(serverPlayer, stack);
            return InteractionResult.CONSUME;
        });
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        PlayerBlockBreakEvents.AFTER.register(this::onBlockBreak);
    }

    public static boolean wearsInfinityArmor(Player player) {
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            String id = SlimefunItems.idOf(player.getItemBySlot(slot));
            if (id != null && ARMOR.contains(id)) {
                return true;
            }
        }
        return false;
    }

    private static void useMatrix(ServerPlayer player, ItemStack matrix) {
        List<Component> lines = new ArrayList<>(lore(matrix));
        String owner = OWNER_PREFIX + player.getUUID();
        for (var it = lines.iterator(); it.hasNext();) {
            String line = it.next().getString();
            if (!line.startsWith(OWNER_PREFIX)) {
                continue;
            }
            if (!owner.equals(line)) {
                message(player, "You do not own this matrix!", ChatFormatting.YELLOW);
                return;
            }
            if (player.isShiftKeyDown()) {
                it.remove();
                matrix.set(DataComponents.LORE, new ItemLore(lines));
                message(player, "Ownership removed!", ChatFormatting.GOLD);
                setFlight(player, false);
            } else {
                setFlight(player, !player.getAbilities().mayfly);
            }
            return;
        }
        lines.add(Component.literal(owner).withStyle(ChatFormatting.GREEN));
        matrix.set(DataComponents.LORE, new ItemLore(lines));
        message(player, "Ownership claimed!", ChatFormatting.GOLD);
        setFlight(player, true);
    }

    private static void setFlight(ServerPlayer player, boolean enabled) {
        player.getAbilities().mayfly = enabled;
        if (!enabled) {
            player.getAbilities().flying = false;
        }
        player.onUpdateAbilities();
        message(player, enabled ? "Infinity Flight Enabled!" : "Infinity Flight Disabled!",
                enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    private static void message(ServerPlayer player, String text, ChatFormatting color) {
        player.sendSystemMessage(Component.literal(text).withStyle(color));
    }

    private static List<Component> lore(ItemStack stack) {
        return stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
    }

    private static boolean hasVeinMiner(ItemStack stack) {
        return lore(stack).stream().anyMatch(line -> VEIN_LORE.equals(line.getString()));
    }

    private static boolean isSingleRune(ItemStack stack) {
        return stack.getCount() == 1 && RUNE.equals(SlimefunItems.idOf(stack));
    }

    private static boolean isCompatibleTool(ItemStack stack) {
        return stack.getCount() == 1 && stack.has(DataComponents.MAX_DAMAGE)
                && !RUNE.equals(SlimefunItems.idOf(stack)) && !hasVeinMiner(stack);
    }

    private void tick(MinecraftServer server) {
        int tick = server.getTickCount();
        if (tick % 10 != 0) {
            return;
        }
        long now = Util.getMillis();
        cooldowns.values().removeIf(expires -> expires <= now);
        boolean enabled = !SlimefunItems.disabledFor(server, RUNE);
        for (var it = pending.iterator(); it.hasNext();) {
            Ritual ritual = it.next();
            if (ritual.finishTick() <= tick) {
                it.remove();
                if (enabled) {
                    finishRitual(server, ritual);
                }
            }
        }
        if (enabled) {
            for (ServerLevel level : server.getAllLevels()) {
                scanRunes(level, tick);
            }
        }
    }

    private void scanRunes(ServerLevel level, int tick) {
        List<Vec3> lightningPositions = new ArrayList<>();
        for (var entity : level.getAllEntities()) {
            if (!(entity instanceof ItemEntity rune) || rune.isRemoved() || rune.getAge() < 20
                    || !isSingleRune(rune.getItem())
                    || pending.stream().anyMatch(r -> r.rune().equals(rune.getUUID()))) {
                continue;
            }
            for (var nearby : level.getEntities(rune, rune.getBoundingBox().inflate(RITUAL_RANGE))) {
                if (!(nearby instanceof ItemEntity tool) || tool.isRemoved() || !isCompatibleTool(tool.getItem())
                        || pending.stream().anyMatch(r -> r.tool().equals(tool.getUUID()))) {
                    continue;
                }
                Vec3 origin = rune.position();
                lightningPositions.add(origin);
                UUID thrower = rune.getOwner() instanceof ServerPlayer player ? player.getUUID() : null;
                pending.add(new Ritual(level.dimension(), rune.getUUID(), tool.getUUID(), thrower,
                        origin, tick + 10));
                break;
            }
        }
        for (Vec3 origin : lightningPositions) {
            LightningBolt lightning = new LightningBolt(EntityTypes.LIGHTNING_BOLT, level);
            lightning.setVisualOnly(true);
            lightning.snapTo(origin.x, origin.y, origin.z);
            level.addFreshEntity(lightning);
        }
    }

    private static void finishRitual(MinecraftServer server, Ritual ritual) {
        ServerLevel level = server.getLevel(ritual.dimension());
        ServerPlayer thrower = ritual.thrower() == null ? null : server.getPlayerList().getPlayer(ritual.thrower());
        if (level == null || !(level.getEntity(ritual.rune()) instanceof ItemEntity rune)
                || rune.isRemoved() || !isSingleRune(rune.getItem())
                || !(level.getEntity(ritual.tool()) instanceof ItemEntity tool)
                || tool.isRemoved() || !isCompatibleTool(tool.getItem())) {
            if (thrower != null) {
                message(thrower, "Failed to add vein miner!", ChatFormatting.RED);
            }
            return;
        }
        ItemStack upgraded = tool.getItem().copy();
        List<Component> lines = new ArrayList<>(lore(upgraded));
        lines.add(Component.literal(VEIN_LORE).withStyle(ChatFormatting.AQUA));
        upgraded.set(DataComponents.LORE, new ItemLore(lines));
        tool.discard();
        rune.discard();
        Vec3 origin = ritual.origin();
        level.sendParticles(ParticleTypes.EXPLOSION, origin.x, origin.y, origin.z, 1, 0, 0, 0, 0);
        level.playSound(null, BlockPos.containing(origin), SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 0.3f, 1.0f);
        ItemEntity result = new ItemEntity(level, origin.x, origin.y, origin.z, upgraded);
        result.setDefaultPickUpDelay();
        level.addFreshEntity(result);
        if (thrower != null) {
            message(thrower, "Added Vein Miner to tool!", ChatFormatting.GREEN);
        }
    }

    private void onBlockBreak(Level world, Player player, BlockPos origin, BlockState state, BlockEntity blockEntity) {
        if (processingVein || !(world instanceof ServerLevel level) || !(player instanceof ServerPlayer serverPlayer)
                || !player.isShiftKeyDown() || !hasVeinMiner(player.getMainHandItem())
                || SlimefunBlocks.idAt(level, origin) != null || SlimefunItems.disabledFor(level.getServer(), RUNE)) {
            return;
        }
        String type = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().toUpperCase(Locale.ROOT);
        if (!isAllowed(type)) {
            return;
        }
        if (player.getFoodData().getFoodLevel() == 0) {
            message(serverPlayer, "You are too tired to vein-mine!", ChatFormatting.GOLD);
            return;
        }
        UUID id = player.getUUID();
        long now = Util.getMillis();
        if (cooldowns.getOrDefault(id, 0L) > now) {
            message(serverPlayer, "You must wait 1 second before using again!", ChatFormatting.GOLD);
            return;
        }
        cooldowns.put(id, now + COOLDOWN_MS);
        processingVein = true;
        try {
            int mined = mineVein(level, serverPlayer, origin, state.getBlock());
            if (mined > 0 && type.endsWith("ORE")) {
                level.addFreshEntity(new ExperienceOrb(level, origin.getX() + 0.5, origin.getY() + 0.5,
                        origin.getZ() + 0.5, mined * 2));
            }
            if (level.getRandom().nextBoolean()) {
                player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel() - 1);
            }
        } finally {
            processingVein = false;
        }
    }

    private static boolean isAllowed(String type) {
        for (String allowed : ALLOWED) {
            if (type.contains(allowed)) {
                return true;
            }
        }
        return false;
    }

    private static int mineVein(ServerLevel level, ServerPlayer player, BlockPos origin, Block block) {
        var visited = new HashSet<BlockPos>();
        var frontier = new ArrayDeque<BlockPos>();
        visited.add(origin);
        frontier.add(origin);
        ItemStack tool = player.getMainHandItem();
        int mined = 0;
        while (!frontier.isEmpty()) {
            BlockPos pos = frontier.removeFirst();
            for (Direction direction : Direction.values()) {
                BlockPos next = pos.relative(direction);
                if (!visited.add(next) || !level.hasChunkAt(next) || !level.mayInteract(player, next)
                        || SlimefunBlocks.idAt(level, next) != null) {
                    continue;
                }
                BlockState state = level.getBlockState(next);
                if (!state.is(block)) {
                    continue;
                }
                BlockEntity blockEntity = level.getBlockEntity(next);
                if (!PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, next, state, blockEntity)) {
                    continue;
                }
                List<ItemStack> drops = !state.requiresCorrectToolForDrops() || player.hasCorrectToolForDrops(state)
                        ? Block.getDrops(state, level, next, blockEntity, player, tool) : List.of();
                if (level.removeBlock(next, false)) {
                    PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, next, state, blockEntity);
                    drops.forEach(drop -> Block.popResource(level, origin, drop));
                    if (++mined == MAX_VEIN) {
                        return mined;
                    }
                    frontier.addLast(next);
                }
            }
        }
        return mined;
    }
}

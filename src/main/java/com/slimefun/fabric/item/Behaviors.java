package com.slimefun.fabric.item;

import com.slimefun.fabric.Consumables;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Right-click behaviors for Slimefun items that work on plain vanilla stacks. */
public final class Behaviors {

    public static void register() {
        UseItemCallback.EVENT.register(Behaviors::onUseItem);
        UseBlockCallback.EVENT.register(Behaviors::onUseBlock);
        // SF4 DebugFishListener: sneak + left-click deletes slimefun block data.
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register(
                (player, level, hand, pos, direction) -> {
                    if (level.isClientSide() || !player.isShiftKeyDown()) {
                        return InteractionResult.PASS;
                    }
                    if (!"DEBUG_FISH".equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
                        return InteractionResult.PASS;
                    }
                    // No sf data at this position -> normal block break proceeds.
                    if (com.slimefun.fabric.SlimefunBlocks.idAt(level, pos) == null) {
                        return InteractionResult.PASS;
                    }
                    String dim = level.dimension().identifier().toString();
                    String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
                    SlimefunStorage storage = SlimefunStorage.get(level.getServer());
                    storage.clearMachineState(key);
                    for (String prefix : new String[] {"machine:", "cargo:", "electric:"}) {
                        storage.clearMachineState(prefix + key);
                    }
                    storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
                    storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
                    player.sendSystemMessage(net.minecraft.network.chat.Component
                            .literal("Slimetech block data cleared."));
                    return InteractionResult.SUCCESS;
                });
    }

    private static InteractionResult onUseItem(Player player, Level level, net.minecraft.world.InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(stack);
        if (id == null || level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        if (SlimefunItems.disabledFor(level.getServer(), id)) {
            return InteractionResult.FAIL;
        }

        if (id.endsWith("_MULTI_TOOL") && Gadgets.multiToolUse(sp, level, hand)) {
            return InteractionResult.CONSUME;
        }
        // Data-driven backpacks (core + addon packs); special ids handled below.
        if (com.slimefun.fabric.SlimefunData.backpacks.has(id)) {
            return Backpacks.open(sp, stack) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return switch (id) {
            case "ENDER_BACKPACK" -> {
                Backpacks.openEnder(sp);
                yield InteractionResult.CONSUME;
            }
            case "PORTABLE_DUSTBIN" -> {
                Backpacks.openDustbin(sp);
                yield InteractionResult.CONSUME;
            }
            case "STAFF_ELEMENTAL_WIND" -> {
                dash(sp);
                yield InteractionResult.CONSUME;
            }
            case "GRAPPLING_HOOK" -> {
                grapple(sp, level);
                yield InteractionResult.CONSUME;
            }
            case "FLASK_OF_KNOWLEDGE" -> {
                fillFlask(player, stack);
                yield InteractionResult.CONSUME;
            }
            // FILLED_FLASK_OF_KNOWLEDGE is an EXPERIENCE_BOTTLE base upstream:
            // right-click throws it like a vanilla bottle o' enchanting.
            case "STAFF_ELEMENTAL_WATER" -> {
                Tools.waterStaff(sp);
                yield InteractionResult.CONSUME;
            }
            case "STAFF_ELEMENTAL_STORM" ->
                    Tools.stormStaff(sp, stack, level)
                            ? InteractionResult.CONSUME : InteractionResult.PASS;
            case "SCROLL_OF_DIMENSIONAL_TELEPOSITION" -> {
                Tools.teleposition(sp, level);
                yield InteractionResult.CONSUME;
            }
            case "MAGIC_EYE_OF_ENDER" ->
                    Tools.eyeOfEnder(sp, level)
                            ? InteractionResult.CONSUME : InteractionResult.PASS;
            case "TOME_OF_KNOWLEDGE_SHARING" ->
                    Tools.tomeOfKnowledge(sp, stack)
                            ? InteractionResult.CONSUME : InteractionResult.PASS;
            case "SPLINT", "RAG" ->
                    Tools.bandage(sp, stack, 0)
                            ? InteractionResult.CONSUME : InteractionResult.PASS;
            case "VITAMINS" -> {
                Consumables.onFinishUsing(stack, level, player);
                stack.shrink(1);
                yield InteractionResult.CONSUME;
            }
            case "MAGIC_SUGAR" -> {
                player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.SPEED, 600, 3));
                stack.shrink(1);
                yield InteractionResult.CONSUME;
            }
            case "BANDAGE" ->
                    Tools.bandage(sp, stack, 1)
                            ? InteractionResult.CONSUME : InteractionResult.PASS;
            case "SEISMIC_AXE" -> {
                Tools.seismicAxe(sp, stack, level);
                yield InteractionResult.CONSUME;
            }
            case "PICKAXE_OF_THE_SEEKER" ->
                    Tools.seeker(sp, level)
                            ? InteractionResult.CONSUME : InteractionResult.PASS;
            default -> InteractionResult.PASS;
        };
    }

    /** Gold Pan / Nether Gold Pan: right-click a gravel block to sift it. */
    private static InteractionResult onUseBlock(
            Player player, Level level, net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(stack);
        if (id != null && SlimefunItems.disabledFor(level.getServer(), id)) {
            return InteractionResult.FAIL;
        }
        // Upstream BackpackListener fires on RIGHT_CLICK_BLOCK too — opening
        // server-side also resyncs the inventory, curing the client ghost-placement
        // of the head item (the desync that made backpacks appear to vanish).
        if (id != null && com.slimefun.fabric.SlimefunData.backpacks.has(id)
                && player instanceof ServerPlayer sp) {
            return Backpacks.open(sp, stack) ? InteractionResult.CONSUME : InteractionResult.FAIL;
        }
        if ("CLIMBING_PICK".equals(id) && player instanceof ServerPlayer sp) {
            return Tools.climbingPick(sp, stack, hitResult)
                    ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        if ("TAPE_MEASURE".equals(id) && player instanceof ServerPlayer sp) {
            tapeMeasure(sp, stack, hitResult.getBlockPos(), level);
            return InteractionResult.CONSUME;
        }
        if ("DEBUG_FISH".equals(id) && player instanceof ServerPlayer sp) {
            return debugFish(sp, hitResult, level) ? InteractionResult.CONSUME
                    : InteractionResult.PASS;
        }
        if (("CHRISTMAS_PRESENT".equals(id) || "EASTER_EGG".equals(id))
                && player instanceof ServerPlayer sp) {
            Tools.present(sp, stack, id, level,
                    hitResult.getBlockPos().relative(hitResult.getDirection()));
            return InteractionResult.CONSUME;
        }
        if (!"GOLD_PAN".equals(id) && !"NETHER_GOLD_PAN".equals(id)) {
            return InteractionResult.PASS;
        }
        var pos = hitResult.getBlockPos();
        var state = level.getBlockState(pos);
        boolean gravel = state.is(Blocks.GRAVEL);
        boolean soulSand = "NETHER_GOLD_PAN".equals(id) && state.is(Blocks.SOUL_SAND);
        if (!gravel && !soulSand) {
            return InteractionResult.PASS;
        }

        level.removeBlock(pos, false);
        // Upstream does not damage the pan; the drop spawns in the world with a
        // break effect (ItemSpawnReason.GOLD_PAN_USE).
        level.levelEvent(2001, pos, net.minecraft.world.level.block.Block.getId(state));
        ItemStack drop = panDrop(level, soulSand);
        if (!drop.isEmpty()) {
            net.minecraft.world.level.block.Block.popResource(level, pos, drop);
        }
        return InteractionResult.CONSUME;
    }

    private static ItemStack panDrop(Level level, boolean soulSand) {
        int roll = level.getRandom().nextInt(100);
        if (soulSand) {
            // NetherGoldPan: quartz 50 / nugget 25 / wart 10 / blaze 8 /
            // glowstone 5 / ghast tear 2
            if (roll < 50) {
                return new ItemStack(Items.QUARTZ);
            }
            if (roll < 75) {
                return new ItemStack(Items.GOLD_NUGGET);
            }
            if (roll < 85) {
                return new ItemStack(Items.NETHER_WART);
            }
            if (roll < 93) {
                return new ItemStack(Items.BLAZE_POWDER);
            }
            if (roll < 98) {
                return new ItemStack(Items.GLOWSTONE_DUST);
            }
            return new ItemStack(Items.GHAST_TEAR);
        }
        // GoldPan: flint 40 / clay 20 / sifted ore 35 / iron nugget 5
        if (roll < 40) {
            return new ItemStack(Items.FLINT);
        }
        if (roll < 60) {
            return new ItemStack(Items.CLAY_BALL);
        }
        if (roll < 95 && SlimefunItems.get("SIFTED_ORE") != null) {
            return SlimefunItems.stack("SIFTED_ORE");
        }
        if (roll < 95) {
            return new ItemStack(Items.FLINT); // fallback if sifted ore missing
        }
        return new ItemStack(Items.IRON_NUGGET);
    }

    /** Wind Staff: dash forward in the look direction. */
    /** SF4 WindStaff: look-direction dash costing 2 hunger, no fall damage. */
    static void dash(ServerPlayer player) {
        if (player.getFoodData().getFoodLevel() < 2) {
            player.sendOverlayMessage(net.minecraft.network.chat.Component
                    .literal("You are too hungry to use this!"));
            return;
        }
        if (!player.isCreative()) {
            player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel() - 2);
        }
        // item-setting "power" default = 4
        Vec3 look = player.getLookAngle().normalize().scale(4);
        player.setDeltaMovement(look);
        player.fallDistance = 0;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(player));
        player.level().sendParticles(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE,
                player.getX(), player.getY(), player.getZ(), 8, 0.2, 0.2, 0.2, 0.01);
    }

    /** SF4 GrapplingHook: fires an arrow projectile; when it lands the player is
     *  pulled toward it with ballistic velocity + fall-damage immunity. */
    static void grapple(ServerPlayer player, Level level) {
        if (Grapple.isGrappling(player.getUUID())) {
            return;
        }
        // SF4 consume-on-use (default true): the hook is consumed outside creative.
        if (!player.isCreative()) {
            player.getMainHandItem().shrink(1);
        }
        Vec3 dir = player.getLookAngle().normalize().scale(2.0);
        var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(
                level, player.getX(), player.getEyeY() - 0.1, player.getZ(),
                new ItemStack(Items.ARROW), null);
        arrow.setOwner(player);
        arrow.setDeltaMovement(dir);
        arrow.addTag(Grapple.TAG);
        level.addFreshEntity(arrow);
        Grapple.track(arrow.getUUID(), player.getUUID(), level.getGameTime());
    }

    /** SF4 DebugFishListener: right-click dumps slimefun block data (or vanilla
     *  info); sneak+right-click places a debug player-head above the block. */
    private static boolean debugFish(ServerPlayer p, BlockHitResult hit, Level level) {
        BlockPos pos = hit.getBlockPos();
        if (p.isShiftKeyDown()) {
            BlockPos place = pos.relative(hit.getDirection());
            level.setBlock(place, net.minecraft.world.level.block.Blocks.PLAYER_HEAD
                    .defaultBlockState(), 3);
            return true;
        }
        var st = level.getBlockState(pos);
        String dim = level.dimension().identifier().toString();
        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        String sfId = com.slimefun.fabric.SlimefunBlocks.idAt(level, pos);
        if (sfId == null) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    st.getBlock().toString() + " @ " + pos.toShortString()
                            + " — vanilla block"));
            return true;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                st.getBlock().toString() + " @ " + pos.toShortString()));
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Id: " + sfId));
        String owner = storage.blockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        if (owner != null && !owner.isEmpty()) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal("Owner: " + owner));
        }
        for (String prefix : new String[] {"", "machine:", "cargo:", "electric:"}) {
            CompoundTag data = storage.machineState(prefix + key);
            if (!data.isEmpty()) {
                p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        (prefix.isEmpty() ? "block" : prefix) + " data: "
                                + data.keySet()));
            }
        }
        long charge = storage.charge(key);
        if (charge > 0) {
            p.sendSystemMessage(net.minecraft.network.chat.Component
                    .literal("Charge: " + charge + " J"));
        }
        return true;
    }

    /** SF4 KnowledgeFlask: 1 XP level -> 1 filled flask (a vanilla xp bottle). */
    private static void fillFlask(Player player, ItemStack stack) {
        if (player.experienceLevel < 1) {
            return;
        }
        ItemStack filled = SlimefunItems.get("FILLED_FLASK_OF_KNOWLEDGE") != null
                ? SlimefunItems.stack("FILLED_FLASK_OF_KNOWLEDGE")
                : new ItemStack(Items.EXPERIENCE_BOTTLE);
        player.giveExperienceLevels(-1);
        stack.shrink(1);
        if (!player.getInventory().add(filled)) {
            player.drop(filled, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    /** SF4 TapeMeasure: sneak-click stores an anchor, click measures distance. */
    private static void tapeMeasure(ServerPlayer p, ItemStack stack, BlockPos pos, Level level) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data != null ? data.copyTag() : new CompoundTag();
        if (p.isShiftKeyDown()) {
            tag.putString("anchor_world", level.dimension().identifier().toString());
            tag.putInt("anchor_x", pos.getX());
            tag.putInt("anchor_y", pos.getY());
            tag.putInt("anchor_z", pos.getZ());
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Successfully set the anchor: " + pos.getX() + " | " + pos.getY() + " | " + pos.getZ()));
            return;
        }
        if (!tag.contains("anchor_x")) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You need to set an anchor before you can start to measure!"));
            return;
        }
        if (!tag.getStringOr("anchor_world", "").equals(level.dimension().identifier().toString())) {
            p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Your anchor seems to be in a different world!"));
            return;
        }
        double dist = Math.sqrt(pos.distSqr(new BlockPos(
                tag.getIntOr("anchor_x", 0), tag.getIntOr("anchor_y", 0), tag.getIntOr("anchor_z", 0))));
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(),
                net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1f);
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                "Measurement taken. Distance: " + new java.text.DecimalFormat("##.###").format(dist)));
    }
}

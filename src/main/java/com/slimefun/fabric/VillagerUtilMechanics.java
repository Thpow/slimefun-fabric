package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Bounded server-side port of the VillagerUtil wand and charm behaviors.
 *
 * <p>Charm links are stored in vanilla custom data, retaining the Slimefun
 * identity and vanilla base item. Teleporting is limited to a loaded villager
 * in the same dimension and a clear, supported, non-hazardous destination.
 */
public final class VillagerUtilMechanics implements ModInitializer {

    private static final String CHARM_UUID = "villagerutil_linked_villager";
    private static final String CHARM_DIMENSION = "villagerutil_linked_dimension";
    private static final String TOKEN = "VU_TOKEN";
    private static final String TRANSPORT_WAND = "VU_TRANSPORT_WAND";
    private static final String TRANSPORT_CHARM = "VU_TRANSPORT_CHARM";
    private static final String TRADE_WAND = "VU_TRADE_WAND";
    private static final String CURE_WAND = "VU_CURE_WAND";
    private static final String NITWIT_WAND = "VU_NITWIT_WAND";
    private static final int COMMAND_NUMBER = java.util.concurrent.ThreadLocalRandom.current()
            .nextInt(1_000_000);
    private static final Map<UUID, UUID> PENDING_TRADE_RESETS = new HashMap<>();

    @Override
    public void onInitialize() {
        UseEntityCallback.EVENT.register(VillagerUtilMechanics::onUseEntity);
        UseBlockCallback.EVENT.register(VillagerUtilMechanics::onUseBlock);
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register(
                (dispatcher, context, environment) -> dispatcher.register(
                        net.minecraft.commands.Commands.literal("resetvillager")
                                .then(net.minecraft.commands.Commands.argument("number",
                                                com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                        .executes(command -> confirmTradeReset(command.getSource(),
                                                com.mojang.brigadier.arguments.IntegerArgumentType
                                                        .getInteger(command, "number"))))));
    }

    private static InteractionResult onUseEntity(
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand,
            Entity entity,
            net.minecraft.world.phys.EntityHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(held);
        if (!isWand(id)) {
            return InteractionResult.PASS;
        }

        if (SlimefunItems.disabledFor(level.getServer(), id)) {
            serverPlayer.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "This VillagerUtil item is currently disabled."));
            return InteractionResult.FAIL;
        }

        if (TRANSPORT_WAND.equals(id) && entity instanceof Villager villager) {
            if (!hasToken(player)) {
                return fail(serverPlayer, "You need a Villager Token.");
            }
            ItemStack charm = SlimefunItems.stack(TRANSPORT_CHARM);
            CustomData oldData = charm.get(DataComponents.CUSTOM_DATA);
            CompoundTag tag = oldData == null ? new CompoundTag() : oldData.copyTag();
            tag.putString(CHARM_UUID, villager.getUUID().toString());
            tag.putString(CHARM_DIMENSION, level.dimension().identifier().toString());
            charm.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
            var charmDefinition = SlimefunItems.get(TRANSPORT_CHARM);
            if (charmDefinition != null) {
                var lore = new ArrayList<Component>();
                for (Component line : charmDefinition.lore()) {
                    lore.add(line.getString().equals("No villager linked")
                            ? Component.literal("Villager linked").withStyle(ChatFormatting.GREEN)
                            : line);
                }
                charm.set(DataComponents.LORE, new ItemLore(lore));
            }
            if (!player.getInventory().add(charm)) {
                return fail(serverPlayer, "You don't have enough inventory space for the charm.");
            }
            consumeToken(player);
            return InteractionResult.SUCCESS_SERVER;
        }

        if (TRADE_WAND.equals(id) && entity instanceof Villager villager) {
            var profession = villager.getVillagerData().profession();
            if (profession.is(VillagerProfession.NONE) || profession.is(VillagerProfession.NITWIT)) {
                return fail(serverPlayer, "This villager does not have a job.");
            }
            if (!hasToken(player)) {
                return fail(serverPlayer, "You need a Villager Token.");
            }
            if (villager.getVillagerData().level() != 1 || villager.getVillagerXp() != 0) {
                PENDING_TRADE_RESETS.put(serverPlayer.getUUID(), villager.getUUID());
                serverPlayer.sendSystemMessage(Component.literal("This villager has its trades locked."));
                serverPlayer.sendSystemMessage(Component.literal("Are you sure you want to reset its trades?"));
                serverPlayer.sendSystemMessage(Component.literal("Click here to reset this villager's trades")
                        .withStyle(net.minecraft.network.chat.Style.EMPTY
                                .withColor(ChatFormatting.GOLD)
                                .withClickEvent(new net.minecraft.network.chat.ClickEvent.RunCommand(
                                        "/resetvillager " + COMMAND_NUMBER))));
                return InteractionResult.FAIL;
            }
            resetProfession(level, villager, profession, false);
            level.playSound(null, villager.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK,
                    SoundSource.NEUTRAL, 1.0f, 1.0f);
            level.playSound(null, villager.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE,
                    SoundSource.NEUTRAL, 1.0f, 1.0f);
            consumeToken(player);
            return InteractionResult.SUCCESS_SERVER;
        }

        if (NITWIT_WAND.equals(id) && entity instanceof Villager villager) {
            if (!villager.getVillagerData().profession().is(VillagerProfession.NITWIT)) {
                return fail(serverPlayer, "This villager is not a nitwit.");
            }
            if (!hasToken(player)) {
                return fail(serverPlayer, "You need a Villager Token.");
            }
            var professions = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION);
            villager.setVillagerData(villager.getVillagerData()
                    .withProfession(professions.getOrThrow(VillagerProfession.NONE)));
            consumeToken(player);
            return InteractionResult.SUCCESS_SERVER;
        }

        if (CURE_WAND.equals(id) && entity instanceof ZombieVillager zombie) {
            if (!hasToken(player)) {
                return fail(serverPlayer, "You need a Villager Token.");
            }
            zombie.setVillagerConversionTime(1);
            consumeToken(player);
            level.playSound(null, zombie.blockPosition(), SoundEvents.ZOMBIE_VILLAGER_CURE,
                    SoundSource.NEUTRAL, 0.3f, 1.0f);
            return InteractionResult.SUCCESS_SERVER;
        }

        // Match upstream's entity-interaction handlers: these tools suppress
        // vanilla entity interaction even when used on the wrong entity type.
        return InteractionResult.FAIL;
    }

    private static InteractionResult onUseBlock(
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        ItemStack charm = player.getItemInHand(hand);
        if (!TRANSPORT_CHARM.equals(SlimefunItems.idOf(charm))) {
            return InteractionResult.PASS;
        }
        if (SlimefunItems.disabledFor(level.getServer(), TRANSPORT_CHARM)) {
            return fail(serverPlayer, "This VillagerUtil item is currently disabled.");
        }

        CustomData data = charm.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = data == null ? new CompoundTag() : data.copyTag();
        String rawUuid = tag.getStringOr(CHARM_UUID, "");
        String dimension = tag.getStringOr(CHARM_DIMENSION, "");
        if (rawUuid.isEmpty() || dimension.isEmpty()) {
            return fail(serverPlayer, "There is no villager linked to this charm.");
        }
        if (!(level instanceof ServerLevel serverLevel)
                || !dimension.equals(level.dimension().identifier().toString())) {
            return fail(serverPlayer, "This charm only works in the villager's dimension.");
        }

        UUID uuid;
        try {
            uuid = UUID.fromString(rawUuid);
        } catch (IllegalArgumentException exception) {
            return fail(serverPlayer, "This charm has an invalid villager link.");
        }
        Entity linked = serverLevel.getEntity(uuid);
        if (!(linked instanceof Villager villager) || !villager.isAlive() || villager.isRemoved()) {
            return fail(serverPlayer, "The linked villager is not loaded or no longer exists.");
        }

        // Restrict use to clicking the top of a block and teleporting onto the
        // supported block above it. This rejects walls, ceilings, unloaded edges,
        // fluid, hazards, and destinations with insufficient collision clearance.
        if (hit.getDirection() != Direction.UP) {
            return fail(serverPlayer, "Use the charm on the top of a safe block.");
        }
        BlockPos destination = hit.getBlockPos().above();
        BlockPos floor = hit.getBlockPos();
        if (!serverLevel.hasChunkAt(destination)
                || !serverLevel.getWorldBorder().isWithinBounds(destination)
                || !serverLevel.getBlockState(floor).isFaceSturdy(serverLevel, floor, Direction.UP)
                || !isSafeFloor(serverLevel, floor)
                || !serverLevel.getBlockState(destination).isAir()
                || !serverLevel.getBlockState(destination.above()).isAir()
                || !serverLevel.getFluidState(destination).isEmpty()
                || !serverLevel.getFluidState(destination.above()).isEmpty()) {
            return fail(serverPlayer, "That is not a safe place for the villager.");
        }

        double x = destination.getX() + 0.5;
        double y = destination.getY();
        double z = destination.getZ() + 0.5;
        AABB targetBox = villager.getBoundingBox().move(
                x - villager.getX(), y - villager.getY(), z - villager.getZ());
        if (!serverLevel.noCollision(villager, targetBox)) {
            return fail(serverPlayer, "There isn't enough room for the villager there.");
        }

        villager.teleportTo(serverLevel, x, y, z, Set.of(),
                villager.getYRot(), villager.getXRot(), true);
        charm.shrink(1);
        return InteractionResult.SUCCESS_SERVER;
    }

    private static void resetProfession(net.minecraft.world.level.Level level, Villager villager,
            net.minecraft.core.Holder<VillagerProfession> profession, boolean resetExperience) {
        var professions = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION);
        var none = professions.getOrThrow(VillagerProfession.NONE);
        villager.setVillagerData(villager.getVillagerData().withProfession(none));
        if (resetExperience) {
            villager.setVillagerXp(0);
            villager.setVillagerData(villager.getVillagerData().withLevel(1));
        }
        villager.setVillagerData(villager.getVillagerData().withProfession(profession));
    }

    private static int confirmTradeReset(net.minecraft.commands.CommandSourceStack source, int number) {
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            source.sendFailure(Component.literal("Only players are able to execute this command!"));
            return 0;
        }
        if (number != COMMAND_NUMBER) {
            player.sendSystemMessage(Component.literal("Invalid command!"));
            return 0;
        }
        UUID villagerId = PENDING_TRADE_RESETS.remove(player.getUUID());
        ServerLevel serverLevel = (ServerLevel) player.level();
        Entity entity = villagerId == null ? null : serverLevel.getEntity(villagerId);
        if (!(entity instanceof Villager villager) || !villager.isAlive()) {
            player.sendSystemMessage(Component.literal("Confirmation took too long!"));
            player.sendSystemMessage(Component.literal(
                    "Right click the villager again and click on the chat message."));
            return 0;
        }
        var profession = villager.getVillagerData().profession();
        if (profession.is(VillagerProfession.NONE) || profession.is(VillagerProfession.NITWIT)) {
            fail(player, "This villager does not have a job.");
            return 0;
        }
        if (!hasToken(player)) {
            fail(player, "You need a Villager Token.");
            return 0;
        }
        resetProfession(serverLevel, villager, profession, true);
        serverLevel.playSound(null, villager.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.NEUTRAL, 1.0f, 1.0f);
        serverLevel.playSound(null, villager.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.NEUTRAL, 1.0f, 1.0f);
        consumeToken(player);
        return 1;
    }

    static int commandNumber() {
        return COMMAND_NUMBER;
    }

    private static boolean isWand(String id) {
        return TRANSPORT_WAND.equals(id) || TRADE_WAND.equals(id)
                || CURE_WAND.equals(id) || NITWIT_WAND.equals(id);
    }

    private static boolean hasToken(net.minecraft.world.entity.player.Player player) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (TOKEN.equals(SlimefunItems.idOf(stack))) {
                return true;
            }
        }
        return false;
    }

    private static void consumeToken(net.minecraft.world.entity.player.Player player) {
        if (player.getAbilities().instabuild) {
            return;
        }
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (TOKEN.equals(SlimefunItems.idOf(stack))) {
                stack.shrink(1);
                return;
            }
        }
    }

    private static boolean isSafeFloor(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return !state.is(Blocks.CACTUS)
                && !state.is(Blocks.MAGMA_BLOCK)
                && !state.is(Blocks.CAMPFIRE)
                && !state.is(Blocks.SOUL_CAMPFIRE)
                && !state.is(Blocks.FIRE)
                && !state.is(Blocks.SOUL_FIRE)
                && !state.is(Blocks.LAVA)
                && !state.is(Blocks.WITHER_ROSE)
                && !state.is(Blocks.SWEET_BERRY_BUSH)
                && level.getFluidState(pos).isEmpty();
    }

    private static InteractionResult fail(ServerPlayer player, String message) {
        player.sendSystemMessage(net.minecraft.network.chat.Component.literal(message));
        return InteractionResult.FAIL;
    }
}

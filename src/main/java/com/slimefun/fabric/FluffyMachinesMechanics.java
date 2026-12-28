package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.electric.Electric;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Bounded FluffyMachines port.
 *
 * <p>Warp Pads: configurators link an origin to a same-dimension destination,
 * and sneaking on the origin pad teleports there (upstream WarpPadConfigurator
 * distance limit of 100 blocks on X/Z, Events.onPlayerWarp clearance checks).
 *
 * <p>Fluffy Barrels: persistent chest menus buffer input and output around
 * the bulk storage in {@link SlimefunStorage#machineState}.
 *
 * <p>Crank Generator: right-clicking a lever mounted on a Generator Core (or
 * the core itself, a port convenience) cranks 16 J into the core's 64 J
 * buffer (upstream CrankGenerator RATE=16 / CAPACITY=64); the EnergyNet draws
 * that buffer because the core is an energy provider.
 *
 * <p>Foundry: upstream multiblock structure check (netherite pillars, glass,
 * cauldron around the SUPERHEATED_FURNACE); first click registers, click
 * with a lava bucket ignites it (plus the cosmetic invisible armor-stand
 * lava head). Then clicking with an accepted dust/ingot melts it into the
 * 138,240-unit store; empty-hand click withdraws a dust stack, sneak-click
 * an ingot stack (GOLD->GOLD_4K, IRON->vanilla iron ingot).
 *
 * <p>Ender Chest Nodes: every Slimefun tick, each placed node with a vanilla
 * ender chest on one horizontal face and a {@link Container} on the opposite
 * face moves one stack — extraction pulls the owner's ender-chest item into
 * the container, insertion pushes the container item into the owner's ender
 * chest (owner = placer, online only, talismans excluded on extraction,
 * no shulker-in-shulker).
 *
 * <p>Watering Can: uses are tracked in the visible "Uses Left: N" lore.
 * Water sources refill it; sugar cane and ageable crops grow with a 30%
 * chance by default, and saplings use vanilla bonemeal mechanics.
 *
 * <p>Fabric entrypoint registration is intentionally external to this class
 * so no shared startup file needs to be changed.
 */
public final class FluffyMachinesMechanics implements ModInitializer {

    private static final String DESTINATION_PREFIX = "Warp destination: ";
    private static final Map<UUID, Boolean> SNEAKING = new HashMap<>();
    private static int maxDistance = 100;

    // ---- barrels ----
    private static final Map<String, Integer> BARREL_CAPACITY = new HashMap<>();
    private static int barrelOverfillDrop = 3240; // upstream OVERFLOW_AMOUNT

    // ---- crank generator ----
    private static int crankEnergy = 16;  // upstream CrankGenerator.RATE
    private static int crankCapacity = 64; // upstream CrankGenerator.CAPACITY / GeneratorCore.getCapacity
    private static final int MAX_NETWORK_SIZE = 200;

    // ---- foundry ----
    private static int foundryMaxStorage = 138240; // upstream SuperheatedFurnace.MAX_STORAGE
    private static final Set<String> FOUNDRY_DUST_TYPES = Set.of(
            "COPPER", "GOLD", "IRON", "LEAD", "ALUMINUM", "ZINC", "TIN", "SILVER", "MAGNESIUM");
    private static final Set<String> FOUNDRY_INGOT_TYPES = Set.of(
            "COPPER", "LEAD", "ALUMINUM", "ZINC", "TIN", "SILVER", "MAGNESIUM");
    private static final String FOUNDRY_LAVA_HEAD =
            "b6965e6a58684c277d18717cec959f2833a72dfa95661019dbcdf3dbf66b048";

    // ---- watering can ----
    private static int wateringMaxUses = 10;
    private static double wateringChance = 0.3;
    private static final String WATERING_CAN = "WATERING_CAN";
    private static final String USES_PREFIX = "Uses Left: ";
    private static final int MAX_SUGAR_GROW_HEIGHT = 5;

    @Override
    public void onInitialize() {
        net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.ALLOW_DAMAGE.register(
                (entity, source, damage) -> !(entity instanceof ServerPlayer p
                        && source.is(net.minecraft.world.damagesource.DamageTypes.FALL) && wearingHat(p)));
        loadSettings();
        Identifier heldTools = Identifier.fromNamespaceAndPath("slimefun", "fluffy_held_tools");
        UseBlockCallback.EVENT.addPhaseOrdering(heldTools, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(heldTools, FluffyMachinesMechanics::onHeldToolUse);
        FluffyMachinesTools.register();
        var scythePhase = Identifier.fromNamespaceAndPath("slimefun", "fluffy_scythe");
        UseBlockCallback.EVENT.addPhaseOrdering(scythePhase, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(scythePhase, FluffyMachinesMechanics::onScytheUse);
        UseBlockCallback.EVENT.register(FluffyMachinesMechanics::onUseBlock);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
                String heldId = SlimefunItems.idOf(player.getItemInHand(hand));
                if ("DOLLY".equals(heldId)) {
                    startDollyUse(serverPlayer);
                    return InteractionResult.FAIL;
                }
                if (WATERING_CAN.equals(heldId)) {
                    return wateringCan(serverPlayer, hand);
                }
                if (hand == InteractionHand.MAIN_HAND && isWrench(heldId)) {
                    startWrenchUse(serverPlayer, heldId);
                }
                if (FluffyMachinesPortableCharger.open(serverPlayer, hand)) {
                    return InteractionResult.FAIL;
                }
            }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.addPhaseOrdering(heldTools, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(heldTools, (player, level, hand, target, hit) -> {
            ItemStack can = player.getItemInHand(hand);
            if (!(player instanceof ServerPlayer serverPlayer) || !WATERING_CAN.equals(SlimefunItems.idOf(can))) {
                return InteractionResult.PASS;
            }
            if (target instanceof Player splashed && serverPlayer.canHarmPlayer(splashed)
                    && canWater(serverPlayer, hand) && waterUses(serverPlayer, can) > 0) {
                setCanUses(serverPlayer, can, 0);
                level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.BUCKET_EMPTY,
                        net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
                player.sendSystemMessage(Component.literal("Splash!").withStyle(ChatFormatting.AQUA));
                splashed.sendSystemMessage(Component.literal("You were splashed by ")
                        .append(player.getDisplayName()).append("!").withStyle(ChatFormatting.AQUA));
                splashed.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), player);
            }
            return InteractionResult.FAIL;
        });
        var minecartBehavior = DispenserBlock.DISPENSER_REGISTRY.getOrDefault(
                Items.MINECART, new DefaultDispenseItemBehavior());
        DispenserBlock.registerBehavior(Items.MINECART, (source, stack) ->
                "DOLLY".equals(SlimefunItems.idOf(stack)) ? stack : minecartBehavior.dispense(source, stack));
        ServerEntityEvents.ENTITY_LOAD.register(FluffyMachinesFireproofRune::onEntityLoad);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> FluffyMachinesFireproofRune.clear());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            FluffyMachinesCargoManipulator.forget(handler.player);
            DOLLY_COOLDOWN.remove(handler.player.getUUID());
            WRENCH_COOLDOWNS.remove(handler.player.getUUID());
        });
        // upstream wrenches trigger on left-click block too (any *_BLOCK action)
        net.fabricmc.fabric.api.event.player.AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (level.isClientSide() || !(level instanceof ServerLevel sl)
                    || !(player instanceof ServerPlayer sp) || hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            if (FluffyMachinesCargoManipulator.use(sp, sl, pos, true)) {
                return InteractionResult.SUCCESS;
            }
            String heldId = SlimefunItems.idOf(sp.getMainHandItem());
            updatePaxel(sp, heldId);
            if (isWrench(heldId)) {
                return wrench(sp, sl, pos, heldId, false);
            }
            return InteractionResult.PASS;
        });
        PlayerBlockBreakEvents.BEFORE.register(FluffyMachinesMechanics::onBeforeBreak);
        ServerTickEvents.END_SERVER_TICK.register(FluffyMachinesMechanics::onServerTick);
    }

    private static void loadSettings() {
        try (var input = FluffyMachinesMechanics.class.getResourceAsStream(
                "/slimefun/addons/fluffymachines.json")) {
            if (input == null) {
                return;
            }
            JsonObject root = com.google.gson.JsonParser.parseReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject settings = root.getAsJsonObject("fluffymachines_mechanics");
            if (settings == null) {
                return;
            }
            if (settings.has("warp_pad_max_distance")) {
                maxDistance = Math.max(0, settings.get("warp_pad_max_distance").getAsInt());
            }
            if (settings.has("crank_energy")) {
                crankEnergy = Math.max(0, settings.get("crank_energy").getAsInt());
            }
            if (settings.has("crank_capacity")) {
                crankCapacity = Math.max(0, settings.get("crank_capacity").getAsInt());
            }
            if (settings.has("barrel_overfill_drop")) {
                barrelOverfillDrop = Math.max(0, settings.get("barrel_overfill_drop").getAsInt());
            }
            if (settings.has("foundry_max_storage")) {
                foundryMaxStorage = Math.max(1, settings.get("foundry_max_storage").getAsInt());
            }
            if (settings.has("watering_can_max_uses")) {
                wateringMaxUses = Math.max(1, settings.get("watering_can_max_uses").getAsInt());
            }
            if (settings.has("watering_can_success_chance")) {
                wateringChance = Math.min(1.0,
                        Math.max(0.0, settings.get("watering_can_success_chance").getAsDouble()));
            }
            if (settings.has("barrel_capacities")) {
                for (var e : settings.getAsJsonObject("barrel_capacities").entrySet()) {
                    BARREL_CAPACITY.put(e.getKey(), Math.max(0, e.getValue().getAsInt()));
                }
            }
        } catch (java.io.IOException | IllegalStateException exception) {
            SlimefunMod.LOGGER.warn("Failed to load FluffyMachines mechanics settings.", exception);
        }
    }

    // ---------------- use-block dispatch ----------------

    private static final Map<UUID, Long> DOLLY_COOLDOWN = new HashMap<>();

    private enum DollyChest {
        EMPTY("Dolly: Empty", 0),
        SINGLE("Dolly: Carrying a single chest", 27),
        DOUBLE("Dolly: Carrying a double chest", 54);

        private final String lore;
        private final int size;

        DollyChest(String lore, int size) {
            this.lore = lore;
            this.size = size;
        }

        private static DollyChest read(ItemStack dolly) {
            for (Component line : dolly.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
                for (DollyChest value : values()) {
                    if (line.getString().equals(value.lore)) {
                        return value;
                    }
                }
            }
            int legacySize = dolly.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).size();
            return legacySize > 27 ? DOUBLE : legacySize > 0 ? SINGLE : EMPTY;
        }

        private void write(ItemStack dolly) {
            List<Component> loreLines = new ArrayList<>(
                    dolly.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            loreLines.removeIf(line -> line.getString().startsWith("Dolly: ")
                    || line.getString().equals("ID: <ID>"));
            loreLines.add(Component.literal(lore).withStyle(ChatFormatting.GRAY));
            dolly.set(DataComponents.LORE, new ItemLore(loreLines));
        }
    }

    private static boolean startDollyUse(ServerPlayer player) {
        if (player.isSpectator() || !usable(player, "DOLLY")) {
            return false;
        }
        long now = System.currentTimeMillis();
        Long last = DOLLY_COOLDOWN.get(player.getUUID());
        if (last != null && now - last < 500) {
            player.sendSystemMessage(Component.literal("Please wait before using the dolly again!")
                    .withStyle(ChatFormatting.RED));
            return false;
        }
        DOLLY_COOLDOWN.put(player.getUUID(), now);
        return true;
    }

    private static InteractionResult dolly(ServerPlayer player, ServerLevel level, InteractionHand hand,
            BlockHitResult hit) {
        if (!startDollyUse(player)) {
            return InteractionResult.FAIL;
        }
        ItemStack dolly = player.getItemInHand(hand);
        DollyChest carried = DollyChest.read(dolly);
        BlockPos pos = hit.getBlockPos();
        var state = level.getBlockState(pos);
        if (SlimefunBlocks.idAt(level, pos) != null || !canMoveChest(player, level, pos)) {
            return InteractionResult.FAIL;
        }
        if (state.is(Blocks.CHEST)) {
            if (carried != DollyChest.EMPTY) {
                player.sendSystemMessage(Component.literal("This dolly is already carrying a chest!")
                        .withStyle(ChatFormatting.RED));
                return InteractionResult.FAIL;
            }
            DollyChest pickedUp = state.getValue(ChestBlock.TYPE) == ChestType.SINGLE
                    ? DollyChest.SINGLE : DollyChest.DOUBLE;
            BlockPos other = pickedUp == DollyChest.DOUBLE
                    ? ChestBlock.getConnectedBlockPos(pos, state) : null;
            if (other != null && (!canMoveChest(player, level, other) || SlimefunBlocks.idAt(level, other) != null)) {
                return InteractionResult.FAIL;
            }
            Container chest = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, state, level, pos, true);
            if (chest == null || chest.getContainerSize() != pickedUp.size) {
                return InteractionResult.FAIL;
            }
            List<ItemStack> items = new ArrayList<>(pickedUp.size);
            for (int i = 0; i < pickedUp.size; i++) {
                items.add(chest.getItem(i).copy());
            }
            chest.clearContent();
            level.removeBlock(pos, false);
            if (other != null) {
                level.removeBlock(other, false);
            }
            dolly.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
            pickedUp.write(dolly);
            player.getInventory().setChanged();
            player.sendSystemMessage(Component.literal("You have picked up this chest").withStyle(ChatFormatting.GREEN));
            return InteractionResult.SUCCESS;
        }
        if (carried == DollyChest.EMPTY) {
            return InteractionResult.FAIL;
        }

        BlockPos target = pos.relative(hit.getDirection());
        Direction facing = player.getDirection().getOpposite();
        BlockPos other = carried == DollyChest.DOUBLE ? target.relative(facing.getCounterClockWise()) : null;
        if (!canPlaceChest(player, level, target) || (other != null && !canPlaceChest(player, level, other))) {
            player.sendSystemMessage(Component.literal("You can't fit your chest there!").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }
        var chestState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing);
        var first = other == null ? chestState : chestState.setValue(ChestBlock.TYPE, ChestType.RIGHT);
        if (!level.setBlock(target, first, Block.UPDATE_ALL)) {
            return InteractionResult.FAIL;
        }
        if (other != null && !level.setBlock(other, chestState.setValue(ChestBlock.TYPE, ChestType.LEFT), Block.UPDATE_ALL)) {
            level.removeBlock(target, false);
            return InteractionResult.FAIL;
        }
        Container chest = ChestBlock.getContainer((ChestBlock) Blocks.CHEST,
                level.getBlockState(target), level, target, true);
        if (chest == null || chest.getContainerSize() != carried.size) {
            level.removeBlock(target, false);
            if (other != null) {
                level.removeBlock(other, false);
            }
            return InteractionResult.FAIL;
        }
        var items = NonNullList.withSize(carried.size, ItemStack.EMPTY);
        dolly.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        for (int i = 0; i < carried.size; i++) {
            chest.setItem(i, items.get(i));
        }
        chest.setChanged();
        dolly.remove(DataComponents.CONTAINER);
        DollyChest.EMPTY.write(dolly);
        player.getInventory().setChanged();
        player.sendSystemMessage(Component.literal("Chest has been placed").withStyle(ChatFormatting.GREEN));
        return InteractionResult.SUCCESS;
    }

    private static boolean canMoveChest(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.mayInteract(player, pos)
                && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer());
    }

    private static boolean canPlaceChest(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return canMoveChest(player, level, pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.getBlockState(pos).isAir() && SlimefunBlocks.idAt(level, pos) == null;
    }

    private static final Map<UUID, Map<String, Long>> WRENCH_COOLDOWNS = new HashMap<>();

    private static boolean isWrench(String id) {
        return id != null && id.endsWith("FLUFFY_WRENCH");
    }

    private static boolean startWrenchUse(ServerPlayer player, String wrenchId) {
        long now = System.currentTimeMillis();
        var cooldowns = WRENCH_COOLDOWNS.computeIfAbsent(player.getUUID(), ignored -> new HashMap<>());
        Long last = cooldowns.get(wrenchId);
        if (last != null && now - last < 250) {
            return false;
        }
        cooldowns.put(wrenchId, now);
        return true;
    }

    private static InteractionResult wrench(ServerPlayer player, ServerLevel level,
            BlockPos pos, String wrenchId, boolean rightClick) {
        if (!startWrenchUse(player, wrenchId)) {
            return InteractionResult.FAIL;
        }
        if (wrenchId.equals(SlimefunItems.idOf(player.getOffhandItem())) || player.isSpectator()
                || !usable(player, wrenchId) || !level.mayInteract(player, pos)) {
            return rightClick ? InteractionResult.FAIL : InteractionResult.PASS;
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !wrenchable(id)) {
            return InteractionResult.FAIL;
        }
        ItemStack wrench = player.getMainHandItem();
        boolean electric = "CARBONADO_FLUFFY_WRENCH".equals(wrenchId);
        if (electric && ItemCharge.getCharge(wrench) < 1) {
            return InteractionResult.FAIL;
        }
        var state = level.getBlockState(pos);
        if (state.isAir()) {
            return InteractionResult.FAIL;
        }
        Tool previousTool = wrench.get(DataComponents.TOOL);
        var carrier = HolderSet.direct(state.getBlock().builtInRegistryHolder());
        wrench.set(DataComponents.TOOL, new Tool(List.of(Tool.Rule.minesAndDrops(carrier, 1)), 1, 0, true));
        try {
            if (!player.gameMode.destroyBlock(pos) || level.getBlockState(pos) == state) {
                return InteractionResult.FAIL;
            }
        } finally {
            wrench.set(DataComponents.TOOL, previousTool);
        }
        if (electric) {
            ItemCharge.addCharge(wrench, -1);
            player.getInventory().setChanged();
        } else {
            wrench.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        return InteractionResult.SUCCESS;
    }

    private static boolean wrenchable(String id) {
        if (id.startsWith("CARGO_NODE") || id.equals("CARGO_MANAGER") || id.equals("TRASH_CAN_BLOCK")
                || id.equals("ENERGY_CONNECTOR")) {
            return true;
        }
        return com.slimefun.fabric.electric.Electric.machine(id) != null
                || com.slimefun.fabric.electric.Electric.generator(id) != null
                || com.slimefun.fabric.electric.Electric.capacitorCapacity(id) != null;
    }

    private static InteractionResult onHeldToolUse(
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)
                || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        String heldId = SlimefunItems.idOf(serverPlayer.getItemInHand(hand));
        if ("DOLLY".equals(heldId)) {
            return dolly(serverPlayer, serverLevel, hand, hit);
        }
        if (WATERING_CAN.equals(heldId)) {
            return wateringCan(serverPlayer, hand);
        }
        if (isWrench(heldId)) {
            return hand == InteractionHand.MAIN_HAND
                    ? wrench(serverPlayer, serverLevel, hit.getBlockPos(), heldId, true)
                    : InteractionResult.FAIL;
        }
        if ("ACB_UPGRADE_CARD".equals(heldId)) {
            if (hand == InteractionHand.MAIN_HAND && usable(serverPlayer, "ACB_UPGRADE_CARD")) {
                com.slimefun.fabric.electric.FluffyElectric.upgradeChargingBench(
                        serverPlayer, hit.getBlockPos(), serverPlayer.getItemInHand(hand));
            }
            return InteractionResult.FAIL;
        }
        if (FluffyMachinesPortableCharger.open(serverPlayer, hand)
                || (hand == InteractionHand.MAIN_HAND
                        && FluffyMachinesCargoManipulator.use(serverPlayer, serverLevel, hit.getBlockPos(), false))) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult onScytheUse(
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level,
            net.minecraft.world.InteractionHand hand,
            BlockHitResult hit) {
        if (player instanceof ServerPlayer serverPlayer && hand == net.minecraft.world.InteractionHand.MAIN_HAND
                && "SCYTHE".equals(SlimefunItems.idOf(serverPlayer.getMainHandItem()))
                && usable(serverPlayer, "SCYTHE")) {
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }
    private static InteractionResult onUseBlock(
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.level.Level level,
            InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                || !(player instanceof ServerPlayer serverPlayer)
                || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        String heldId = SlimefunItems.idOf(serverPlayer.getMainHandItem());
        if ("UPGRADED_LUMBER_AXE".equals(heldId) && usable(serverPlayer, heldId)) {
            FluffyMachinesTools.stripLogs(serverLevel, serverPlayer, hit.getBlockPos());
        }
        // Smart Factory (upstream): sneak+click with a supported resource selects it
        // as the target recipe (upstream stores it in the GUI recipe slot).
        {
            BlockPos sfPos = hit.getBlockPos();
            if ("SMART_FACTORY".equals(SlimefunBlocks.idAt(level, sfPos)) && serverPlayer.isShiftKeyDown()) {
                String key = posKey(serverLevel, sfPos);
                CompoundTag sfState = SlimefunStorage.get(serverLevel.getServer()).machineState(key);
                var r = com.slimefun.fabric.electric.MachineSpecials.smartFactorySelect(serverPlayer, key, sfState);
                if (r != InteractionResult.PASS) {
                    return r;
                }
            }
        }
        // Exp Dispenser (upstream multiblock): grindstone on top of a dispenser;
        // click the grindstone to convert every xp bottle in the dispenser and the
        // fluffy barrel it faces into player experience (7 xp per bottle).
        BlockPos clicked = hit.getBlockPos();
        if (serverLevel.getBlockState(clicked).is(Blocks.GRINDSTONE)) {
            InteractionResult r = expDispenser(serverPlayer, serverLevel, clicked);
            if (r != InteractionResult.PASS) {
                return r;
            }
        }
        BlockPos pos = hit.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);

        // Crank generator: click the lever sitting on a Generator Core.
        if (id == null && level.getBlockState(pos).is(Blocks.LEVER)
                && "GENERATOR_CORE".equals(SlimefunBlocks.idAt(level, pos.below()))) {
            return crank(serverPlayer, serverLevel, pos.below());
        }
        if (id == null) {
            return InteractionResult.PASS;
        }
            if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return InteractionResult.PASS;
            }

        if (FluffyMachinesElevator.ID.equals(id)) {
            FluffyMachinesElevator.edit(serverPlayer, pos);
            return InteractionResult.SUCCESS;
        }
        if ("WARP_PAD".equals(id)) {
            return warpPadInteract(serverPlayer, level, pos);
        }
        if ("GENERATOR_CORE".equals(id)) {
            // Port convenience: the core itself is clickable too (upstream
            // only accepts the lever — a placed port core IS the machine).
            return crank(serverPlayer, serverLevel, pos);
        }
        if (BARREL_CAPACITY.containsKey(id)) {
            return barrelInteract(serverPlayer, serverLevel, pos, id);
        }
        if ("SUPERHEATED_FURNACE".equals(id)) {
            return foundryInteract(serverPlayer, serverLevel, pos);
        }
        if (isEnderNode(id)) {
            return enderNodeInfo(serverPlayer, serverLevel, pos, id);
        }
        return InteractionResult.PASS;
    }

    static boolean usable(ServerPlayer player, String sfId) {
        return Addons.isEnabled("fluffymachines")
                && !SlimefunItems.disabledFor(player.level().getServer(), sfId)
                && Researches.isUnlocked(player, sfId);
    }

    private static void updatePaxel(ServerPlayer player, String heldId) {
        if (!"PAXEL".equals(heldId)) {
            return;
        }
        var stack = player.getMainHandItem();
        if (usable(player, heldId)) {
            FluffyMachinesTools.configurePaxel(stack);
        } else {
            stack.set(DataComponents.TOOL, stack.getItem().components().get(DataComponents.TOOL));
        }
    }

    // ---------------- warp pads (existing) ----------------

    private static InteractionResult warpPadInteract(
            ServerPlayer serverPlayer, net.minecraft.world.level.Level level, BlockPos pad) {
        var held = serverPlayer.getMainHandItem();
        if (!"WARP_PAD_CONFIGURATOR".equals(SlimefunItems.idOf(held))) {
            serverPlayer.sendSystemMessage(Component.literal(
                    "Configure this Warp Pad using a Warp Pad Configurator"));
            return InteractionResult.FAIL;
        }

        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String padKey = posKey(level, pad);
        CompoundTag padState = storage.machineState(padKey);
        String dimension = level.dimension().identifier().toString();

        if (serverPlayer.isShiftKeyDown()) {
            writeDestination(held, dimension, pad);
            padState.putString("warp_pad_type", "destination");
            storage.touchMachines();
            updateWarpPadHologram((ServerLevel) level, padKey);
            serverPlayer.sendSystemMessage(Component.literal(
                    "Warp Pad set as destination and saved to this configurator."));
            return InteractionResult.FAIL;
        }

        Destination destination = readDestination(held);
        if (destination == null || !dimension.equals(destination.dimension())) {
            serverPlayer.sendSystemMessage(Component.literal(
                    "Sneak and right-click a Warp Pad in this dimension to set its destination first."));
            return InteractionResult.FAIL;
        }

        BlockPos destinationPos = destination.pos();
        if (Math.abs((long) destinationPos.getX() - pad.getX()) > maxDistance
                || Math.abs((long) destinationPos.getZ() - pad.getZ()) > maxDistance) {
            serverPlayer.sendSystemMessage(Component.literal(
                    "Warp Pads must be within " + maxDistance + " blocks on X and Z."));
            return InteractionResult.FAIL;
        }

        padState.putString("warp_pad_type", "origin");
        padState.putString("warp_pad_dimension", dimension);
        padState.putInt("warp_pad_x", destinationPos.getX());
        padState.putInt("warp_pad_y", destinationPos.getY());
        padState.putInt("warp_pad_z", destinationPos.getZ());
        storage.touchMachines();
        updateWarpPadHologram((ServerLevel) level, padKey);
        serverPlayer.sendSystemMessage(Component.literal(
                "Warp Pad set as origin and linked to the configurator's destination."));
        return InteractionResult.FAIL;
    }

    private static void updateWarpPadHologram(ServerLevel level, String key) {
        String type = SlimefunStorage.get(level.getServer()).machineState(key)
                .getStringOr("warp_pad_type", "");
        Component text = switch (type) {
            case "destination" -> Component.literal("Destination");
            case "origin" -> Component.literal("Origin");
            default -> Component.literal("X");
        };
        Holograms.setText(level, Electric.blockPos(key), key, text.copy().withStyle(
                type.isEmpty() ? net.minecraft.ChatFormatting.DARK_RED : net.minecraft.ChatFormatting.GREEN,
                net.minecraft.ChatFormatting.BOLD));
    }

    private record Destination(String dimension, BlockPos pos) {}

    private static Destination readDestination(ItemStack stack) {
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (!text.startsWith(DESTINATION_PREFIX)) {
                continue;
            }
            String[] values = text.substring(DESTINATION_PREFIX.length()).split(";", 4);
            if (values.length != 4) {
                return null;
            }
            try {
                return new Destination(values[0], new BlockPos(
                        Integer.parseInt(values[1]), Integer.parseInt(values[2]),
                        Integer.parseInt(values[3])));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static void writeDestination(ItemStack stack, String dimension, BlockPos pos) {
        List<Component> lines = new ArrayList<>(
                stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lines.removeIf(line -> line.getString().startsWith(DESTINATION_PREFIX));
        lines.add(Component.literal(DESTINATION_PREFIX + dimension + ";" + pos.getX()
                + ";" + pos.getY() + ";" + pos.getZ()));
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    // ---------------- barrels ----------------

    private static final int EXP_PER_BOTTLE = 7; // upstream ExpDispenser

    private static InteractionResult expDispenser(
            ServerPlayer player, ServerLevel level, BlockPos grindstone) {
        BlockPos dispPos = grindstone.below();
        var dispState = level.getBlockState(dispPos);
        if (!dispState.is(Blocks.DISPENSER)) {
            return InteractionResult.PASS;
        }
        int experience = 0;
        boolean touched = false;
        if (level.getBlockEntity(dispPos) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity disp) {
            for (int i = 0; i < disp.getContainerSize(); i++) {
                ItemStack st = disp.getItem(i);
                if (!st.isEmpty() && st.is(Items.EXPERIENCE_BOTTLE)) {
                    experience += EXP_PER_BOTTLE * st.getCount();
                    disp.setItem(i, ItemStack.EMPTY);
                    touched = true;
                }
            }
            if (touched) {
                disp.setChanged();
            }
        }
        // the barrel the dispenser faces (upstream)
        var facing = dispState.getValue(net.minecraft.world.level.block.DispenserBlock.FACING);
        BlockPos barrelPos = dispPos.relative(facing);
        String barrelId = SlimefunBlocks.idAt(level, barrelPos);
        if (isBarrel(barrelId)) {
            SlimefunStorage storage = SlimefunStorage.get(level.getServer());
            String key = posKey(level, barrelPos);
            CompoundTag state = storage.machineState(key);
            ItemStack template = Electric.decodeStack(state.getCompoundOrEmpty("item"));
            int stored = state.getIntOr("stored", 0);
            int bottles = 0;
            if (template.is(Items.EXPERIENCE_BOTTLE) && stored > 0) {
                bottles += stored;
                setBarrelStored(state, template, 0);
            }
            for (String side : List.of("in", "out")) {
                for (int i = 0; i < BARREL_BUFFER_SIZE; i++) {
                    ItemStack stack = barrelSlot(state, side, i);
                    if (stack.is(Items.EXPERIENCE_BOTTLE)) {
                        bottles += stack.getCount();
                        setBarrelSlot(state, side, i, ItemStack.EMPTY);
                    }
                }
            }
            if (bottles > 0) {
                experience += bottles * EXP_PER_BOTTLE;
                storage.touchMachines();
                updateBarrelDisplay(level, barrelPos, key, state, barrelCapacity(barrelId, state));
            }
        }
        if (experience == 0) {
            player.sendSystemMessage(Component.literal("There were no experience bottles in the dispenser!"));
            return InteractionResult.FAIL;
        }
        player.giveExperiencePoints(experience);
        player.sendSystemMessage(Component.literal("+" + experience + " XP"));
        return InteractionResult.SUCCESS;
    }

    private static final int BARREL_MENU_SIZE = 45;
    private static final int BARREL_INPUT = 19;
    private static final int BARREL_OUTPUT = 24;
    public static final int BARREL_BUFFER_SIZE = 2;

    public static boolean isBarrel(String id) {
        return BARREL_CAPACITY.containsKey(id) && Addons.isEnabled("fluffymachines");
    }

    private static int barrelCapacity(String id, CompoundTag state) {
        int max = BARREL_CAPACITY.get(id);
        return "MINI_FLUFFY_BARREL".equals(id) ? state.getIntOr("barrel_size", max) : max;
    }

    private static InteractionResult barrelInteract(
            ServerPlayer player, ServerLevel level, BlockPos pos, String id) {
        if (player.isSpectator() || !usable(player, id)) {
            return InteractionResult.FAIL;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = posKey(level, pos);
        CompoundTag state = storage.machineState(key);
        updateBarrelDisplay(level, pos, key, state, barrelCapacity(id, state));
        player.openMenu(new SimpleMenuProvider(
                (sync, inventory, viewer) -> new BarrelMenu(sync, inventory, level, pos, id, storage, key, state),
                SlimefunItems.get(id).name()));
        return InteractionResult.SUCCESS;
    }

    private static ItemStack barrelSlot(CompoundTag state, String side, int i) {
        return Electric.decodeStack(state.getListOrEmpty(side).getCompoundOrEmpty(i));
    }

    private static void setBarrelSlot(CompoundTag state, String side, int i, ItemStack stack) {
        var slots = state.getListOrEmpty(side);
        Electric.writeSlot(slots, i, stack);
        state.put(side, slots);
    }

    private static void setBarrelStored(CompoundTag state, ItemStack template, int count) {
        state.putInt("stored", count);
        if (count == 0) {
            state.remove("item");
        } else {
            state.put("item", Electric.encodeStack(template.copyWithCount(1)));
        }
    }

    private static void tickBarrels(MinecraftServer server) {
        if (!Addons.isEnabled("fluffymachines")) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        for (String id : BARREL_CAPACITY.keySet()) {
            if (SlimefunItems.disabledFor(server, id)) {
                continue;
            }
            for (String key : storage.keysWithId(id)) {
                CompoundTag state = storage.machineStateOrNull(key);
                if (state == null || (state.getIntOr("stored", 0) == 0
                        && barrelSlot(state, "in", 0).isEmpty() && barrelSlot(state, "in", 1).isEmpty())) {
                    continue;
                }
                ServerLevel level = levelFor(server, key);
                BlockPos pos = Electric.blockPos(key);
                if (level != null && level.isLoaded(pos) && Electric.physicallyPresent(level, pos, id)) {
                    tickBarrel(storage, level, pos, key, id, state);
                }
            }
        }
    }

    private static void tickBarrel(SlimefunStorage storage, ServerLevel level, BlockPos pos,
            String key, String id, CompoundTag state) {
        int capacity = barrelCapacity(id, state);
        int before = state.getIntOr("stored", 0);
        int stored = before;
        ItemStack template = Electric.decodeStack(state.getCompoundOrEmpty("item"));
        boolean changed = false;

        for (int i = 0; i < BARREL_BUFFER_SIZE; i++) {
            ItemStack input = barrelSlot(state, "in", i);
            if (input.isEmpty() || (stored > 0 && !ItemStack.isSameItemSameComponents(template, input))) {
                continue;
            }
            int moved = Math.min(input.getCount(), Math.max(0, capacity - stored));
            if (moved > 0) {
                if (stored == 0) {
                    template = input.copyWithCount(1);
                }
                stored += moved;
                input.shrink(moved);
                setBarrelSlot(state, "in", i, input);
                changed = true;
            } else if (state.getBooleanOr("barrel_trash", false)) {
                setBarrelSlot(state, "in", i, ItemStack.EMPTY);
                changed = true;
            }
        }

        for (int i = 0; i < BARREL_BUFFER_SIZE && stored > 0 && !template.isEmpty(); i++) {
            int count = Math.min(stored, template.getMaxStackSize());
            var staged = new CompoundTag();
            staged.put("out", state.getListOrEmpty("out").copy());
            if (!Electric.insertIntoMachineList(staged, "out", template.copyWithCount(count),
                    BARREL_BUFFER_SIZE).isEmpty()) {
                break;
            }
            state.put("out", staged.getListOrEmpty("out"));
            stored -= count;
            changed = true;
        }

        if (changed) {
            setBarrelStored(state, template, stored);
            storage.touchMachines();
            if (before != stored) {
                updateBarrelDisplay(level, pos, key, state, capacity);
            }
        }
    }

    private static final class BarrelMenu extends AbstractContainerMenu {
        private final SimpleContainer contents = new SimpleContainer(BARREL_MENU_SIZE);
        private final ServerLevel level;
        private final BlockPos pos;
        private final String id;
        private final SlimefunStorage storage;
        private final String key;
        private final CompoundTag state;

        BarrelMenu(int sync, Inventory inventory, ServerLevel level, BlockPos pos, String id,
                SlimefunStorage storage, String key, CompoundTag state) {
            super(MenuType.GENERIC_9x5, sync);
            this.level = level;
            this.pos = pos;
            this.id = id;
            this.storage = storage;
            this.key = key;
            this.state = state;
            for (int i = 0; i < BARREL_MENU_SIZE; i++) {
                int slot = i;
                addSlot(new Slot(contents, i, 0, 0) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return isInput(slot);
                    }

                    @Override
                    public boolean mayPickup(Player player) {
                        return isInput(slot) || isOutput(slot);
                    }
                });
            }
            for (int i = 9; i < 36; i++) {
                addSlot(new Slot(inventory, i, 0, 0));
            }
            for (int i = 0; i < 9; i++) {
                addSlot(new Slot(inventory, i, 0, 0));
            }
            fillBorder(Items.STAINED_GLASS_PANE.gray(), 0, 1, 2, 3, 4, 5, 6, 7, 8, 13, 38, 39, 40, 41, 42);
            fillBorder(Items.STAINED_GLASS_PANE.cyan(), 9, 10, 11, 12, 18, 21, 27, 28, 29, 30);
            fillBorder(Items.STAINED_GLASS_PANE.orange(), 14, 15, 16, 17, 23, 26, 32, 33, 34, 35);
            contents.setItem(43, icon(new ItemStack(Items.STAINED_GLASS_PANE.lime()), "Insert All",
                    "Click to insert all compatible items"));
            contents.setItem(44, icon(new ItemStack(Items.STAINED_GLASS_PANE.red()), "Extract All",
                    "Left click to extract all", "Right click to extract 1 item"));
            refresh();
        }

        private static boolean isInput(int slot) {
            return slot >= BARREL_INPUT && slot < BARREL_INPUT + BARREL_BUFFER_SIZE;
        }

        private static boolean isOutput(int slot) {
            return slot >= BARREL_OUTPUT && slot < BARREL_OUTPUT + BARREL_BUFFER_SIZE;
        }

        private static ItemStack icon(ItemStack item, String name, String... lore) {
            item.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            if (lore.length > 0) {
                item.set(DataComponents.LORE, new ItemLore(java.util.Arrays.stream(lore)
                        .<Component>map(Component::literal).toList()));
            }
            return item;
        }

        private void fillBorder(Item item, int... slots) {
            for (int slot : slots) {
                contents.setItem(slot, icon(new ItemStack(item), " "));
            }
        }

        private void refresh() {
            for (int i = 0; i < BARREL_BUFFER_SIZE; i++) {
                contents.setItem(BARREL_INPUT + i, barrelSlot(state, "in", i));
                contents.setItem(BARREL_OUTPUT + i, barrelSlot(state, "out", i));
            }
            int stored = state.getIntOr("stored", 0);
            int capacity = barrelCapacity(id, state);
            ItemStack template = Electric.decodeStack(state.getCompoundOrEmpty("item"));
            double pct = capacity > 0 ? (double) stored / capacity * 100 : 0;
            double stacks = template.isEmpty() ? 0 : (double) stored / template.getMaxStackSize();
            contents.setItem(22, icon(new ItemStack(Items.STAINED_GLASS_PANE.lime()),
                    "Items Stored: " + stored + " / " + capacity,
                    String.format(java.util.Locale.ROOT, "%.4f Stacks | %.4f%%", stacks, pct)));
            contents.setItem(31, stored == 0 || template.isEmpty()
                    ? icon(new ItemStack(Items.BARRIER), "Empty") : template);
            boolean holo = state.getBooleanOr("barrel_hologram", true);
            boolean trash = state.getBooleanOr("barrel_trash", false);
            contents.setItem(36, icon(new ItemStack(Items.QUARTZ_SLAB), "Toggle Hologram (" + (holo ? "On" : "Off") + ")"));
            contents.setItem(37, icon(SlimefunItems.stack("TRASH_CAN_BLOCK"),
                    "Toggle Overfill Trash (" + (trash ? "On" : "Off") + ")", "Turn on to delete unstorable items"));
            if ("MINI_FLUFFY_BARREL".equals(id)) {
                contents.setItem(13, icon(new ItemStack(Items.STAINED_GLASS_PANE.yellow()), "Change barrel size",
                        "Current size: " + capacity, "Size limit: " + BARREL_CAPACITY.get(id)));
            }
        }

        private boolean barrelPresent() {
            return storage.machineStateOrNull(key) == state && level.isLoaded(pos)
                    && id.equals(SlimefunBlocks.idAt(level, pos)) && Electric.physicallyPresent(level, pos, id);
        }

        @Override
        public boolean stillValid(Player player) {
            return player instanceof ServerPlayer sp && !sp.isSpectator() && player.level() == level
                    && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) <= 64
                    && barrelPresent() && usable(sp, id);
        }

        @Override
        public void broadcastChanges() {
            refresh();
            super.broadcastChanges();
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            if (!stillValid(player)) {
                return;
            }
            if ((input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)
                    && (slot == 36 || slot == 37 || slot == 43 || slot == 44
                    || (slot == 13 && "MINI_FLUFFY_BARREL".equals(id)))) {
                control((ServerPlayer) player, slot, button);
                return;
            }
            refresh();
            super.clicked(slot, button, input, player);
            boolean changed = false;
            for (int i = 0; i < BARREL_BUFFER_SIZE; i++) {
                changed |= saveSlot("in", i, BARREL_INPUT);
                changed |= saveSlot("out", i, BARREL_OUTPUT);
            }
            if (changed) {
                storage.touchMachines();
            }
        }

        private boolean saveSlot(String side, int i, int offset) {
            ItemStack stack = contents.getItem(offset + i);
            if (ItemStack.matches(stack, barrelSlot(state, side, i))) {
                return false;
            }
            setBarrelSlot(state, side, i, stack);
            return true;
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            if (index < 0 || index >= slots.size()) {
                return ItemStack.EMPTY;
            }
            Slot slot = getSlot(index);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack original = stack.copy();
            if (index < BARREL_MENU_SIZE) {
                if ((!isInput(index) && !isOutput(index))
                        || !moveItemStackTo(stack, BARREL_MENU_SIZE, slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, BARREL_INPUT, BARREL_INPUT + BARREL_BUFFER_SIZE, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            return original;
        }

        private void control(ServerPlayer player, int slot, int button) {
            int capacity = barrelCapacity(id, state);
            if (slot == 13) {
                resize(player);
                return;
            }
            switch (slot) {
                case 36 -> state.putBoolean("barrel_hologram", !state.getBooleanOr("barrel_hologram", true));
                case 37 -> state.putBoolean("barrel_trash", !state.getBooleanOr("barrel_trash", false));
                case 43 -> insertAll(player, capacity);
                case 44 -> extract(player, button == 1);
                default -> { return; }
            }
            storage.touchMachines();
            updateBarrelDisplay(level, pos, key, state, capacity);
            broadcastChanges();
        }

        private void resize(ServerPlayer player) {
            player.closeContainer();
            int max = BARREL_CAPACITY.get(id);
            player.sendSystemMessage(Component.literal("Type the new size of the barrel. Max size: " + max));
            ChatInput.await(player, message -> {
                if (!barrelPresent() || !usable(player, id)) {
                    return;
                }
                int size;
                try {
                    size = Integer.parseInt(message.replaceAll("[^0-9]", ""));
                } catch (NumberFormatException ignored) {
                    size = 0;
                }
                if (size < 1 || size > max || size < state.getIntOr("stored", 0)) {
                    player.sendSystemMessage(Component.literal("Choose a size between 1 and " + max
                            + " that can hold the stored items."));
                    return;
                }
                state.putInt("barrel_size", size);
                storage.touchMachines();
                updateBarrelDisplay(level, pos, key, state, size);
            });
        }

        private void insertAll(ServerPlayer player, int capacity) {
            ItemStack template = Electric.decodeStack(state.getCompoundOrEmpty("item"));
            if (template.isEmpty()) {
                return;
            }
            int stored = state.getIntOr("stored", 0);
            Inventory inventory = player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (ItemStack.isSameItemSameComponents(template, stack) && stack.getCount() <= capacity - stored) {
                    stored += stack.getCount();
                    inventory.setItem(i, ItemStack.EMPTY);
                }
            }
            setBarrelStored(state, template, stored);
        }

        private void extract(ServerPlayer player, boolean single) {
            ItemStack template = Electric.decodeStack(state.getCompoundOrEmpty("item"));
            int stored = state.getIntOr("stored", 0);
            if (single) {
                if (stored > 0 && !template.isEmpty()) {
                    giveOrDrop(player, template.copyWithCount(1));
                    setBarrelStored(state, template, stored - 1);
                    return;
                }
                for (int i = 0; i < BARREL_BUFFER_SIZE; i++) {
                    ItemStack stack = barrelSlot(state, "out", i);
                    if (!stack.isEmpty()) {
                        giveOrDrop(player, stack.split(1));
                        setBarrelSlot(state, "out", i, stack);
                        return;
                    }
                }
                player.sendSystemMessage(Component.literal("This barrel is empty."));
                return;
            }
            Inventory inventory = player.getInventory();
            for (int i = 0; i < 36 && stored > 0 && !template.isEmpty(); i++) {
                if (inventory.getItem(i).isEmpty()) {
                    int amount = Math.min(stored, template.getMaxStackSize());
                    inventory.setItem(i, template.copyWithCount(amount));
                    stored -= amount;
                }
            }
            setBarrelStored(state, template, stored);
            if (stored == 0) {
                for (int i = 0; i < BARREL_BUFFER_SIZE; i++) {
                    ItemStack stack = barrelSlot(state, "out", i);
                    if (!stack.isEmpty()) {
                        int free = inventory.getFreeSlot();
                        if (free < 0) {
                            break;
                        }
                        inventory.setItem(free, stack);
                        setBarrelSlot(state, "out", i, ItemStack.EMPTY);
                    }
                }
            }
        }
    }

    /** Upstream DoubleHologramOwner: "Item Name" over "x<count> (pct%)". */
    private static void updateBarrelDisplay(
            ServerLevel level, BlockPos pos, String key, CompoundTag state, int capacity) {
        if (!state.getBooleanOr("barrel_hologram", true)) {
            Holograms.clear(level, state);
            return;
        }
        int stored = state.getIntOr("stored", 0);
        ItemStack template = Electric.decodeStack(state.getCompoundOrEmpty("item"));
        Component text;
        if (stored <= 0 || template.isEmpty()) {
            text = Component.literal("Empty").withStyle(ChatFormatting.RED);
        } else {
            double pct = capacity > 0 ? (double) stored / capacity * 100.0 : 0.0;
            text = Component.literal(template.getHoverName().getString()
                    + "\nx" + stored + " (" + String.format(java.util.Locale.ROOT, "%.1f", pct) + "%)");
        }
        Holograms.setText(level, pos, key, text);
    }

    /** Drops the barrel's stored contents (upstream BlockBreakHandler). */
    private static void dropBarrelContents(
            ServerLevel level, BlockPos pos, CompoundTag state) {
        for (String side : List.of("in", "out")) {
            for (int i = 0; i < BARREL_BUFFER_SIZE; i++) {
                ItemStack stack = barrelSlot(state, side, i);
                if (!stack.isEmpty()) {
                    net.minecraft.world.level.block.Block.popResource(level, pos, stack);
                }
            }
            state.remove(side);
        }
        int stored = state.getIntOr("stored", 0);
        if (stored <= 0) {
            return;
        }
        ItemStack template = Electric.decodeStack(state.getCompoundOrEmpty("item"));
        if (template.isEmpty()) {
            return;
        }
        int stackSize = template.getMaxStackSize();
        int toDrop = Math.min(stored, barrelOverfillDrop);
        while (toDrop >= stackSize) {
            net.minecraft.world.level.block.Block.popResource(
                    level, pos, template.copyWithCount(stackSize));
            toDrop -= stackSize;
        }
        if (toDrop > 0) {
            net.minecraft.world.level.block.Block.popResource(
                    level, pos, template.copyWithCount(toDrop));
        }
    }

    private static void giveOrDrop(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!player.getInventory().add(stack) && !stack.isEmpty()) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    // ---------------- crank generator ----------------

    /**
     * Upstream CrankGenerator.onInteract: the lever above a GeneratorCore
     * adds RATE (16 J) into the core (capacity 64 J). The buffered charge
     * drains into EnergyNet capacitors on each Slimefun tick.
     */
    private static InteractionResult crank(ServerPlayer player, ServerLevel level, BlockPos corePos) {
        if (!usable(player, "CRANK_GENERATOR")) {
            return InteractionResult.FAIL;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String coreKey = posKey(level, corePos);
        long buffered = storage.charge(coreKey);
        if (buffered >= crankCapacity) {
            player.sendSystemMessage(Component.literal("The generator core is fully wound."));
            return InteractionResult.FAIL;
        }
        storage.setCharge(coreKey, Math.min(crankCapacity, buffered + crankEnergy));
        level.playSound(null, corePos,
                net.minecraft.sounds.SoundEvents.PISTON_EXTEND,
                net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 0.5F);
        return InteractionResult.FAIL;
    }

    // ---------------- foundry ----------------

    private static InteractionResult foundryInteract(
            ServerPlayer player, ServerLevel level, BlockPos pos) {
        // Upstream: MultiBlockMachine verifies the structure before onInteract.
        if (!checkFoundryStructure(level, pos)) {
            return InteractionResult.PASS;
        }
        if (!usable(player, "SUPERHEATED_FURNACE")) {
            return InteractionResult.FAIL;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = posKey(level, pos);
        CompoundTag state = storage.machineState(key);
        ItemStack held = player.getMainHandItem();

        if (!state.getBooleanOr("foundry_accessible", false)) {
            state.putBoolean("foundry_accessible", true);
            storage.touchMachines();
            player.sendSystemMessage(Component.literal(
                    "Foundry has been registered. Right click the furnace with a lava bucket to heat."));
            return InteractionResult.FAIL;
        }
        if (!state.getBooleanOr("foundry_ignited", false)) {
            if (held.is(Items.LAVA_BUCKET)) {
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                        new ItemStack(Items.BUCKET));
                spawnLavaStand(level, pos, state);
                state.putBoolean("foundry_ignited", true);
                storage.touchMachines();
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BUCKET_EMPTY_LAVA,
                        net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
            } else {
                player.sendSystemMessage(Component.literal(
                        "This foundry still needs to be filled with lava!"));
            }
            return InteractionResult.FAIL;
        }

        openFoundry(player, key);
        return InteractionResult.FAIL;
    }

    private static void openFoundry(ServerPlayer player, String key) {
        CompoundTag state = SlimefunStorage.get(player.level().getServer()).machineState(key);
        int stored = state.getIntOr("foundry_stored", 0);
        String type = state.getStringOr("foundry_type", "");
        Map<Integer, ItemStack> icons = new HashMap<>();
        for (int slot = 0; slot < 27; slot++) {
            var pane = slot % 9 < 3 ? Items.STAINED_GLASS_PANE.cyan()
                    : slot % 9 < 6 ? Items.STAINED_GLASS_PANE.orange() : Items.STAINED_GLASS_PANE.red();
            icons.put(slot, foundryIcon(pane, " "));
        }
        icons.remove(10);
        icons.remove(13);
        icons.remove(16);
        icons.put(1, foundryIcon(Items.CHEST,
                "Melted Dust: " + stored + " (" + String.format(java.util.Locale.ROOT, "%.1f",
                        stored * 100.0 / foundryMaxStorage) + "%)",
                "Type: " + (type.isEmpty() ? "None" : type), "Stacks: " + stored / 64.0));
        icons.put(4, foundryIcon(Items.GUNPOWDER, "Dust Available: " + stored,
                "> Left Click here to retrieve 1", "> Right Click here to retrieve 64"));
        icons.put(7, foundryIcon(Items.IRON_INGOT, "Ingots Available: " + stored,
                "> Left Click here to retrieve 1", "> Right Click here to retrieve 64"));
        com.slimefun.fabric.electric.MachineMenu.open(player, key, "Foundry", icons,
                (slot, button, clickType, sp, k) -> {
                    if (slot != 4 && slot != 7) {
                        return false;
                    }
                    retrieveFromFoundry(sp, k, slot == 7, button == 1 ? 64 : 1);
                    openFoundry(sp, k);
                    return true;
                });
    }

    private static ItemStack foundryIcon(net.minecraft.world.item.Item item, String name, String... lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        stack.set(DataComponents.LORE, new net.minecraft.world.item.component.ItemLore(
                java.util.Arrays.stream(lore).<Component>map(Component::literal).toList()));
        return stack;
    }

    /** Moves up to {@code amount} stored units into the dust or ingot output slot. */
    private static void retrieveFromFoundry(ServerPlayer player, String key, boolean ingot, int amount) {
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        CompoundTag state = storage.machineState(key);
        int stored = state.getIntOr("foundry_stored", 0);
        String type = state.getStringOr("foundry_type", "");
        if (stored <= 0 || type.isEmpty()) {
            return;
        }
        ItemStack out = ingot ? foundryIngot(type, 1) : foundryDust(type, 1);
        if (out.isEmpty()) {
            return;
        }
        var list = state.getListOrEmpty("out");
        int slot = ingot ? 1 : 0;
        ItemStack current = slot < list.size()
                ? Electric.decodeStack(list.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
        if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, out)) {
            return;
        }
        int move = Math.min(Math.min(amount, stored), out.getMaxStackSize() - current.getCount());
        if (move <= 0) {
            return;
        }
        out.setCount(current.getCount() + move);
        Electric.writeSlot(list, slot, out);
        state.put("out", list);
        setFoundryStored(state, stored - move);
        storage.touchMachines();
        updateFoundryDisplay(player.level(), com.slimefun.fabric.electric.Electric.blockPos(key), key, state);
    }

    private static void setFoundryStored(CompoundTag state, int stored) {
        state.putInt("foundry_stored", stored);
        if (stored <= 0) {
            state.remove("foundry_type");
        }
    }

    /** Upstream SuperheatedFurnace.tick: melts the whole input stack of a matching type. */
    public static void tickFoundry(ServerLevel level, String key) {
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag state = storage.machineState(key);
        var list = state.getListOrEmpty("in");
        if (list.isEmpty()) {
            return;
        }
        ItemStack input = Electric.decodeStack(list.getCompoundOrEmpty(0));
        String melt = meltType(input);
        String type = state.getStringOr("foundry_type", "");
        int stored = state.getIntOr("foundry_stored", 0);
        if (melt == null || !type.isEmpty() && !type.equals(melt)
                || stored + input.getCount() >= foundryMaxStorage) {
            return;
        }
        state.putString("foundry_type", melt);
        state.putInt("foundry_stored", stored + input.getCount());
        Electric.writeSlot(list, 0, ItemStack.EMPTY);
        state.put("in", list);
        storage.touchMachines();
        updateFoundryDisplay(level, com.slimefun.fabric.electric.Electric.blockPos(key), key, state);
    }

    /** Upstream SuperheatedFurnace.tick input whitelist. */
    private static String meltType(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        String id = SlimefunItems.idOf(stack);
        if (id != null) {
            if (id.equals("GOLD_4K")) {
                return "GOLD";
            }
            if (id.endsWith("_DUST") && FOUNDRY_DUST_TYPES.contains(
                    id.substring(0, id.length() - "_DUST".length()))) {
                return id.substring(0, id.length() - "_DUST".length());
            }
            if (id.endsWith("_INGOT") && FOUNDRY_INGOT_TYPES.contains(
                    id.substring(0, id.length() - "_INGOT".length()))) {
                return id.substring(0, id.length() - "_INGOT".length());
            }
            return null;
        }
        // Vanilla iron ingot only (upstream requires identical meta).
        if (stack.is(Items.IRON_INGOT)
                && ItemStack.isSameItemSameComponents(stack, new ItemStack(Items.IRON_INGOT))) {
            return "IRON";
        }
        return null;
    }

    private static ItemStack foundryDust(String type, int amount) {
        try {
            ItemStack s = SlimefunItems.stack(type + "_DUST");
            s.setCount(amount);
            return s;
        } catch (IllegalArgumentException e) {
            return ItemStack.EMPTY;
        }
    }

    private static ItemStack foundryIngot(String type, int amount) {
        ItemStack s;
        if ("GOLD".equals(type)) {
            s = SlimefunItems.stack("GOLD_4K");
        } else if ("IRON".equals(type)) {
            s = new ItemStack(Items.IRON_INGOT);
        } else {
            try {
                s = SlimefunItems.stack(type + "_INGOT");
            } catch (IllegalArgumentException e) {
                return ItemStack.EMPTY;
            }
        }
        s.setCount(amount);
        return s;
    }

    /** Upstream Foundry.onInteract cosmetic: invisible armor stand lava head. */
    private static void spawnLavaStand(ServerLevel level, BlockPos pos, CompoundTag state) {
        ArmorStand stand = new ArmorStand(EntityTypes.ARMOR_STAND, level);
        stand.setPos(pos.getX() + 0.5, pos.getY() - 3, pos.getZ() + 0.5);
        stand.setNoBasePlate(true);
        stand.setInvisible(true);
        stand.setNoGravity(true);
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        head.set(DataComponents.PROFILE, headProfile(FOUNDRY_LAVA_HEAD));
        stand.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, head);
        level.addFreshEntity(stand);
        state.putString("foundry_stand", stand.getUUID().toString());
    }

    private static void removeLavaStand(ServerLevel level, CompoundTag state) {
        String uuid = state.getStringOr("foundry_stand", "");
        if (!uuid.isEmpty()) {
            var e = level.getEntity(UUID.fromString(uuid));
            if (e != null) {
                e.discard();
            }
            state.remove("foundry_stand");
        }
    }

    /** Same head-from-texture-hash trick as SlimefunItems.headProfile. */
    private static net.minecraft.world.item.component.ResolvableProfile headProfile(String hash) {
        String url = "https://textures.minecraft.net/texture/" + hash;
        String json = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
        String value = java.util.Base64.getEncoder()
                .encodeToString(json.getBytes(StandardCharsets.UTF_8));
        var props = com.google.common.collect.LinkedHashMultimap
                .<String, com.mojang.authlib.properties.Property>create();
        props.put("textures", new com.mojang.authlib.properties.Property("textures", value));
        com.mojang.authlib.GameProfile profile = new com.mojang.authlib.GameProfile(
                UUID.nameUUIDFromBytes(hash.getBytes(StandardCharsets.UTF_8)),
                "Slimefun", new com.mojang.authlib.properties.PropertyMap(props));
        return net.minecraft.world.item.component.ResolvableProfile.createResolved(profile);
    }

    /** Upstream SuperheatedFurnace.checkStructure (netherite shell + glass + cauldron). */
    private static boolean checkFoundryStructure(ServerLevel level, BlockPos pos) {
        Direction face;
        if (level.getBlockState(pos.north()).is(Blocks.NETHERITE_BLOCK)) {
            face = Direction.NORTH;
        } else if (level.getBlockState(pos.east()).is(Blocks.NETHERITE_BLOCK)) {
            face = Direction.EAST;
        } else {
            return false;
        }
        BlockPos pillar = pos.relative(face);
        BlockPos opposite = pos.relative(face.getOpposite());
        return level.getBlockState(pillar.below()).is(Blocks.NETHERITE_BLOCK)
                && level.getBlockState(pillar.below(2)).is(Blocks.NETHERITE_BLOCK)
                && level.getBlockState(opposite.below()).is(Blocks.NETHERITE_BLOCK)
                && level.getBlockState(opposite.below(2)).is(Blocks.NETHERITE_BLOCK)
                && level.getBlockState(pos.below()).is(Blocks.GLASS)
                && level.getBlockState(pos.below(2)).is(Blocks.CAULDRON);
    }

    /** Upstream "Melted Dust: X (P%)" + "Type: T" indicator lines. */
    private static void updateFoundryDisplay(
            ServerLevel level, BlockPos pos, String key, CompoundTag state) {
        int stored = state.getIntOr("foundry_stored", 0);
        String type = state.getStringOr("foundry_type", "");
        Component text;
        if (stored <= 0 || type.isEmpty()) {
            text = Component.literal("Melted Dust: 0 (0%)").withStyle(net.minecraft.ChatFormatting.GOLD);
        } else {
            double pct = (double) stored / foundryMaxStorage * 100.0;
            text = Component.literal("Melted Dust: " + stored + " ("
                    + String.format(java.util.Locale.ROOT, "%.1f", pct) + "%)\nType: " + type
                    + " | Stacks: " + String.format(java.util.Locale.ROOT, "%.1f", stored / 64.0));
        }
        Holograms.setText(level, pos, key, text);
    }

    private static void dropFoundryContents(ServerLevel level, BlockPos pos, CompoundTag state) {
        int stored = state.getIntOr("foundry_stored", 0);
        String type = state.getStringOr("foundry_type", "");
        if (stored <= 0 || type.isEmpty()) {
            return;
        }
        int toDrop = Math.min(stored, barrelOverfillDrop); // same OVERFLOW_AMOUNT rule
        while (toDrop >= 64) {
            net.minecraft.world.level.block.Block.popResource(level, pos, foundryDust(type, 64));
            toDrop -= 64;
        }
        if (toDrop > 0) {
            net.minecraft.world.level.block.Block.popResource(level, pos, foundryDust(type, toDrop));
        }
    }

    // ---------------- ender chest nodes ----------------

    private static final String EXTRACTION_NODE = "ENDER_CHEST_EXTRACTION_NODE";
    private static final String INSERTION_NODE = "ENDER_CHEST_INSERTION_NODE";
    private static final List<Direction> ENDER_NODE_SCAN_ORDER =
            List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);

    public static boolean isEnderNode(String id) {
        return EXTRACTION_NODE.equals(id) || INSERTION_NODE.equals(id);
    }

    public static boolean canPlaceEnderNode(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        if (context.getPlayer() instanceof ServerPlayer player) {
            if (face.getAxis().isHorizontal() && !context.replacingClickedOnBlock()
                    && isVanillaEnderChest(context.getLevel(), context.getClickedPos().relative(face.getOpposite()))) {
                return true;
            }
            player.sendSystemMessage(Component.literal("You can only place this on the side of an Ender Chest!")
                    .withStyle(ChatFormatting.RED));
        }
        return false;
    }

    private static boolean isVanillaEnderChest(net.minecraft.world.level.Level level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.ENDER_CHEST) && SlimefunBlocks.idAt(level, pos) == null;
    }

    public static void registerEnderNode(ServerPlayer placer, BlockPos pos, String id) {
        SlimefunStorage storage = SlimefunStorage.get(placer.level().getServer());
        CompoundTag state = storage.machineState(posKey(placer.level(), pos));
        String uuid = placer.getUUID().toString();
        String name = placer.getDisplayName().getString();
        state.putString("owner", uuid);
        state.putString("playername", name);
        storage.touchMachines();
        placer.sendSystemMessage(Component.literal(enderNodeName(id) + " registered to " + name)
                .withStyle(ChatFormatting.GREEN).append(enderNodeOwnerSuffix(uuid)));
    }

    private static String enderNodeName(String id) {
        return EXTRACTION_NODE.equals(id) ? "Ender Chest Extraction Node" : "Ender Chest Insertion Node";
    }

    private static Component enderNodeOwnerSuffix(String uuid) {
        return Component.literal(" (UUID: " + uuid + ")").withStyle(ChatFormatting.GRAY);
    }

    private static String enderNodeOwnerId(SlimefunStorage storage, ServerLevel level, BlockPos pos, CompoundTag state) {
        if (state != null) {
            var owner = state.getString("owner");
            if (owner.isPresent()) {
                return owner.get();
            }
        }
        return storage.blockOwner(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
    }

    private static ServerPlayer onlineEnderNodeOwner(MinecraftServer server, String owner) {
        try {
            return server.getPlayerList().getPlayer(UUID.fromString(owner));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static InteractionResult enderNodeInfo(
            ServerPlayer player, ServerLevel level, BlockPos pos, String id) {
        if (!usable(player, id)) {
            return InteractionResult.PASS;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag state = storage.machineStateOrNull(posKey(level, pos));
        String owner = enderNodeOwnerId(storage, level, pos, state);
        String name = state == null ? "" : state.getStringOr("playername", "");
        if (name.isEmpty()) {
            ServerPlayer online = onlineEnderNodeOwner(level.getServer(), owner);
            name = online != null ? online.getDisplayName().getString() : "an unknown player";
        }
        player.sendSystemMessage(Component.literal(
                "This " + enderNodeName(id) + " belongs to " + name)
                .withStyle(ChatFormatting.YELLOW).append(enderNodeOwnerSuffix(owner)));
        return InteractionResult.PASS; // upstream does not cancel the interact
    }

    /** Upstream node BlockTicker: move one stack per Slimefun tick. */
    private static void tickEnderNodes(MinecraftServer server) {
        if (!Addons.isEnabled("fluffymachines")) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        java.util.List<Map.Entry<String, String>> nodeBlocks = new java.util.ArrayList<>();
        for (String id : List.of(EXTRACTION_NODE, INSERTION_NODE)) {
            for (String key : storage.keysWithId(id)) {
                if (ChunkGate.isLoaded(server, key)) {
                    nodeBlocks.add(Map.entry(key, id));
                }
            }
        }
        for (Map.Entry<String, String> entry : nodeBlocks) {
            boolean extraction = EXTRACTION_NODE.equals(entry.getValue());
            if (SlimefunItems.disabledFor(server, entry.getValue())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null) {
                continue;
            }
            BlockPos pos = Electric.blockPos(entry.getKey());
            if (!level.hasChunkAt(pos)) {
                continue;
            }
            // Find the ender chest face; the container sits on the opposite face.
            Direction containerFace = null;
            for (Direction dir : ENDER_NODE_SCAN_ORDER) {
                if (isVanillaEnderChest(level, pos.relative(dir))) {
                    containerFace = dir.getOpposite();
                    break;
                }
            }
            if (containerFace == null) {
                continue;
            }
            Container container = enderNodeContainer(level, pos.relative(containerFace));
            if (container == null) {
                continue;
            }
            String ownerId = enderNodeOwnerId(storage, level, pos, storage.machineStateOrNull(entry.getKey()));
            ServerPlayer owner = onlineEnderNodeOwner(server, ownerId);
            if (owner == null) {
                continue;
            }
            Container ender = owner.getEnderChestInventory();
            if (extraction) {
                moveStack(ender, container, true);
            } else {
                moveStack(container, ender, false);
            }
        }
    }

    private static Container enderNodeContainer(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chest) {
            return ChestBlock.getContainer(chest, state, level, pos, true);
        }
        return level.getBlockEntity(pos) instanceof Container container ? container : null;
    }

    /**
     * Move the first non-empty stack of {@code from} into the first empty
     * slot of {@code to} (upstream's one-stack-per-tick transfer).
     * {@code fromEnder} is true for the extraction direction.
     */
    private static void moveStack(Container from, Container to, boolean fromEnder) {
        int srcIdx = -1;
        ItemStack src = ItemStack.EMPTY;
        for (int i = 0; i < from.getContainerSize(); i++) {
            ItemStack s = from.getItem(i);
            if (s.isEmpty()) {
                continue;
            }
            // No shulker boxes inside shulker boxes (upstream intends this).
            if (to instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity
                    && s.is(net.minecraft.tags.ItemTags.SHULKER_BOXES)) {
                continue;
            }
            if (fromEnder) {
                var item = SlimefunItems.get(SlimefunItems.idOf(s));
                if (item != null && "Talisman".equals(item.itemClass())) {
                    continue;
                }
            }
            srcIdx = i;
            src = s;
            break;
        }
        if (srcIdx < 0) {
            return;
        }
        for (int i = 0; i < to.getContainerSize(); i++) {
            if (to.getItem(i).isEmpty()) {
                from.setItem(srcIdx, ItemStack.EMPTY);
                to.setItem(i, src);
                return;
            }
        }
    }

    // ---------------- watering can ----------------

    private static boolean canWater(ServerPlayer player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND && !player.isSpectator() && usable(player, WATERING_CAN);
    }

    private static InteractionResult wateringCan(ServerPlayer player, InteractionHand hand) {
        if (!canWater(player, hand)) {
            return InteractionResult.FAIL;
        }
        ServerLevel level = player.level();
        var eye = player.getEyePosition();
        var hit = level.clip(new ClipContext(eye, eye.add(player.getViewVector(1.0F).scale(5)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.SOURCE_ONLY, player));
        if (hit.getType() == HitResult.Type.BLOCK && level.mayInteract(player, hit.getBlockPos())) {
            waterBlock(player, level, hit.getBlockPos(), player.getMainHandItem());
        }
        return InteractionResult.FAIL;
    }

    private static void waterBlock(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack can) {
        var state = level.getBlockState(pos);
        if (state.is(Blocks.WATER) && state.getFluidState().isSource()) {
            setCanUses(player, can, wateringMaxUses);
            level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.DROWNED_DEATH_WATER,
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
            player.sendSystemMessage(Component.literal("You have filled your Watering Can").withStyle(ChatFormatting.GREEN));
            return;
        }

        // Sugar cane: grow a new segment on top of a <5-tall column at 30%.
        if (state.is(Blocks.SUGAR_CANE)) {
            int distance = 1;
            BlockPos above = pos.above();
            while (level.getBlockState(above).is(Blocks.SUGAR_CANE)
                    && distance < MAX_SUGAR_GROW_HEIGHT) {
                above = above.above();
                distance++;
            }
            if (distance >= MAX_SUGAR_GROW_HEIGHT
                    || !level.getBlockState(above).isAir() || !consumeCanUse(player, can)) {
                return;
            }
            if (level.getRandom().nextDouble() < wateringChance) {
                level.setBlock(above, Blocks.SUGAR_CANE.defaultBlockState(), 3);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                        above.getX() + 0.5, above.getY() + 0.5, above.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.0);
            }
            splash(player, level, pos);
            return;
        }

        // Any block with an integer "age" property (Bukkit Ageable): +1 at 30%.
        IntegerProperty ageProperty = ageProperty(state);
        if (ageProperty != null) {
            int age = state.getValue(ageProperty);
            int maxAge = ageProperty.getPossibleValues().stream()
                    .mapToInt(Integer::intValue).max().orElse(age);
            if (age < maxAge && consumeCanUse(player, can)) {
                if (level.getRandom().nextDouble() < wateringChance) {
                    level.setBlock(pos, state.setValue(ageProperty, age + 1), 3);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            8, 0.3, 0.3, 0.3, 0.0);
                }
                splash(player, level, pos);
            }
            return;
        }

        if (state.is(net.minecraft.tags.BlockTags.SAPLINGS)
                && state.getBlock() instanceof BonemealableBlock sapling
                && sapling.isValidBonemealTarget(level, pos, state, BonemealSource.INTERACTION)
                && consumeCanUse(player, can)) {
            if (sapling.isBonemealSuccess(level, level.getRandom(), pos, state, BonemealSource.INTERACTION)) {
                sapling.performBonemeal(level, level.getRandom(), pos, state, BonemealSource.INTERACTION);
            }
            splash(player, level, pos);
        }
    }

    private static IntegerProperty ageProperty(net.minecraft.world.level.block.state.BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if ("age".equals(property.getName()) && property instanceof IntegerProperty ip) {
                return ip;
            }
        }
        return null;
    }

    private static void splash(ServerPlayer player, ServerLevel level, BlockPos pos) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,
                pos.getX() + 0.5, pos.getY() + 0.7, pos.getZ() + 0.5, 16, 0.3, 0.3, 0.3, 0.0);
        level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.DROWNED_AMBIENT_WATER,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.5F, 1.0F);
    }

    private static int canUses(ItemStack can) {
        for (var line : can.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(USES_PREFIX)) {
                try {
                    return Math.max(0, Integer.parseInt(text.substring(USES_PREFIX.length())));
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    private static int waterUses(ServerPlayer player, ItemStack can) {
        int uses = canUses(can);
        if (uses == 0) {
            player.sendSystemMessage(Component.literal("You need to refill your Watering Can!").withStyle(ChatFormatting.RED));
        }
        return uses;
    }

    private static boolean consumeCanUse(ServerPlayer player, ItemStack can) {
        int uses = waterUses(player, can);
        if (uses == 0) {
            return false;
        }
        setCanUses(player, can, uses - 1);
        return true;
    }

    private static void setCanUses(ServerPlayer player, ItemStack can, int uses) {
        List<Component> lines = new ArrayList<>(
                can.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        Component replacement = Component.literal(USES_PREFIX).withStyle(ChatFormatting.GREEN)
                .append(Component.literal(Integer.toString(uses)).withStyle(ChatFormatting.YELLOW));
        int index = 0;
        while (index < lines.size() && !lines.get(index).getString().startsWith(USES_PREFIX)) {
            index++;
        }
        if (index == lines.size()) {
            lines.add(replacement);
        } else {
            lines.set(index, replacement);
        }
        can.set(DataComponents.LORE, new ItemLore(lines));
        player.getInventory().setChanged();
    }

    // ---------------- break handling ----------------

    /**
     * Upstream barrel/foundry break handlers: contents drop (up to
     * OVERFLOW_AMOUNT per break; above that the break is cancelled and the
     * remainder stays). Returns false to cancel the break.
     */
    private static boolean onBeforeBreak(
            net.minecraft.world.level.Level level,
            net.minecraft.world.entity.player.Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)) {
            return true;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            updatePaxel(serverPlayer, SlimefunItems.idOf(serverPlayer.getMainHandItem()));
        }
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null || !Addons.isEnabled("fluffymachines")) {
            return true;
        }
        String key = posKey(level, pos);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag machineState = storage.machineState(key);

        if (BARREL_CAPACITY.containsKey(id)) {
            int stored = machineState.getIntOr("stored", 0);
            dropBarrelContents(serverLevel, pos, machineState);
            if (stored > barrelOverfillDrop) {
                // Upstream cancels the break past the overflow drop.
                machineState.putInt("stored", stored - barrelOverfillDrop);
                storage.touchMachines();
                updateBarrelDisplay(serverLevel, pos, key, machineState,
                        barrelCapacity(id, machineState));
                if (player instanceof ServerPlayer sp) {
                    sp.sendSystemMessage(Component.literal("There are more than "
                            + barrelOverfillDrop + " items in this barrel! Dropping "
                            + barrelOverfillDrop + " items instead!"));
                }
                return false;
            }
            machineState.remove("item");
            machineState.putInt("stored", 0);
            Holograms.clear(serverLevel, machineState);
            storage.touchMachines();
            return true;
        }

        if ("SUPERHEATED_FURNACE".equals(id)) {
            int stored = machineState.getIntOr("foundry_stored", 0);
            dropFoundryContents(serverLevel, pos, machineState);
            removeLavaStand(serverLevel, machineState);
            storage.touchMachines();
            if (stored > barrelOverfillDrop) {
                machineState.putInt("foundry_stored", stored - barrelOverfillDrop);
                storage.touchMachines();
                updateFoundryDisplay(serverLevel, pos, key, machineState);
                return false;
            }
            return true;
        }
        return true;
    }

    // ---------------- ticking ----------------

    private static boolean wearingHat(ServerPlayer player) {
        return "HELICOPTER_HAT".equals(SlimefunItems.idOf(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)))
                && Addons.isEnabled("fluffymachines") && !SlimefunItems.disabledFor(player.level().getServer(), "HELICOPTER_HAT");
    }

    private static final Map<ServerPlayer, net.minecraft.world.effect.MobEffectInstance> HAT_EFFECTS = new java.util.WeakHashMap<>();

    static void tickHat(ServerPlayer player) {
        var effect = net.minecraft.world.effect.MobEffects.LEVITATION;
        var active = player.getEffect(effect);
        if (wearingHat(player) && player.isShiftKeyDown()) {
            if ((active == null || active.getAmplifier() < 4 || active == HAT_EFFECTS.get(player) && active.getDuration() < 5)
                    && player.addEffect(new net.minecraft.world.effect.MobEffectInstance(effect, 20, 4)))
                HAT_EFFECTS.put(player, player.getEffect(effect));
        } else if (active != null && HAT_EFFECTS.remove(player) == active && active.getAmplifier() == 4) {
            player.removeEffect(effect);
        }
    }

    private static void onServerTick(MinecraftServer server) {
        int tick = server.getTickCount();
        FluffyMachinesFireproofRune.tick(server);
        if (tick % Electric.TICK_INTERVAL == 0) {
            for (String key : SlimefunStorage.get(server).keysWithId("SUPERHEATED_FURNACE")) {
                ServerLevel level = levelFor(server, key);
                if (level != null && com.slimefun.fabric.ChunkGate.isLoaded(server, key)) {
                    tickFoundry(level, key);
                }
            }
            for (String key : SlimefunStorage.get(server).keysWithId("WARP_PAD")) {
                ServerLevel level = levelFor(server, key);
                if (level != null && com.slimefun.fabric.ChunkGate.isLoaded(server, key)
                        && !SlimefunStorage.get(server).machineState(key).contains("hologram")) {
                    updateWarpPadHologram(level, key);
                }
            }
            tickEnderNodes(server);
            tickBarrels(server);
        }
        Set<UUID> online = new HashSet<>();
        // per-player equipment scans throttled with the rest of the class — every-tick
        // helmet NBT reads per player were showing up hot in gametest jstack samples
        boolean slowTick = tick % 10 == 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            online.add(id);
            if (tick % 20 == 0) {
                FluffyMachinesPortableCharger.tick(player);
            }
            if (slowTick) {
                tickHat(player);
            }
            FluffyMachinesElevator.step(player);
            boolean sneaking = player.isShiftKeyDown();
            boolean wasSneaking = SNEAKING.getOrDefault(id, false);
            SNEAKING.put(id, sneaking);
            if (sneaking && !wasSneaking) {
                teleportFromPad(player);
            }
        }
        if (tick % 200 == 0) {
            // stale ids are only memory pressure; sweeping thousands of leaked
            // GameTest player ids every tick costs far more than keeping them
            // for a few seconds longer
            SNEAKING.keySet().retainAll(online);
        }
    }

    private static void teleportFromPad(ServerPlayer player) {
        ServerLevel level = (ServerLevel) player.level();
        BlockPos origin = player.blockPosition().below();
        if (!"WARP_PAD".equals(SlimefunBlocks.idAt(level, origin))) {
            return;
        }

        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        CompoundTag originState = storage.machineState(posKey(level, origin));
        if (!"origin".equals(originState.getStringOr("warp_pad_type", ""))
                || !level.dimension().identifier().toString()
                        .equals(originState.getStringOr("warp_pad_dimension", ""))) {
            return;
        }

        BlockPos destination = new BlockPos(
                originState.getIntOr("warp_pad_x", 0),
                originState.getIntOr("warp_pad_y", 0),
                originState.getIntOr("warp_pad_z", 0));
        if (!level.hasChunkAt(destination)
                || !"WARP_PAD".equals(SlimefunBlocks.idAt(level, destination))) {
            player.sendSystemMessage(Component.literal("Missing destination Warp Pad."));
            return;
        }
        CompoundTag destinationState = storage.machineState(posKey(level, destination));
        if (!"destination".equals(destinationState.getStringOr("warp_pad_type", ""))
                || !level.getBlockState(destination.above()).isAir()
                || !level.getBlockState(destination.above(2)).isAir()) {
            player.sendSystemMessage(Component.literal(
                    "Missing destination Warp Pad or the space above it is blocked."));
            return;
        }

        player.teleportTo(level, destination.getX() + 0.5, destination.getY() + 1.0,
                destination.getZ() + 0.5, Set.of(), player.getYRot(), player.getXRot(), true);
        level.playSound(null, destination.above(),
                net.minecraft.sounds.SoundEvents.CHORUS_FRUIT_TELEPORT,
                net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 0.5f);
        level.sendParticles(net.minecraft.core.particles.PowerParticleOption.create(
                        net.minecraft.core.particles.ParticleTypes.DRAGON_BREATH, 1.0f),
                player.getX(), player.getY(), player.getZ(), 10, 0, 0, 0, 0);
    }

    private static String posKey(net.minecraft.world.level.Level level, BlockPos pos) {
        Identifier dimension = level.dimension().identifier();
        return dimension + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        int separator = key.indexOf(';');
        try {
            var dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    Identifier.parse(key.substring(0, separator)));
            return server.getLevel(dimension);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}

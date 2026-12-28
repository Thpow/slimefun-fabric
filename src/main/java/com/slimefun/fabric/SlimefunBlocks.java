package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Tracks vanilla blocks that were placed from Slimefun items
 * ({@code dimension;x;y;z -> slimefun_id}), stored in {@link SlimefunStorage}.
 * Placement is verified one tick after the click because there is no
 * reliable "block placed" hook without a mixin.
 */
public final class SlimefunBlocks {

    /** SF4 NotRotatable ids — placed skulls always face north (rotation 8). */
    private static final java.util.Set<String> NOT_ROTATABLE = java.util.Set.of(
            "ENERGY_REGULATOR", "ENERGY_CONNECTOR", "CARGO_MANAGER", "CARGO_NODE",
            "TRASH_CAN_BLOCK");

    /** SF4 NotDiagonallyRotatable ids — placed skulls snap to cardinal facing. */
    private static final java.util.Set<String> NOT_DIAGONALLY_ROTATABLE = java.util.Set.of(
            "COAL_GENERATOR", "COAL_GENERATOR_2", "LAVA_GENERATOR", "LAVA_GENERATOR_2",
            "MAGNESIUM_GENERATOR", "PROGRAMMABLE_ANDROID", "PROGRAMMABLE_ANDROID_2",
            "PROGRAMMABLE_ANDROID_3", "GPS_TRANSMITTER", "GPS_TRANSMITTER_2",
            "GPS_TRANSMITTER_3", "GPS_TRANSMITTER_4", "GPS_CONTROL_PANEL",
            "GPS_GEO_SCANNER", "OIL_PUMP", "COMBUSTION_REACTOR", "ELECTRIC_PRESS",
            "ELECTRIC_PRESS_2", "XP_COLLECTOR", "VANILLA_AUTO_CRAFTER",
            "ENHANCED_AUTO_CRAFTER", "ARMOR_AUTO_CRAFTER");

    /** SF4 NotPlaceable item classes — never registered as slimefun blocks. */
    public static final java.util.Set<String> NOT_PLACEABLE = java.util.Set.of(
            "UnplaceableBlock", "SlimefunBackpack", "EnderBackpack", "BrokenSpawner",
            "BirthdayCake", "GPSMarkerTool", "MagicalZombiePills", "SoulboundItem",
            "BasicCircuitBoard", "RadioactiveItem", "ChristmasPresent", "ExplosiveTool",
            "LumberAxe", "PortableCrafter", "PortableDustbin", "TapeMeasure",
            "SeismicAxe", "Talisman", "MobDataCard");


    public static void register() {
        UseBlockCallback.EVENT.register(SlimefunBlocks::onUse);
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide()) {
                String dim = dimKey(level);
                // options.drop-block-creative (default true): slimefun blocks
                // still drop their item on creative breaks.
                if (player != null && player.isCreative()) {
                    String droppedId = get(level).blockId(dim, pos.getX(), pos.getY(), pos.getZ());
                    var def = SlimefunItems.get(droppedId);
                    if (def != null) {
                        var machineState = BreakDropCapture.consumeState(level, pos);
                        if (machineState == null) {
                            machineState = get(level).machineStateOrNull(
                                    dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ());
                        }
                        var drop = CultivationMechanics.blockDrop(droppedId, machineState);
                        if ("HZ_ZERO_POINT_MODULE".equals(droppedId)) {
                            drop = com.slimefun.fabric.electric.Electric.decorateZeroPointDrop(drop, machineState);
                        }
                        net.minecraft.world.level.block.Block.popResource(level, pos, drop);
                    }
                }
                // pedestals drop their displayed item (SF4 VanillaInventoryDropHandler)
                var item = get(level).pedestalItem(dim, pos.getX(), pos.getY(), pos.getZ());
                if (!item.isEmpty()) {
                    net.minecraft.world.level.block.Block.popResource(level, pos, item);
                }
                get(level).clearPedestal(dim, pos.getX(), pos.getY(), pos.getZ());
                if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                    com.slimefun.fabric.horizons.Megastructures.onBroken(sl, pos);
                }
                get(level).removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
                get(level).removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
                // Unprefixed machine state (hologram projector text/entity,
                // elevator floor name) + its hologram entity.
                SlimefunStorage st = SlimefunStorage.get(level.getServer());
                if (level instanceof net.minecraft.server.level.ServerLevel sl) {
                    com.slimefun.fabric.horizons.Rigs.onBroken(sl, pos);
                    Holograms.clear(sl, st.machineState(
                            dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ()));
                }
                st.clearMachineState(dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ());

                // SF4 checkForSensitiveBlockAbove: vanilla will pop a sensitive
                // block (torch/plate/sapling/cake) off without a break event —
                // run the sf break path so its item drops and data clears.
                var above = pos.above();
                String aboveId = idAt(level, above);
                if (aboveId != null && isSensitive(level.getBlockState(above))) {
                    var aboveDef = SlimefunItems.get(aboveId);
                    if (aboveDef != null) {
                        net.minecraft.world.level.block.Block.popResource(level, above,
                                SlimefunItems.stack(aboveId));
                    }
                    var pedestal = get(level).pedestalItem(dim, above.getX(), above.getY(), above.getZ());
                    if (!pedestal.isEmpty()) {
                        net.minecraft.world.level.block.Block.popResource(level, above, pedestal);
                    }
                    get(level).clearPedestal(dim, above.getX(), above.getY(), above.getZ());
                    get(level).removeBlock(dim, above.getX(), above.getY(), above.getZ());
                    get(level).removeBlockOwner(dim, above.getX(), above.getY(), above.getZ());
                    level.removeBlock(above, false);
                }
            }
        });
    }

    /** SlimefunTag.SENSITIVE_MATERIALS: saplings, torches, pressure plates, cake. */
    private static boolean isSensitive(net.minecraft.world.level.block.state.BlockState s) {
        if (s.is(net.minecraft.tags.BlockTags.SAPLINGS)
                || s.getBlock() instanceof net.minecraft.world.level.block.TorchBlock
                || s.getBlock() instanceof net.minecraft.world.level.block.BasePressurePlateBlock
                || s.is(net.minecraft.world.level.block.Blocks.CAKE)) {
            return true;
        }
        return false;
    }

    public static String idAt(Level level, BlockPos pos) {
        String id = get(level).blockId(dimKey(level), pos.getX(), pos.getY(), pos.getZ());
        return id.isEmpty() ? null : id;
    }

    private static InteractionResult onUse(
            net.minecraft.world.entity.player.Player player, Level level,
            net.minecraft.world.InteractionHand hand, BlockHitResult hitResult) {
        if (level.isClientSide()) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(stack);
        if (id == null) {
            return InteractionResult.PASS;
        }
        // SF4 CauldronListener: slimefun items cannot be un-dyed or fill cauldrons
        if (level.getBlockState(hitResult.getBlockPos()).getBlock()
                instanceof net.minecraft.world.level.block.LayeredCauldronBlock) {
            return InteractionResult.FAIL;
        }
        SlimefunItems.SfItem def = SlimefunItems.get(id);
        if (def == null || !(def.base() instanceof BlockItem blockItem)) {
            return InteractionResult.PASS;
        }
        if (def.itemClass() != null && NOT_PLACEABLE.contains(def.itemClass())
                && !"BIRTHDAY_CAKE".equals(id)) {
            // upstream BackpackListener fires on RIGHT_CLICK_BLOCK as well as air.
            // This handler runs before Behaviors.onUseBlock, so the open must
            // happen here — a bare FAIL canceled placement server-side while the
            // client ghost-placed the head and nothing resynced it (the
            // backpack-vanishing desync). Opening the menu forces the resync.
            if (com.slimefun.fabric.SlimefunData.backpacks.has(id)
                    && player instanceof net.minecraft.server.level.ServerPlayer sp) {
                return com.slimefun.fabric.item.Backpacks.open(sp, stack)
                        ? InteractionResult.CONSUME : InteractionResult.FAIL;
            }
            return InteractionResult.FAIL;
        }
        if (!Researches.isUnlocked(player, id)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "You don't have the required research to place " + id + "."));
            return InteractionResult.FAIL;
        }
        // SF4 ban_item / addon toggle: disabled items cannot be placed.
        if (SlimefunItems.disabledFor(level.getServer(), id)) {
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "This item has been disabled."));
            return InteractionResult.FAIL;
        }
        return InteractionResult.PASS;
    }

    /** Restores visible item-carried state after any placement path (player or block placer). */
    public static void restorePlacedItemState(Level level, BlockPos pos, String sfId,
            net.minecraft.world.item.ItemStack placedStack) {
        if ("HZ_ZERO_POINT_MODULE".equals(sfId) && placedStack != null && get(level) != null) {
            int remaining = com.slimefun.fabric.electric.Electric.zeroPointRemaining(placedStack);
            get(level).machineState(dimKey(level) + ";" + pos.getX() + ";"
                    + pos.getY() + ";" + pos.getZ()).putInt("zpm_decay",
                    com.slimefun.fabric.electric.Electric.ZPM_CHARGE_TICKS - remaining);
        }
    }

    /**
     * Exact placement registration, called from BlockItemPlaceMixin at the moment
     * vanilla placement succeeds — position, owner and timing are never guessed.
     * The previous heuristic (watch clicks, infer which nearby block "appeared")
     * silently mis-registered cargo nodes and left ghost registrations wherever a
     * click failed or the placement landed elsewhere.
     */
    public static void onExactPlacement(Level level, BlockPos pos, String sfId,
            java.util.UUID owner, String displayName, float placerYaw, String spawnerEntity,
            net.minecraft.nbt.CompoundTag storageContents) {
        onExactPlacement(level, pos, sfId, owner, displayName, placerYaw, spawnerEntity,
                storageContents, null);
    }

    public static void onExactPlacement(Level level, BlockPos pos, String sfId,
            java.util.UUID owner, String displayName, float placerYaw, String spawnerEntity,
            net.minecraft.nbt.CompoundTag storageContents, net.minecraft.world.item.ItemStack placedStack) {
        if ("BIRTHDAY_CAKE".equals(sfId)) {
            return;
        }
        {
            {
                {
                    var placed = level.getBlockState(pos);
                    if (placed.is(Blocks.PLAYER_HEAD)) {
                        // SF4 BlockListener.optimizePlacement: rotation-limited
                        // items get a constrained skull facing.
                        Integer rot = skullRotation(sfId, placerYaw);
                        if (rot != null && !rot.equals(
                                placed.getValue(BlockStateProperties.ROTATION_16))) {
                            level.setBlock(pos, placed.setValue(
                                    BlockStateProperties.ROTATION_16, rot), 3);
                        }
                    }
                    // polymer-style visual carrier: machines render through unused
                    // note_block states retextured in the resource pack
                    var carrier = Carriers.MAP.get(sfId);
                    if (carrier != null && placed.is(Blocks.NOTE_BLOCK)) {
                        try {
                            level.setBlock(pos, placed
                                    .setValue(net.minecraft.world.level.block.NoteBlock.INSTRUMENT,
                                            net.minecraft.world.level.block.state.properties.NoteBlockInstrument.valueOf(
                                                    carrier.instrument().toUpperCase(java.util.Locale.ROOT)))
                                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.NOTE,
                                            carrier.note())
                                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED, false), 3);
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                    // mushroom multipart carriers (second capacity family): items based on
                    // a mushroom block type rewrite the placed default state into the
                    // allocated face-bit combination. client-only flag: neighbours were
                    // already notified by the vanilla placement, and mushroom faces do
                    // not connect to anything
                    var mushState = com.slimefun.fabric.horizons.MushroomCarrierGuard.stateFor(sfId);
                    if (mushState != null && placed.is(mushState.getBlock())) {
                        level.setBlock(pos, mushState, 2);
                        com.slimefun.fabric.horizons.MushroomCarrierGuard.registerOnce();
                    }
                    if (get(level) != null) {
                        String dim = level.dimension().identifier().toString();
                        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
                        // a freshly placed machine must never inherit position-keyed
                        // leftovers: a machine /fill-removed while its chunk was
                        // unloaded escapes phantom reconciliation, and the next machine
                        // placed at the same spot would otherwise pick up its stored
                        // items and charge
                        get(level).clearMachineState(key);
                        get(level).clearCharge(key);
                        get(level).putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), sfId);
                        get(level).putBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ(),
                                owner.toString());
                        if (level instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                            com.slimefun.fabric.horizons.Rigs.onPlaced(serverLevel, pos, sfId);
                            com.slimefun.fabric.still.StillWonders.onPlaced(serverLevel, pos, sfId);
                        }
                        if ("CARGO_NODE_INPUT".equals(sfId) || "CARGO_NODE_OUTPUT_ADVANCED".equals(sfId)) {
                            var cargo = get(level).machineState("cargo:" + key);
                            cargo.putString("filter_type", "whitelist");
                            cargo.putBoolean("filter_lore", true);
                            get(level).touchMachines();
                        }
                    }
                    if ("CT_PLANET_BASE_SIGNER".equals(sfId)) {
                        var placer = level.getServer().getPlayerList().getPlayer(owner);
                        if (placer != null) {
                            com.slimefun.fabric.addons.ClayTechRockets.onSignerPlaced(placer, level, pos);
                        }
                    }
                    restorePlacedItemState(level, pos, sfId, placedStack);
                    if (storageContents != null) {
                        // placed a storage unit item carrying contents — restore them
                        var ms = get(level).machineState(dimKey(level) + ";" + pos.getX() + ";"
                                + pos.getY() + ";" + pos.getZ());
                        ms.putString("stored_item", storageContents.getString("stored_item").orElse(""));
                        ms.putInt("stored_count", storageContents.getIntOr("stored_count", 0));
                        ms.putInt("stored_item_is_sf", storageContents.getIntOr("stored_item_is_sf", 0));
                    }
                    if ("ELEVATOR_PLATE".equals(sfId) && displayName != null) {
                        // SF4 names elevator floors from the placed item's custom name
                        get(level).machineState(dimKey(level) + ";" + pos.getX() + ";"
                                + pos.getY() + ";" + pos.getZ())
                                .putString("floor", displayName);
                    }
                    if (spawnerEntity != null
                            && level.getBlockState(pos).is(Blocks.SPAWNER)) {
                        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                                .getValue(net.minecraft.resources.Identifier.parse(spawnerEntity));
                        if (type != null && level.getBlockEntity(pos)
                                instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity be) {
                            be.getSpawner().setEntityId(type, level, level.getRandom(), pos);
                        }
                    }
                }
            }
        }
    }

    /** SF4 optimizePlacement: skull ROTATION_16 (0=S, 4=W, 8=N, 12=E). */
    private static Integer skullRotation(String sfId, float yaw) {
        if (NOT_ROTATABLE.contains(sfId)) {
            return 8;
        }
        if (NOT_DIAGONALLY_ROTATABLE.contains(sfId)) {
            return (net.minecraft.util.Mth.floor(yaw * 4.0F / 360.0F + 0.5F) & 3) * 4;
        }
        return null;
    }

    /** Vanilla placement semantics: sneaking with a placeable block item bypasses
     *  the block's interaction so the item can be placed against it. Machine GUI
     *  handlers must check this before consuming the click — otherwise nothing
     *  can ever be placed on machines, launch pads, rockets, etc. */
    public static boolean bypassesInteraction(net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) {
        if (player.isCrouching()
                && player.getItemInHand(hand).getItem() instanceof BlockItem) {
            return true;
        }
        // upstream slimefun runs item-use handlers BEFORE block handlers: tools like
        // the fluffy wrench / dolly own the click even on machines that would
        // otherwise open their menu
        String heldId = com.slimefun.fabric.SlimefunItems.idOf(player.getItemInHand(hand));
        return heldId != null && (heldId.endsWith("FLUFFY_WRENCH") || heldId.endsWith("DOLLY")
                || heldId.equals("ACB_UPGRADE_CARD"));
    }

    /** Directly record a slimefun block placement (used by mechanics that place
     *  the base block themselves, e.g. explicit planting where vanilla BlockItem
     *  placement would refuse valid slimefun soil). */
    public static void recordPlacement(Level level, BlockPos pos, String sfId, java.util.UUID owner) {
        get(level).putBlock(dimKey(level), pos.getX(), pos.getY(), pos.getZ(), sfId);
        if (owner != null) {
            get(level).putBlockOwner(dimKey(level), pos.getX(), pos.getY(), pos.getZ(), owner.toString());
        }
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    private static SlimefunStorage get(Level level) {
        return SlimefunStorage.get(level.getServer());
    }
}

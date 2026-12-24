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

    private record Pending(ResourceKey<Level> dim, BlockPos a, BlockPos b, String sfId,
            Block check, String spawnerEntity, java.util.UUID owner, String displayName,
            float placerYaw, boolean aWasCheck, boolean bWasCheck,
            net.minecraft.nbt.CompoundTag storageContents) {}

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
            "SeismicAxe", "Talisman");

    private static final List<Pending> PENDING = new ArrayList<>();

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
                        net.minecraft.world.level.block.Block.popResource(level, pos,
                                SlimefunItems.stack(droppedId));
                    }
                }
                // pedestals drop their displayed item (SF4 VanillaInventoryDropHandler)
                var item = get(level).pedestalItem(dim, pos.getX(), pos.getY(), pos.getZ());
                if (!item.isEmpty()) {
                    net.minecraft.world.level.block.Block.popResource(level, pos, item);
                }
                get(level).clearPedestal(dim, pos.getX(), pos.getY(), pos.getZ());
                get(level).removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
                get(level).removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
                // Unprefixed machine state (hologram projector text/entity,
                // elevator floor name) + its hologram entity.
                SlimefunStorage st = SlimefunStorage.get(level.getServer());
                if (level instanceof net.minecraft.server.level.ServerLevel sl) {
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
        ServerTickEvents.END_SERVER_TICK.register(SlimefunBlocks::resolve);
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

    /** Placement pre-state: for skull items the wall-head variant counts as present
     *  too — otherwise clicking an existing wall-mounted node with another node item
     *  in hand looks like a fresh placement and silently RE-REGISTERS the block as the
     *  held item (round-42 defect: output node silently became an input). */
    private static boolean presentAtClick(Level level, BlockPos pos, BlockItem blockItem) {
        var state = level.getBlockState(pos);
        return state.is(blockItem.getBlock())
                || (blockItem.getBlock() == Blocks.PLAYER_HEAD && state.is(Blocks.PLAYER_WALL_HEAD));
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
        if (def.itemClass() != null && NOT_PLACEABLE.contains(def.itemClass())) {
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
        // candidate positions: into replaceable block or on the targeted face
        var custom = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
        BlockPos posA = hitResult.getBlockPos();
        BlockPos posB = hitResult.getBlockPos().relative(hitResult.getDirection());
        PENDING.add(new Pending(
                level.dimension(), posA, posB,
                id, blockItem.getBlock(), Consumables.spawnerEntity(stack), player.getUUID(),
                custom != null ? custom.getString() : null, player.getYRot(),
                presentAtClick(level, posA, blockItem),
                presentAtClick(level, posB, blockItem),
                com.slimefun.fabric.InfinityStorageMechanics.contentsOf(stack)));
        return InteractionResult.PASS;
    }

    private static void resolve(MinecraftServer server) {
        if (PENDING.isEmpty()) {
            return;
        }
        for (Pending p : new ArrayList<>(PENDING)) {
            Level level = server.getLevel(p.dim());
            if (level == null) {
                continue;
            }
            for (BlockPos pos : List.of(p.b(), p.a())) {
                boolean wasCheck = pos.equals(p.b()) ? p.bWasCheck() : p.aWasCheck();
                boolean head = p.check() == Blocks.PLAYER_HEAD
                        && level.getBlockState(pos).is(Blocks.PLAYER_WALL_HEAD) && !wasCheck;
                if ((level.getBlockState(pos).is(p.check()) && !wasCheck) || head) {
                    var placed = level.getBlockState(pos);
                    if (placed.is(Blocks.PLAYER_HEAD)) {
                        // SF4 BlockListener.optimizePlacement: rotation-limited
                        // items get a constrained skull facing.
                        Integer rot = skullRotation(p.sfId(), p.placerYaw());
                        if (rot != null && !rot.equals(
                                placed.getValue(BlockStateProperties.ROTATION_16))) {
                            level.setBlock(pos, placed.setValue(
                                    BlockStateProperties.ROTATION_16, rot), 3);
                        }
                    }
                    // polymer-style visual carrier: machines render through unused
                    // note_block states retextured in the resource pack
                    var carrier = Carriers.MAP.get(p.sfId());
                    if (carrier != null && placed != null && placed.is(Blocks.NOTE_BLOCK)) {
                        try {
                            level.setBlock(pos, placed
                                    .setValue(net.minecraft.world.level.block.NoteBlock.INSTRUMENT,
                                            net.minecraft.world.level.block.state.properties.NoteBlockInstrument.valueOf(
                                                    carrier.instrument().toUpperCase()))
                                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.NOTE,
                                            carrier.note())
                                    .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED, false), 3);
                        } catch (IllegalArgumentException ignored) {
                        }
                    }
                    if (get(level) != null) {
                        get(level).putBlock(p.dim().identifier().toString(), pos.getX(), pos.getY(), pos.getZ(), p.sfId());
                        get(level).putBlockOwner(p.dim().identifier().toString(), pos.getX(), pos.getY(), pos.getZ(),
                                p.owner().toString());
                    }
                    if ("CT_PLANET_BASE_SIGNER".equals(p.sfId())) {
                        var placer = server.getPlayerList().getPlayer(p.owner());
                        if (placer != null) {
                            com.slimefun.fabric.addons.ClayTechRockets.onSignerPlaced(placer, level, pos);
                        }
                    }
                    if (p.storageContents() != null) {
                        // placed a storage unit item carrying contents — restore them
                        var ms = get(level).machineState(dimKey(level) + ";" + pos.getX() + ";"
                                + pos.getY() + ";" + pos.getZ());
                        ms.putString("stored_item", p.storageContents().getString("stored_item").orElse(""));
                        ms.putInt("stored_count", p.storageContents().getIntOr("stored_count", 0));
                        ms.putInt("stored_item_is_sf", p.storageContents().getIntOr("stored_item_is_sf", 0));
                    }
                    if ("ELEVATOR_PLATE".equals(p.sfId()) && p.displayName() != null) {
                        // SF4 names elevator floors from the placed item's custom name
                        get(level).machineState(dimKey(level) + ";" + pos.getX() + ";"
                                + pos.getY() + ";" + pos.getZ())
                                .putString("floor", p.displayName());
                    }
                    if (p.spawnerEntity() != null
                            && level.getBlockState(pos).is(Blocks.SPAWNER)) {
                        var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                                .getValue(net.minecraft.resources.Identifier.parse(p.spawnerEntity()));
                        if (type != null && level.getBlockEntity(pos)
                                instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity be) {
                            be.getSpawner().setEntityId(type, level, level.getRandom(), pos);
                        }
                    }
                    break;
                }
            }
        }
        PENDING.clear();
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
        return player.isCrouching()
                && player.getItemInHand(hand).getItem() instanceof BlockItem;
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

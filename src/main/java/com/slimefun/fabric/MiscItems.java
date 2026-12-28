package com.slimefun.fabric;

import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Small item/block behaviors that don't merit their own class:
 * trash can, multimeter, tape measure, hologram projector, infernal bonemeal.
 */
public final class MiscItems {

    private MiscItems() {}

    public static void register() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK
                .register(MiscItems::rainbowTick);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);
            String id = SlimefunItems.idOf(stack);
            if (id == null) {
                return InteractionResult.PASS;
            }
            if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return InteractionResult.PASS;
            }
            if (SlimefunItems.disabledFor(level.getServer(), id)) {
                return InteractionResult.FAIL;
            }
            return switch (id) {
                case "TRASH_CAN_BLOCK" -> {
                    // Hand-held trash can: void UI; contents are never read back.
                    player.openMenu(new SimpleMenuProvider(
                            (syncId, inv, p) -> ChestMenu.threeRows(syncId, inv, new SimpleContainer(27)),
                            Component.literal("Trash Can")));
                    yield InteractionResult.FAIL;
                }
                default -> InteractionResult.PASS;
            };
        });

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            ItemStack stack = player.getItemInHand(hand);
            String id = SlimefunItems.idOf(stack);
            if (id == null) {
                return InteractionResult.PASS;
            }
            if (SlimefunItems.disabledFor(level.getServer(), id)) {
                return InteractionResult.FAIL;
            }
            switch (id) {
                case "MULTIMETER" -> {
                    showMeter(player, level, hit.getBlockPos());
                    return InteractionResult.FAIL;
                }
                // TAPE_MEASURE handled in Behaviors.onUseBlock (upstream sneak-anchor semantics).
                case "INFERNAL_BONEMEAL" -> {
                    if (infernalGrow(player, level, hit.getBlockPos(), stack)) {
                        return InteractionResult.FAIL;
                    }
                }
            }
            // block-side behaviors (any item in hand / empty hand)
            String blockId = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (blockId != null) {
                switch (blockId) {
                    case "TRASH_CAN_BLOCK" -> {
                        player.openMenu(new SimpleMenuProvider(
                                (syncId, inv, p) -> ChestMenu.threeRows(syncId, inv, new SimpleContainer(27)),
                                Component.literal("Trash Can")));
                        return InteractionResult.FAIL;
                    }
                    case "HOLOGRAM_PROJECTOR" -> {
                        if (player instanceof ServerPlayer sp) {
                            openProjectorEditor(sp, level, hit.getBlockPos());
                        }
                        return InteractionResult.FAIL;
                    }
                    case "REACTOR_ACCESS_PORT" -> {
                        // ReactorAccessPort: proxies the reactor up to 3 blocks below.
                        String dim = level.dimension().identifier().toString();
                        for (int d = 1; d <= 3; d++) {
                            BlockPos below = hit.getBlockPos().below(d);
                            String bid = SlimefunBlocks.idAt(level, below);
                            if ("NUCLEAR_REACTOR".equals(bid)
                                    || "NETHERSTAR_REACTOR".equals(bid)) {
                                String key = dim + ";" + below.getX() + ";"
                                        + below.getY() + ";" + below.getZ();
                                com.slimefun.fabric.electric.MachineMenu.open(
                                        player, key, "Nuclear Reactor");
                                return InteractionResult.FAIL;
                            }
                        }
                        player.sendSystemMessage(Component.literal(
                                "No reactor found within 3 blocks below this port."));
                        return InteractionResult.FAIL;
                    }
                    default -> {
                    }
                }
            }
            return InteractionResult.PASS;
        });
    }

    private static void showMeter(net.minecraft.world.entity.player.Player player,
            Level level, BlockPos pos) {
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        String sfId = st.blockId(dim, pos.getX(), pos.getY(), pos.getZ());
        long charge = st.charge(key);
        player.sendSystemMessage(Component.literal(sfId.isEmpty()
                ? "No Slimetech block here"
                : sfId + " | stored: " + charge + " J"));
    }

    /** Infernal bonemeal grows nether wart / nether plants (SF4 InfernalBonemeal). */
    private static boolean infernalGrow(net.minecraft.world.entity.player.Player player,
            Level level, BlockPos pos, ItemStack stack) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.NETHER_WART)) {
            return false;
        }
        int age = state.getValue(BlockStateProperties.AGE_3);
        if (age >= 3) {
            return false;
        }
        level.setBlock(pos, state.setValue(BlockStateProperties.AGE_3, age + 1), 3);
        level.levelEvent(2005, pos, 0);
        stack.shrink(1);
        return true;
    }

    /** Hologram projector: floating text of the stack's custom name. */
    /** SF4 HologramProjector.openEditor: text entry (chat) + height offset. */
    private static void openProjectorEditor(ServerPlayer player, Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        CompoundTag state = st.machineState(key);
        double offset = state.getDoubleOr("offset", 0.5);
        String text = ensureProjectorHologram(sl, pos, state);
        st.touchMachines();

        SimpleContainer c = new SimpleContainer(9);
        var nameTag = new ItemStack(net.minecraft.world.item.Items.NAME_TAG);
        nameTag.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal("Displayed Text (Click to edit)"));
        nameTag.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(
                        java.util.List.of(Component.literal(text))));
        c.setItem(0, nameTag);
        double shown = offset + 1.0;
        var clock = new ItemStack(net.minecraft.world.item.Items.CLOCK);
        clock.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal("Height: " + shown));
        clock.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(java.util.List.of(
                        Component.literal("Left-Click: +0.1"),
                        Component.literal("Right-Click: -0.1"))));
        c.setItem(1, clock);

        double finalOffset = offset;
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x1,
                        syncId, inv, c, 1) {
                    @Override
                    public ItemStack quickMoveStack(Player pl, int slot) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public void clicked(int slot, int button,
                            net.minecraft.world.inventory.ContainerInput input, Player pl) {
                        if (slot == 0) {
                            if (pl instanceof ServerPlayer csp) {
                                csp.closeContainer();
                            }
                            if (pl instanceof ServerPlayer sp2) {
                                sp2.sendSystemMessage(Component.literal("Please enter your desired text in chat."));
                                com.slimefun.fabric.ChatInput.await(sp2, msg -> {
                                    setProjectorText(sp2, pos, key, msg);
                                    openProjectorEditor(sp2, level, pos);
                                });
                            }
                        } else if (slot == 1) {
                            if (pl instanceof ServerPlayer sp2) {
                                adjustProjectorOffset(sp2, sl, pos, key,
                                        finalOffset + (button == 1 ? -0.1 : 0.1));
                                openProjectorEditor(sp2, level, pos);
                            }
                        } else {
                            // Swallowed click: resync so the client's predicted
                            // pickup does not linger as a ghost item.
                            this.sendAllDataToRemote();
                        }
                    }
                },
                Component.literal("Hologram Projector")));
    }

    /** Creates the projector's text display if missing; returns its text. */
    private static String ensureProjectorHologram(ServerLevel sl, BlockPos pos, CompoundTag state) {
        String existing = state.getStringOr("hologram", "");
        String text = state.getStringOr("text", "Edit me using the Projector");
        if (!existing.isEmpty()) {
            var e = sl.getEntity(java.util.UUID.fromString(existing));
            if (e instanceof Display.TextDisplay td) {
                return text;
            }
        }
        @SuppressWarnings("unchecked")
        EntityType<Display.TextDisplay> type =
                (EntityType<Display.TextDisplay>) (EntityType<?>)
                        net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                                .getValue(net.minecraft.resources.Identifier
                                        .withDefaultNamespace("text_display"));
        Display.TextDisplay td = new Display.TextDisplay(type, sl);
        double offset = state.getDoubleOr("offset", 0.5);
        td.setPos(pos.getX() + 0.5, pos.getY() + offset, pos.getZ() + 0.5);
        td.setText(Component.literal(text));
        td.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        sl.addFreshEntity(td);
        state.putString("hologram", td.getUUID().toString());
        return text;
    }

    private static void setProjectorText(ServerPlayer player, BlockPos pos, String key, String msg) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        CompoundTag state = st.machineState(key);
        state.putString("text", msg);
        st.touchMachines();
        String existing = state.getStringOr("hologram", "");
        if (!existing.isEmpty() && player.level() instanceof ServerLevel sl) {
            var e = sl.getEntity(java.util.UUID.fromString(existing));
            if (e instanceof Display.TextDisplay td) {
                td.setText(Component.literal(msg));
            }
        }
    }

    private static void adjustProjectorOffset(ServerPlayer player, ServerLevel sl,
            BlockPos pos, String key, double offset) {
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        CompoundTag state = st.machineState(key);
        state.putDouble("offset", offset);
        st.touchMachines();
        String existing = state.getStringOr("hologram", "");
        if (!existing.isEmpty()) {
            var e = sl.getEntity(java.util.UUID.fromString(existing));
            if (e != null) {
                e.setPos(pos.getX() + 0.5, pos.getY() + offset, pos.getZ() + 0.5);
            }
        }
    }

    // ---------------- rainbow blocks ----------------

    private static final String[] COLORS = {
            "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
            "gray", "light_gray", "cyan", "purple", "blue", "brown", "green",
            "red", "black"};

    /** sf id family -> block name family. */
    private static String rainbowFamily(String sfId) {
        if (sfId.contains("GLASS_PANE")) {
            return "stained_glass_pane";
        }
        if (sfId.contains("GLAZED_TERRACOTTA")) {
            return "glazed_terracotta";
        }
        if (sfId.contains("GLASS")) {
            return "stained_glass";
        }
        if (sfId.contains("CLAY")) {
            return "terracotta";
        }
        if (sfId.contains("CONCRETE")) {
            return "concrete";
        }
        if (sfId.contains("WOOL")) {
            return "wool";
        }
        return null;
    }

    private static String[] palette(String sfId) {
        if (sfId.endsWith("_XMAS")) {
            return new String[] {"red", "green"};
        }
        if (sfId.endsWith("_VALENTINE")) {
            return new String[] {"magenta", "pink"};
        }
        if (sfId.endsWith("_HALLOWEEN")) {
            return new String[] {"orange", "black"};
        }
        return COLORS;
    }

    /** RainbowBlock tick: placed rainbow blocks cycle their dye color. */
    private static void rainbowTick(net.minecraft.server.MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) {
            return; // slimefun block-ticker cadence (0.5s)
        }
        SlimefunStorage st = SlimefunStorage.get(server);
        // indexed per-id scan — full-blockmap iteration every 10 ticks was O(all placed blocks)
        java.util.Set<String> rainbowKeys = new java.util.HashSet<>();
        for (String rb : java.util.List.of("RAINBOW_WOOL", "RAINBOW_GLASS", "RAINBOW_CLAY",
                "RAINBOW_GLASS_PANE", "RAINBOW_CONCRETE")) {
            rainbowKeys.addAll(st.keysWithId(rb));
        }
        for (String rk : rainbowKeys) {
            if (!com.slimefun.fabric.ChunkGate.isLoaded(server, rk)) continue;
            var e = java.util.Map.entry(rk, st.blockMap().get(rk));
            String sfId = e.getValue();
            if (sfId == null || !sfId.startsWith("RAINBOW_")) {
                continue;
            }
            String family = rainbowFamily(sfId);
            if (family == null) {
                continue;
            }
            String[] p = e.getKey().split(";");
            ServerLevel level = null;
            for (ServerLevel l : server.getAllLevels()) {
                if (l.dimension().identifier().toString().equals(p[0])) {
                    level = l;
                    break;
                }
            }
            if (level == null || !level.isLoaded(new BlockPos(
                    Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])))) {
                continue;
            }
            BlockPos pos = new BlockPos(Integer.parseInt(p[1]),
                    Integer.parseInt(p[2]), Integer.parseInt(p[3]));
            String key = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                    .getKey(level.getBlockState(pos).getBlock()).getPath();
            String[] pal = palette(sfId);
            for (int i = 0; i < pal.length; i++) {
                if (key.equals(pal[i] + "_" + family)) {
                    String next = pal[(i + 1) % pal.length] + "_" + family;
                    var block = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                            .getValue(net.minecraft.resources.Identifier
                                    .withDefaultNamespace(next));
                    if (block != null && block != net.minecraft.world.level.block.Blocks.AIR) {
                        // Stained glass panes keep their shape data.
                        BlockState newState = block.defaultBlockState();
                        BlockState old = level.getBlockState(pos);
                        for (var prop : newState.getProperties()) {
                            if (old.hasProperty(prop)) {
                                newState = copyProp(newState, old, prop);
                            }
                        }
                        level.setBlock(pos, newState, 3);
                    }
                    break;
                }
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState copyProp(BlockState to, BlockState from,
            net.minecraft.world.level.block.state.properties.Property prop) {
        return to.setValue(prop, from.getValue(prop));
    }
}

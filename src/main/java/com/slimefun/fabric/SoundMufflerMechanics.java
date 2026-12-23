package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * SoundMuffler addon: muffles sounds near placed {@code SOUND_MUFFLER}
 * blocks. Ports upstream SoundMufflerMachine + SoundMufflerListener
 * (https://github.com/Slimefun-Addon-Community/SoundMuffler):
 *
 * <ul>
 *   <li>A muffler covers an 8-block cube (Chebyshev distance) around itself.
 *   <li>Per-block state lives in {@link SlimefunStorage#machineState} under
 *       the standard {@code dim;x;y;z} key: {@code enabled} (default false)
 *       and {@code volume} (0-100, default 10). Volume 0 mutes, otherwise the
 *       sound packet's volume is replaced by volume/100.
 *   <li>Right-click opens the muffler menu (upstream BlockMenuPreset layout:
 *       slot 0 = volume, slot 8 = enable toggle). Sneak-right-click toggles
 *       {@code enabled} directly.
 * </ul>
 *
 * <p>The packet filter in {@code mixin.SoundPacketMixin} reads only the
 * volatile {@link #MUFFLERS} snapshot, so it is safe when {@code send()} runs
 * off the server thread; the snapshot is rebuilt from storage on the server
 * thread every {@link #REBUILD_TICKS} ticks.
 *
 * <p>Charge the local buffer from regulated capacitors before each machine tick.
 */
public final class SoundMufflerMechanics implements ModInitializer {

    private static final String ITEM_ID = "SOUND_MUFFLER";
    /** Upstream SoundMufflerMachine.DISTANCE. */
    private static final int RADIUS = 8;
    private static final int DEFAULT_VOLUME = 10;
    /** Bound on the tracked-muffler snapshot. */
    private static final int MAX_MUFFLERS = 512;
    private static final int REBUILD_TICKS = Electric.TICK_INTERVAL;

    /** An enabled muffler: cube center + volume percent. */
    private record Muffler(String dim, int x, int y, int z, int volume) {}

    /** Immutable snapshot consumed by the packet mixin; may be read off-thread. */
    private static volatile List<Muffler> MUFFLERS = List.of();
    private static MinecraftServer cachedServer;
    private static int lastRebuildTick = -1;

    @Override
    public void onInitialize() {
        // The default electric menu would otherwise intercept our volume controls.
        var phase = net.minecraft.resources.Identifier.parse("slimefun:muffler");
        UseBlockCallback.EVENT.addPhaseOrdering(phase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(phase, SoundMufflerMechanics::onUseBlock);
        ServerTickEvents.END_SERVER_TICK.register(SoundMufflerMechanics::tick);
    }

    /**
     * @return a negative value when the sound is not muffled; otherwise the
     *         replacement volume fraction (0.0 = cancel the packet, matching
     *         upstream's {@code volume == 0 -> setCancelled}).
     */
    public static float muffledVolume(ServerPlayer player, double x, double y, double z) {
        List<Muffler> mufflers = MUFFLERS;
        if (mufflers.isEmpty()) {
            return -1.0f;
        }
        String dim = player.level().dimension().identifier().toString();
        int bx = Mth.floor(x);
        int by = Mth.floor(y);
        int bz = Mth.floor(z);
        for (Muffler m : mufflers) {
            if (m.dim().equals(dim)
                    && Math.abs(m.x() - bx) <= RADIUS
                    && Math.abs(m.y() - by) <= RADIUS
                    && Math.abs(m.z() - bz) <= RADIUS) {
                return m.volume() / 100.0f;
            }
        }
        return -1.0f;
    }

    // ---------------- snapshot maintenance ----------------

    private static void tick(MinecraftServer server) {
        if (cachedServer != server) {
            cachedServer = server;
            lastRebuildTick = -1;
            MUFFLERS = List.of();
        }
        boolean advance = server.getTickCount() % REBUILD_TICKS == 0;
        if (lastRebuildTick < 0 || advance) {
            rebuild(server, advance);
        }
    }

    /** Applies menu/toggle changes at the next server tick. */
    private static void invalidate() {
        lastRebuildTick = -1;
    }

    static void rebuild(MinecraftServer server, boolean advance) {
        lastRebuildTick = server.getTickCount();
        SlimefunStorage storage = SlimefunStorage.get(server);
        List<Muffler> found = new ArrayList<>();
        for (String key0 : storage.keysWithId(ITEM_ID)) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key0)) continue;
            Map.Entry<String, String> e = Map.entry(key0, ITEM_ID);
            String[] p = e.getKey().split(";");
            if (p.length != 4) {
                continue;
            }
            String key = e.getKey();
            boolean loaded = false;
            for (var level : server.getAllLevels()) {
                if (level.dimension().identifier().toString().equals(p[0])) {
                    loaded = level.hasChunkAt(Electric.blockPos(key));
                    break;
                }
            }
            if (!loaded) continue;
            if (SlimefunCommands.tickSkipped(key) || SlimefunItems.disabledFor(server, ITEM_ID)
                    || !Addons.isEnabled("soundmuffler")) continue;
            CompoundTag state = storage.machineState(key);
            boolean enabled = state.getBooleanOr("enabled", false);
            var cfg = Electric.machine(ITEM_ID);
            int charge = storage.charge(key);
            if (advance) {
                if (charge < cfg.capacity()) {
                    for (String cap : ExtraToolsMechanics.networkCapacitors(storage.blockMap(), key)) {
                        int available = storage.charge(cap);
                        int moved = Math.min(available, cfg.capacity() - charge);
                        if (moved > 0) storage.setCharge(cap, available - moved);
                        charge += moved;
                        if (charge == cfg.capacity()) break;
                    }
                }
                if (enabled && charge > cfg.energy()) charge -= cfg.energy();
                if (charge != storage.charge(key)) storage.setCharge(key, charge);
            }
            if (!enabled || charge <= cfg.energy()) {
                continue;
            }
            try {
                found.add(new Muffler(p[0], Integer.parseInt(p[1]),
                        Integer.parseInt(p[2]), Integer.parseInt(p[3]),
                        state.getIntOr("volume", DEFAULT_VOLUME)));
            } catch (NumberFormatException ignored) {
                // malformed key cannot resolve to a position
            }
            if (found.size() >= MAX_MUFFLERS) {
                break;
            }
        }
        MUFFLERS = List.copyOf(found);
    }

    // ---------------- interaction ----------------

    private static InteractionResult onUseBlock(Player player, Level level,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        if (!ITEM_ID.equals(SlimefunBlocks.idAt(level, pos))) {
            return InteractionResult.PASS;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String key = level.dimension().identifier() + ";" + pos.getX() + ";"
                + pos.getY() + ";" + pos.getZ();
        CompoundTag state = storage.machineState(key);
        if (player.isSecondaryUseActive()) {
            // Sneak-right-click toggles without opening the menu.
            boolean enabled = !state.getBooleanOr("enabled", false);
            state.putBoolean("enabled", enabled);
            if (!state.contains("volume")) {
                state.putInt("volume", DEFAULT_VOLUME);
            }
            storage.touchMachines();
            invalidate();
            player.sendSystemMessage(Component.literal(
                    "Sound Muffler " + (enabled ? "enabled" : "disabled")));
            return InteractionResult.SUCCESS;
        }
        var definition = SlimefunItems.get(ITEM_ID);
        Component title = com.slimefun.fabric.ComputerGui.windowTitle("Sound Muffler", "machine", 1);
        serverPlayer.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new MufflerMenu(syncId, inv, storage, key), title));
        return InteractionResult.SUCCESS;
    }

    // ---------------- muffler menu ----------------

    /**
     * Upstream BlockMenuPreset: 9 slots, gray glass border on 1-7, slot 0 =
     * volume (L-click -10, R-click +10, shift = +/-1), slot 8 = enable toggle.
     */
    private static final class MufflerMenu extends AbstractContainerMenu {

        private final SimpleContainer view = new SimpleContainer(9);
        private final SlimefunStorage storage;
        private final String key;

        private MufflerMenu(int syncId, Inventory inv, SlimefunStorage storage,
                String key) {
            super(MenuType.GENERIC_9x1, syncId);
            this.storage = storage;
            this.key = key;
            rebuild();
            for (int i = 0; i < 9; i++) {
                addSlot(new DecoSlot(view, i, 0, 0));
            }
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    addSlot(new Slot(inv, col + row * 9 + 9, 0, 0));
                }
            }
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col, 0, 0));
            }
        }

        private static ItemStack named(ItemStack stack, String name, String... lore) {
            stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            if (lore.length > 0) {
                List<Component> lines = new ArrayList<>();
                for (String line : lore) {
                    lines.add(Component.literal(line));
                }
                stack.set(DataComponents.LORE, new ItemLore(lines));
            }
            return stack;
        }

        private void rebuild() {
            CompoundTag state = storage.machineState(key);
            int volume = state.getIntOr("volume", DEFAULT_VOLUME);
            boolean enabled = state.getBooleanOr("enabled", false);
            for (int i = 1; i <= 7; i++) {
                view.setItem(i, named(new ItemStack(Items.STAINED_GLASS_PANE.gray()), " "));
            }
            view.setItem(0, named(new ItemStack(Items.PAPER),
                    "Volume: " + volume,
                    "Valid value range: 0-100",
                    "L-click: -10",
                    "R-click: +10",
                    "With shift held: +/-1"));
            view.setItem(8, named(new ItemStack(enabled ? Items.REDSTONE : Items.GUNPOWDER),
                    "Enabled: " + (enabled ? "ON" : "OFF"),
                    "",
                    "> Click to toggle this machine"));
        }

        @Override
        public void clicked(int slotId, int button, ContainerInput type, Player player) {
            if (slotId < 0 || slotId >= 9) {
                super.clicked(slotId, button, type, player);
                return;
            }
            CompoundTag state = storage.machineState(key);
            if (slotId == 0) {
                int step = type == ContainerInput.QUICK_MOVE ? 1 : 10;
                int volume = Mth.clamp(state.getIntOr("volume", DEFAULT_VOLUME)
                        + (button == 1 ? step : -step), 0, 100);
                state.putInt("volume", volume);
                storage.touchMachines();
                invalidate();
            } else if (slotId == 8) {
                state.putBoolean("enabled", !state.getBooleanOr("enabled", false));
                storage.touchMachines();
                invalidate();
            }
            rebuild();
            broadcastChanges();
            // Resync the display slots so the client's predicted pickup does
            // not leave a ghost item on the cursor.
            this.sendAllDataToRemote();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            return ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(Player player) {
            return true;
        }

        private static final class DecoSlot extends Slot {
            DecoSlot(Container container, int slot, int x, int y) {
                super(container, slot, x, y);
            }

            @Override
            public boolean mayPickup(Player player) {
                return false;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }
        }
    }
}

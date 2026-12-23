package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * TranscEndence machine logic. The Oscillator and Zot Overloader have custom
 * tick/inventory behavior; Annihilator/Cycler/Stabilizer are represented by
 * the pack's electric machine recipe annotations. This class is a main
 * initializer and must be instantiated by the mod integrator.
 */
public final class TranscendenceMachines implements ModInitializer {
    public static final int OSCILLATOR_CHARGE = 128;
    public static final int OSCILLATOR_CAPACITY = 512;
    public static final int ANNIHILATOR_CHARGE = 256;
    public static final int ANNIHILATOR_CAPACITY = 1024;
    public static final int CYCLER_CHARGE = 256;
    public static final int CYCLER_CAPACITY = 1024;
    public static final int STABILIZER_CHARGE = 256;
    public static final int STABILIZER_CAPACITY = 1024;
    public static final int OVERLOADER_CHARGE = 1024;
    /** The upstream code uses 2048; its item lore erroneously says 1024. */
    public static final int OVERLOADER_CAPACITY = 2048;
    public static final int ZOT_CHARGE = 1000;
    public static final int POLARIZER_AFFINITY_CHANCE = 40;

    private static final int MAX_NETWORK_SIZE = 200;
    private static final Pattern ZOT_CHARGE_LINE = Pattern.compile("Charge: (\\d+)/1000");
    private static final Identifier MENU_PHASE =
            Identifier.fromNamespaceAndPath(SlimefunMod.MOD_ID, "transcendence_machine_menu");

    /** Shared across every oscillator, like QuirpOscillator's instance field. */
    private static int oscillatorDecrement = 20;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.addPhaseOrdering(
                MENU_PHASE, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(MENU_PHASE, (player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (!"QUIRP_OSCILLATOR".equals(id) && !"ZOT_OVERLOADER".equals(id)) {
                return InteractionResult.PASS;
            }
            if (!Researches.isUnlocked(player, id)) {
                return InteractionResult.PASS;
            }
            if (SlimefunItems.disabledFor(level.getServer(), id)) {
                return InteractionResult.FAIL;
            }
            String key = Electric.posKey(level.dimension().identifier().toString(), hit.getBlockPos());
            var def = SlimefunItems.get(id);
            TranscendenceMachinesMenu.open(player, key, id,
                    def != null ? def.name().getString() : id);
            return InteractionResult.FAIL;
        });
        ServerTickEvents.END_SERVER_TICK.register(TranscendenceMachines::tick);
    }

    public static String key(ServerLevel level, BlockPos pos) {
        return Electric.posKey(level.dimension().identifier().toString(), pos);
    }

    /** QuirpOscillator.uniqueTick: 1 wraps to 10, otherwise decrement by one. */
    public static int nextOscillatorDecrement(int current) {
        return current == 1 ? 10 : current - 1;
    }

    /** A block tick produces only when the shared decrement is exactly ten. */
    public static boolean oscillatorProduces(int decrementAfterUniqueTick) {
        return decrementAfterUniqueTick == 10;
    }

    /** Upstream default-config chances, ordered up/down/left/right. */
    public static int[] oscillatorChances(ItemStack polarizer) {
        String id = SlimefunItems.idOf(polarizer);
        int high = POLARIZER_AFFINITY_CHANCE;
        if ("VERTICAL_POLARIZER".equals(id)) {
            return new int[] {high, high, 50 - high, 50 - high};
        }
        if ("HORIZONTAL_POLARIZER".equals(id)) {
            return new int[] {50 - high, 50 - high, high, high};
        }
        return new int[] {25, 25, 25, 25};
    }

    /** Deterministic form of QuirpOscillator.getQuirp for a roll in [0,100). */
    public static ItemStack oscillatorOutput(int roll, ItemStack polarizer) {
        int[] chances = oscillatorChances(polarizer);
        String[] ids = {"QUIRP_UP", "QUIRP_DOWN", "QUIRP_LEFT", "QUIRP_RIGHT"};
        int accrued = 0;
        for (int i = 0; i < chances.length; i++) {
            accrued += chances[i];
            if (roll < accrued) {
                return SlimefunItems.stack(ids[i]);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Exact recipe result lookup for the three upstream AContainer machines. */
    public static ItemStack process(String machine, ItemStack first, ItemStack second,
            int availableCharge) {
        int cost = switch (machine) {
            case "QUIRP_ANNIHILATOR" -> ANNIHILATOR_CHARGE;
            case "QUIRP_CYCLER" -> CYCLER_CHARGE;
            case "STABILIZER" -> STABILIZER_CHARGE;
            default -> throw new IllegalArgumentException("Unknown machine " + machine);
        };
        if (availableCharge < cost || first.isEmpty()) {
            return ItemStack.EMPTY;
        }
        String a = SlimefunItems.idOf(first);
        String b = SlimefunItems.idOf(second);
        String out = switch (machine) {
            case "QUIRP_ANNIHILATOR" -> (("QUIRP_UP".equals(a) && "QUIRP_DOWN".equals(b))
                    || ("QUIRP_DOWN".equals(a) && "QUIRP_UP".equals(b))
                    || ("QUIRP_LEFT".equals(a) && "QUIRP_RIGHT".equals(b))
                    || ("QUIRP_RIGHT".equals(a) && "QUIRP_LEFT".equals(b))) ? "QUIRPCONDENSATE" : null;
            case "QUIRP_CYCLER" -> switch (a) {
                case "QUIRP_UP" -> "QUIRP_RIGHT";
                case "QUIRP_RIGHT" -> "QUIRP_DOWN";
                case "QUIRP_DOWN" -> "QUIRP_LEFT";
                case "QUIRP_LEFT" -> "QUIRP_UP";
                default -> null;
            };
            case "STABILIZER" -> "QUIRPCONDENSATE".equals(b) ? switch (a) {
                case "UNSTABLEINGOT" -> "UNSTABLEINGOT2";
                case "UNSTABLEINGOT2" -> "UNSTABLEINGOT3";
                case "UNSTABLEINGOT3" -> "UNSTABLEINGOT4";
                case "UNSTABLEINGOT4" -> "STABLEINGOT";
                default -> null;
            } : null;
            default -> null;
        };
        return out == null ? ItemStack.EMPTY : SlimefunItems.stack(out);
    }

    /** 1 matching-spin quirp per zot charge, otherwise 16 (upstream inpRemoveCalc). */
    public static int overloaderInputCost(String inputSpin, String zotSpin) {
        return inputSpin != null && inputSpin.equals(zotSpin) ? 1 : 16;
    }

    public static String spin(String item) {
        if (item == null) {
            return null;
        }
        for (String s : List.of("UP", "DOWN", "LEFT", "RIGHT")) {
            if (item.equals("QUIRP_" + s) || item.equals("ZOT_" + s)
                    || item.equals("ZOT_" + s + "_2")) {
                return s;
            }
        }
        return null;
    }

    /** Read the zot charge solely from its visible lore, per the vanilla-client rule. */
    public static int zotCharge(ItemStack zot) {
        ItemLore lore = zot.get(DataComponents.LORE);
        if (lore == null) {
            return 0;
        }
        for (Component line : lore.lines()) {
            Matcher matcher = ZOT_CHARGE_LINE.matcher(line.getString());
            if (matcher.find()) {
                return Integer.parseInt(matcher.group(1));
            }
        }
        return 0;
    }

    /** Rewrite the visible upstream "Charge: n/1000" lore line. */
    public static void setZotCharge(ItemStack zot, int charge) {
        List<Component> lines = new ArrayList<>();
        ItemLore lore = zot.get(DataComponents.LORE);
        if (lore != null) {
            lines.addAll(lore.lines());
        }
        Component replacement = Component.literal("Charge: ").withColor(0xAAAAAA)
                .append(Component.literal(charge + "/1000").withColor(0xFFFF55));
        boolean replaced = false;
        for (int i = 0; i < lines.size(); i++) {
            if (ZOT_CHARGE_LINE.matcher(lines.get(i).getString()).find()) {
                lines.set(i, replacement);
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            lines.add(replacement);
        }
        zot.set(DataComponents.LORE, new ItemLore(lines));
    }

    public record OverloaderStep(ItemStack zot, ItemStack input) {}

    /**
     * One upstream ZotOverloader processing step. The input stack passed in is
     * consumed; the returned zot becomes its red {@code _2} form at 1000.
     */
    public static OverloaderStep overloaderStep(ItemStack zot, ItemStack input) {
        String zotId = SlimefunItems.idOf(zot);
        String inputId = SlimefunItems.idOf(input);
        if (zotId == null || inputId == null || zot.getCount() != 1
                || !zotId.startsWith("ZOT_") || zotId.endsWith("_2")
                || !inputId.startsWith("QUIRP_")) {
            return null;
        }
        String zotSpin = spin(zotId);
        String inputSpin = spin(inputId);
        if (zotSpin == null || inputSpin == null) {
            return null;
        }
        int charge = zotCharge(zot);
        if (charge >= ZOT_CHARGE) {
            return null;
        }
        int cost = overloaderInputCost(inputSpin, zotSpin);
        if (input.getCount() < cost) {
            return null;
        }

        input.shrink(cost);
        int nextCharge = charge + 1;
        ItemStack newZot;
        if (nextCharge == ZOT_CHARGE) {
            newZot = SlimefunItems.stack("ZOT_" + zotSpin + "_2");
        } else {
            newZot = zot.copy();
            setZotCharge(newZot, nextCharge);
        }
        return new OverloaderStep(newZot, input);
    }

    // ---------------- runtime ticking ----------------

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % Electric.TICK_INTERVAL != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        boolean oscillatorUniqueTicked = false;
        java.util.List<String> tickKeys = new java.util.ArrayList<>();
        tickKeys.addAll(storage.keysWithId("QUIRP_OSCILLATOR"));
        tickKeys.addAll(storage.keysWithId("ZOT_OVERLOADER"));
        for (String tickKey : tickKeys) {
            if (!com.slimefun.fabric.ChunkGate.isLoaded(server, tickKey)) continue;
            Map.Entry<String, String> entry = null;
            String id = null;
            {
                // per-id indexed scan: keysWithId keys carry the dim;x;y;z of each
                // tracked oscillator/overloader, so recover the id from membership
                boolean osc = storage.keysWithId("QUIRP_OSCILLATOR").contains(tickKey);
                id = osc ? "QUIRP_OSCILLATOR" : "ZOT_OVERLOADER";
                entry = Map.entry(tickKey, id);
            }
            boolean oscillator = "QUIRP_OSCILLATOR".equals(id);
            boolean overloader = "ZOT_OVERLOADER".equals(id);
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null || !level.isLoaded(Electric.blockPos(entry.getKey()))) {
                continue;
            }
            if (oscillator && !oscillatorUniqueTicked) {
                oscillatorDecrement = nextOscillatorDecrement(oscillatorDecrement);
                oscillatorUniqueTicked = true;
            }
            if (SlimefunItems.disabledFor(server, id)
                    || SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            CompoundTag state = storage.machineState(entry.getKey());
            if (oscillator) {
                tickOscillator(storage, blocks, level, entry.getKey(), state, oscillatorDecrement);
            } else {
                tickOverloader(storage, blocks, level, entry.getKey(), state);
            }
        }
    }

    private static void tickOscillator(SlimefunStorage storage, Map<String, String> blocks,
            ServerLevel level, String pos, CompoundTag state, int decrement) {
        if (!level.dimension().equals(Level.END) || !oscillatorProduces(decrement)) {
            return;
        }
        ItemStack output = oscillatorOutput(level.getRandom().nextInt(100),
                slot(state, "polarizer", 0));
        if (output.isEmpty() || !fitsOscillatorOutput(state, output)
                || !drain(storage, blocks, pos, OSCILLATOR_CHARGE)) {
            return;
        }
        pushOscillatorOutput(state, output);
        storage.touchMachines();
    }

    /** Output slots 24/25, stored as out[0]/out[1]. */
    public static boolean fitsOscillatorOutput(CompoundTag state, ItemStack output) {
        for (int i = 0; i < 2; i++) {
            ItemStack current = slot(state, "out", i);
            if (current.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(current, output)
                    && current.getCount() + output.getCount() <= current.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private static void pushOscillatorOutput(CompoundTag state, ItemStack output) {
        for (int i = 0; i < 2; i++) {
            ItemStack current = slot(state, "out", i);
            if (current.isEmpty()) {
                writeSlot(state, "out", i, output);
                return;
            }
            if (ItemStack.isSameItemSameComponents(current, output)
                    && current.getCount() + output.getCount() <= current.getMaxStackSize()) {
                current.grow(output.getCount());
                writeSlot(state, "out", i, current);
                return;
            }
        }
    }

    private static void tickOverloader(SlimefunStorage storage, Map<String, String> blocks,
            ServerLevel level, String pos, CompoundTag state) {
        if (!level.dimension().equals(Level.END)) {
            return;
        }
        ItemStack zot = slot(state, "zot", 0);
        if (zotCharge(zot) >= ZOT_CHARGE) {
            return;
        }
        for (int inputIndex = 0; inputIndex < 4; inputIndex++) {
            ItemStack input = slot(state, "in", inputIndex);
            String inputId = SlimefunItems.idOf(input);
            if (inputId == null || !inputId.startsWith("QUIRP_")) {
                continue;
            }
            OverloaderStep step = overloaderStep(zot.copy(), input.copy());
            if (step != null && drain(storage, blocks, pos, OVERLOADER_CHARGE)) {
                writeSlot(state, "zot", 0, step.zot());
                writeSlot(state, "in", inputIndex, step.input());
                storage.touchMachines();
            }
            break;
        }
    }

    // ---------------- inventory/state helpers ----------------

    public static ItemStack slot(CompoundTag state, String section, int index) {
        ListTag list = state.getListOrEmpty(section);
        return index < list.size() ? Electric.decodeStack(list.getCompoundOrEmpty(index)) : ItemStack.EMPTY;
    }

    public static void writeSlot(CompoundTag state, String section, int index, ItemStack stack) {
        ListTag list = state.getListOrEmpty(section);
        while (list.size() <= index) {
            list.add(new CompoundTag());
        }
        list.set(index, Electric.encodeStack(stack));
        state.put(section, list);
    }

    // ---------------- energy-network bridge ----------------

    /** Drain from the capacitor pool of this machine's bounded six-directional net. */
    private static boolean drain(SlimefunStorage storage, Map<String, String> blocks,
            String pos, int amount) {
        List<String> capacitors = networkCapacitors(blocks, pos);
        int available = 0;
        for (String capacitor : capacitors) {
            available += storage.charge(capacitor);
            if (available >= amount) {
                break;
            }
        }
        if (available < amount) {
            return false;
        }
        int remaining = amount;
        for (String capacitor : capacitors) {
            int charge = storage.charge(capacitor);
            int used = Math.min(charge, remaining);
            if (used > 0) {
                storage.setCharge(capacitor, charge - used);
                remaining -= used;
            }
            if (remaining == 0) {
                return true;
            }
        }
        return false;
    }

    private static List<String> networkCapacitors(Map<String, String> blocks, String start) {
        Set<String> electrical = new HashSet<>();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            if (Electric.isElectric(entry.getValue()) || isCustomConsumer(entry.getValue())) {
                electrical.add(entry.getKey());
            }
        }
        Set<String> capacitorIds = SlimefunData.electric == null
                || !SlimefunData.electric.has("capacitors")
                ? Set.of() : SlimefunData.electric.getAsJsonObject("capacitors").keySet();
        ArrayDeque<String> queue = new ArrayDeque<>(List.of(start));
        Set<String> seen = new HashSet<>(Set.of(start));
        List<String> capacitors = new ArrayList<>();
        boolean hasRegulator = false;
        while (!queue.isEmpty() && seen.size() <= MAX_NETWORK_SIZE) {
            String current = queue.removeFirst();
            String id = blocks.get(current);
            if ("ENERGY_REGULATOR".equals(id)) {
                hasRegulator = true;
            }
            if (capacitorIds.contains(id)) {
                capacitors.add(current);
            }
            for (String neighbor : neighbors(current)) {
                if (electrical.contains(neighbor) && seen.add(neighbor)) {
                    queue.addLast(neighbor);
                }
            }
        }
        return hasRegulator && seen.size() <= MAX_NETWORK_SIZE ? capacitors : List.of();
    }

    private static boolean isCustomConsumer(String id) {
        return "QUIRP_OSCILLATOR".equals(id) || "ZOT_OVERLOADER".equals(id);
    }

    private static String[] neighbors(String key) {
        int separator = key.indexOf(';');
        String dimension = key.substring(0, separator);
        String[] coordinates = key.substring(separator + 1).split(";");
        int x = Integer.parseInt(coordinates[0]);
        int y = Integer.parseInt(coordinates[1]);
        int z = Integer.parseInt(coordinates[2]);
        int[][] offsets = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        String[] out = new String[6];
        for (int i = 0; i < 6; i++) {
            out[i] = dimension + ";" + (x + offsets[i][0]) + ";" + (y + offsets[i][1])
                    + ";" + (z + offsets[i][2]);
        }
        return out;
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        ResourceKey<Level> resourceKey = ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, Identifier.parse(dim));
        return server.getLevel(resourceKey);
    }
}

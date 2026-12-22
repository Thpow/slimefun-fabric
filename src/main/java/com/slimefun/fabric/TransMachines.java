package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * Source-backed TranscEndence machine behaviors that are not static recipe
 * tables (github.com/Sfiguz7/TranscEndence):
 *
 * <ul>
 *   <li>Quirp Oscillator — End-only. Every 10 Slimefun ticks (5 s, upstream's
 *       global decrement cycle ported per-block) it emits one random quirp for
 *       128 J. Spin chances default to 25/25/25/25 (up/down/left/right); a
 *       vertical polarizer in an input slot affines them to 40/40/10/10, a
 *       horizontal polarizer to 10/10/40/40 (upstream polarizer-affinity-chance
 *       40). Nothing is produced (and no energy drawn) while the output slots
 *       cannot fit the quirp.</li>
 *   <li>Zot Overloader — End-only. A single zot (amount 1) in an input slot is
 *       charged one point per Slimefun tick for 1024 J, consuming quirps from
 *       the other input: 1 quirp of the same spin or 16 quirps of any other
 *       spin per point (upstream inpRemoveCalc). The charge is visible item
 *       lore ("Charge: N/1000"); at 1000 points (upstream zot-required-charge)
 *       the zot becomes its tier-2 counterpart. Like upstream, only the first
 *       valid quirp slot is considered per tick and an insufficient stack
 *       stalls the charge.</li>
 * </ul>
 *
 * <p>The annihilator/cycler/stabilizer are standard electric machines driven
 * by {@code machineConfig}/{@code machineRecipes} in transcendence.json
 * (upstream: 1024 J capacity, 256 J/t, 8 s crafts).
 *
 * <p>Energy is drawn from the machine's own EnergyNet capacitor pool (bounded
 * BFS, regulator required) exactly like DynaTechMechanics. GUI layout
 * deviation: upstream's custom chest menus become the standard 2-input/6-output
 * machine menu; the polarizer or zot+quirps share the two input slots.
 *
 * <p>Wiring: needs {@code new TransMachines().onInitialize();} in SlimefunMod
 * (integrator-owned file).
 */
public final class TransMachines implements ModInitializer {

    private static final String OSCILLATOR = "QUIRP_OSCILLATOR";
    private static final String OVERLOADER = "ZOT_OVERLOADER";
    private static final Set<String> TICKED = Set.of(OSCILLATOR, OVERLOADER);

    private static final int OSCILLATOR_ENERGY = 128;   // upstream ENERGY_CONSUMPTION
    private static final int OSCILLATOR_PERIOD = 10;    // upstream decrement reset cycle
    private static final int OVERLOADER_ENERGY = 1024;  // upstream ENERGY_CONSUMPTION
    private static final int REQUIRED_CHARGE = 1000;    // upstream zot-required-charge
    private static final int AFFINITY = 40;             // upstream polarizer-affinity-chance
    private static final int MAX_NETWORK_SIZE = 200;

    private static final String[] QUIRPS = {"QUIRP_UP", "QUIRP_DOWN", "QUIRP_LEFT", "QUIRP_RIGHT"};
    private static final Set<String> ZOTS = Set.of("ZOT_UP", "ZOT_DOWN", "ZOT_LEFT", "ZOT_RIGHT");
    private static final String CHARGE_PREFIX = "Charge: ";

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % Electric.TICK_INTERVAL == 0) {
                tickMachines(server);
            }
        });
    }

    private static void tickMachines(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            String id = entry.getValue();
            if (!TICKED.contains(id) || !Addons.isEnabled("transcendence")
                    || SlimefunItems.disabledFor(server, id)
                    || SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null) {
                continue;
            }
            BlockPos pos = Electric.blockPos(entry.getKey());
            if (!level.hasChunkAt(pos) || !id.equals(SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            CompoundTag state = storage.machineState(entry.getKey());
            if (OSCILLATOR.equals(id)) {
                tickOscillator(storage, blocks, entry.getKey(), level, state);
            } else {
                tickOverloader(storage, blocks, entry.getKey(), level, state);
            }
            storage.touchMachines();
        }
    }

    // ================= Quirp Oscillator =================

    /**
     * Upstream QuirpOscillator.tick: End-only; acts once per decrement cycle
     * (10 machine ticks). 128 J per emitted quirp; output must fit first.
     */
    public static void tickOscillator(SlimefunStorage storage, Map<String, String> blocks,
            String key, ServerLevel level, CompoundTag state) {
        if (!level.dimension().equals(Level.END)) {
            return;
        }
        int cadence = state.getIntOr("osc_cadence", 0) + 1;
        if (cadence < OSCILLATOR_PERIOD) {
            state.putInt("osc_cadence", cadence);
            return;
        }
        state.putInt("osc_cadence", 0);

        ItemStack output = SlimefunItems.stack(pickQuirp(state));
        if (output.isEmpty() || !fitsOutput(state, output)) {
            return;
        }
        if (!drain(storage, blocks, key, OSCILLATOR_ENERGY)) {
            return;
        }
        pushOutput(state, output);
    }

    /** Weighted spin pick: vertical polarizer boosts up/down, horizontal
     *  boosts left/right (upstream Polarizer.getPolarizedChances). */
    static String pickQuirp(CompoundTag state) {
        int[] chances = {25, 25, 25, 25};
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            String id = SlimefunItems.idOf(Electric.decodeStack(inv.getCompoundOrEmpty(i)));
            if ("VERTICAL_POLARIZER".equals(id)) {
                chances = new int[] {AFFINITY, AFFINITY, 50 - AFFINITY, 50 - AFFINITY};
                break;
            }
            if ("HORIZONTAL_POLARIZER".equals(id)) {
                chances = new int[] {50 - AFFINITY, 50 - AFFINITY, AFFINITY, AFFINITY};
                break;
            }
        }
        int roll = ThreadLocalRandom.current().nextInt(100);
        int accrued = 0;
        for (int i = 0; i < QUIRPS.length; i++) {
            accrued += chances[i];
            if (roll < accrued) {
                return QUIRPS[i];
            }
        }
        return QUIRPS[0]; // never reached: chances sum to 100
    }

    // ================= Zot Overloader =================

    /**
     * Upstream ZotOverloader.tick: End-only; one charge point per machine tick
     * for 1024 J, consuming 1 same-spin or 16 off-spin quirps. Charge lives in
     * visible lore; at the required charge the zot becomes tier-2.
     */
    public static void tickOverloader(SlimefunStorage storage, Map<String, String> blocks,
            String key, ServerLevel level, CompoundTag state) {
        if (!level.dimension().equals(Level.END)) {
            return;
        }
        ListTag inv = state.getListOrEmpty("in");

        int zotSlot = -1;
        ItemStack zot = ItemStack.EMPTY;
        String zotId = null;
        for (int i = 0; i < inv.size(); i++) {
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            String id = SlimefunItems.idOf(s);
            if (id != null && ZOTS.contains(id) && s.getCount() == 1) {
                zotSlot = i;
                zot = s;
                zotId = id;
                break;
            }
        }
        if (zotSlot < 0) {
            return;
        }
        int charge = zotCharge(zot);
        if (charge >= REQUIRED_CHARGE) {
            return;
        }

        // First valid quirp input slot only (upstream breaks after the first).
        int inputSlot = -1;
        ItemStack input = ItemStack.EMPTY;
        String inputId = null;
        for (int i = 0; i < inv.size(); i++) {
            if (i == zotSlot) {
                continue;
            }
            ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            String id = SlimefunItems.idOf(s);
            if (id != null && isQuirp(id)) {
                inputSlot = i;
                input = s;
                inputId = id;
                break;
            }
        }
        if (inputSlot < 0) {
            return;
        }
        // upstream inpRemoveCalc: 1:1 same spin, 16:1 different spin
        int needed = inputId.substring("QUIRP_".length())
                .equals(zotId.substring("ZOT_".length())) ? 1 : 16;
        if (input.getCount() < needed) {
            return;
        }
        if (!drain(storage, blocks, key, OVERLOADER_ENERGY)) {
            return;
        }

        charge++;
        input.shrink(needed);
        writeSlot(inv, inputSlot, input);
        if (charge >= REQUIRED_CHARGE) {
            ItemStack charged = SlimefunItems.stack(zotId + "_2");
            writeSlot(inv, zotSlot, charged);
        } else {
            upsertLoreLine(zot, CHARGE_PREFIX,
                    CHARGE_PREFIX + charge + "/" + REQUIRED_CHARGE);
            writeSlot(inv, zotSlot, zot);
        }
        state.put("in", inv);
    }

    private static boolean isQuirp(String id) {
        for (String q : QUIRPS) {
            if (q.equals(id)) {
                return true;
            }
        }
        return false;
    }

    static int zotCharge(ItemStack zot) {
        for (Component line : zot.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(CHARGE_PREFIX)) {
                String value = text.substring(CHARGE_PREFIX.length()).split("/", 2)[0].trim();
                try {
                    return Math.max(0, Integer.parseInt(value));
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    // ================= inventory helpers =================

    /** menu.fits on the 6 output slots: empty slot or mergeable stack. */
    private static boolean fitsOutput(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i))
                    : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() + stack.getCount() <= 64) {
                return true;
            }
        }
        return false;
    }

    private static void pushOutput(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i))
                    : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                writeSlot(out, i, stack);
                state.put("out", out);
                return;
            }
            if (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() + stack.getCount() <= 64) {
                cur.grow(stack.getCount());
                writeSlot(out, i, cur);
                state.put("out", out);
                return;
            }
        }
    }

    private static void writeSlot(ListTag list, int i, ItemStack stack) {
        while (list.size() <= i) {
            list.add(new CompoundTag());
        }
        list.set(i, Electric.encodeStack(stack));
    }

    private static void upsertLoreLine(ItemStack stack, String prefix, String line) {
        List<Component> lore = new ArrayList<>(
                stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.removeIf(l -> l.getString().startsWith(prefix));
        if (line != null) {
            lore.add(Component.literal(line));
        }
        stack.set(DataComponents.LORE, new ItemLore(lore));
    }

    // ================= energy net (same bounded walk as DynaTechMechanics) =================

    /** Drains {@code amount} from the capacitor pool of pos's net. */
    private static boolean drain(SlimefunStorage storage, Map<String, String> blocks,
            String pos, int amount) {
        if (amount <= 0) {
            return true;
        }
        List<String> capacitors = networkCapacitors(blocks, pos);
        int available = 0;
        for (String cap : capacitors) {
            available += storage.charge(cap);
            if (available >= amount) {
                break;
            }
        }
        if (available < amount) {
            return false;
        }
        int remaining = amount;
        for (String cap : capacitors) {
            int charge = storage.charge(cap);
            int used = Math.min(charge, remaining);
            if (used > 0) {
                storage.setCharge(cap, charge - used);
                remaining -= used;
            }
            if (remaining == 0) {
                break;
            }
        }
        return true;
    }

    private static List<String> networkCapacitors(Map<String, String> blocks, String start) {
        Set<String> electrical = new HashSet<>();
        for (Map.Entry<String, String> entry : blocks.entrySet()) {
            if (Electric.isElectric(entry.getValue())) {
                electrical.add(entry.getKey());
            }
        }
        Set<String> capacitorIds = SlimefunData.electric.getAsJsonObject("capacitors").keySet();
        Set<String> seen = new HashSet<>();
        List<String> result = new ArrayList<>();
        Deque<String> queue = new ArrayDeque<>(List.of(start));
        seen.add(start);
        boolean hasRegulator = false;
        while (!queue.isEmpty() && seen.size() <= MAX_NETWORK_SIZE) {
            String current = queue.removeFirst();
            String id = blocks.get(current);
            if ("ENERGY_REGULATOR".equals(id)) {
                hasRegulator = true;
            }
            if (capacitorIds.contains(id)) {
                result.add(current);
            }
            for (String neighbor : neighbors(current)) {
                if (electrical.contains(neighbor) && seen.add(neighbor)) {
                    queue.addLast(neighbor);
                }
            }
        }
        return hasRegulator && seen.size() <= MAX_NETWORK_SIZE ? result : List.of();
    }

    private static String[] neighbors(String key) {
        int s = key.indexOf(';');
        String dim = key.substring(0, s);
        String[] p = key.substring(s + 1).split(";");
        int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]), z = Integer.parseInt(p[2]);
        String[] out = new String[6];
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int i = 0; i < 6; i++) {
            out[i] = Electric.posKey(dim, new BlockPos(x + d[i][0], y + d[i][1], z + d[i][2]));
        }
        return out;
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.contains(";") ? key.substring(0, key.indexOf(';')) : key;
        try {
            var dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    Identifier.parse(dim));
            return server.getLevel(dimension);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}

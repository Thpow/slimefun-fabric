package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.item.Gadgets;
import java.util.*;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

public final class InfinityExpansionMechanics implements net.fabricmc.api.ModInitializer {
    static final String FORGE = "INFINITY_FORGE";
    static final int COST = 10_000_000;

    @Override
    public void onInitialize() {
        register();
        registerPoweredBedrock();
        new InfinityGearMechanics().onInitialize();
    }

    /** Upstream PoweredBedrock: block becomes bedrock while charge >= 10000 per slimefun
     *  tick (deducted each tick), reverts to netherite block when starved. */
    private static void registerPoweredBedrock() {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            var storage = com.slimefun.fabric.SlimefunStorage.get(server);
            for (String key : storage.keysWithId("POWERED_BEDROCK")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                String[] p = key.split(";");
                if (p.length != 4) continue;
                var level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.DIMENSION,
                        net.minecraft.resources.Identifier.parse(p[0])));
                if (level == null) continue;
                var pos = new net.minecraft.core.BlockPos(
                        Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                if (!level.hasChunkAt(pos)) continue;
                long charge = storage.charge(key);
                var current = level.getBlockState(pos);
                if (charge >= 10000) {
                    storage.setCharge(key, charge - 10000);
                    if (!current.is(net.minecraft.world.level.block.Blocks.BEDROCK)) {
                        level.setBlock(pos, net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState(), 3);
                    }
                } else if (!current.is(net.minecraft.world.level.block.Blocks.NETHERITE_BLOCK)) {
                    level.setBlock(pos, net.minecraft.world.level.block.Blocks.NETHERITE_BLOCK.defaultBlockState(), 3);
                }
            }
        });
    }

    public static void register() {
        // Before Electric.init snapshots the merged config (legacy pack has 12000 J / 10).
        var quarry = SlimefunData.electric.getAsJsonObject("machineConfig").getAsJsonObject("INFINITY_QUARRY");
        quarry.addProperty("capacity", 36000);
        quarry.addProperty("energy", 36000);
        quarry.addProperty("speed", 64);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(level instanceof ServerLevel world) || player.isSpectator()) return InteractionResult.PASS;
            var pos = hit.getBlockPos();
            String id = SlimefunBlocks.idAt(level, pos);
            if (id == null) return InteractionResult.PASS;
            if (ASSEMBLY.equals(id)) {
                if (!SlimefunItems.disabledFor(world.getServer(), id)) {
                    GalactifunAssembly.open(player,
                            com.slimefun.fabric.electric.Electric.posKey(
                                    world.dimension().identifier().toString(), pos), id);
                }
                return InteractionResult.FAIL;
            }
            if (!customMenu(id)) return InteractionResult.PASS;
            if (!SlimefunItems.disabledFor(world.getServer(), id)) InfinityMenu.open(player, pos, id);
            return InteractionResult.FAIL;
        });
    }

    static final String ASSEMBLY = "GF_ASSEMBLY_TABLE";

    static boolean customMenu(String id) {
        return FORGE.equals(id) || QUARRIES.containsKey(id) || id.equals("SINGULARITY_CONSTRUCTOR")
                || id.equals("INFINITY_CONSTRUCTOR");
    }

    public static boolean handles(String id) {
        return customMenu(id) || id.equals("ADVANCED_CHARGER") || id.equals("INFINITY_CHARGER");
    }

    static JsonObject book() {
        return book(FORGE);
    }

    static JsonObject book(String id) {
        var item = SlimefunData.items.getAsJsonObject(id);
        return item == null ? null : item.getAsJsonObject("infinityWorkbench");
    }

    static void validate(String id, JsonObject book) {
        if ((!FORGE.equals(id) && !ASSEMBLY.equals(id)) || book == null) throw new IllegalArgumentException("expected on " + FORGE);
        var key = book.getAsJsonObject("key");
        var recipes = book.getAsJsonObject("recipes");
        if (recipes.size() == 0) throw new IllegalArgumentException("empty recipes");
        for (var entry : key.entrySet()) {
            String ref = entry.getValue().getAsString();
            if (!entry.getKey().matches("[a-zA-Z0-9]") || (ref.startsWith("minecraft:")
                    ? !BuiltInRegistries.ITEM.containsKey(Identifier.parse(ref)) || ref.equals("minecraft:air")
                    : SlimefunItems.get(ref) == null)) throw new IllegalArgumentException(entry.toString());
        }
        Set<String> seen = new HashSet<>();
        for (var entry : recipes.entrySet()) {
            String shape = entry.getValue().getAsString();
            if (SlimefunItems.get(entry.getKey()) == null || !shape.matches("(?:[a-zA-Z0-9.]{6} ){5}[a-zA-Z0-9.]{6}")
                    || !seen.add(shape) || shape.replace(".", "").isBlank()) throw new IllegalArgumentException(entry.toString());
            for (char c : shape.toCharArray()) {
                if (c != '.' && c != ' ' && !key.has(String.valueOf(c))) throw new IllegalArgumentException("unknown " + c);
            }
        }
    }

    private static String identity(ItemStack stack) {
        if (stack.isEmpty()) return "";
        String id = SlimefunItems.idOf(stack);
        return id != null ? id : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    static ItemStack read(CompoundTag state, String section, int i) {
        return Electric.decodeStack(state.getListOrEmpty(section).getCompoundOrEmpty(i));
    }

    static void write(CompoundTag state, String section, int i, ItemStack stack) {
        var list = state.getListOrEmpty(section);
        while (list.size() <= i) list.add(new CompoundTag());
        list.set(i, Electric.encodeStack(stack));
        state.put(section, list);
    }

    private static boolean push(CompoundTag state, ItemStack result, int slots) {
        for (int i = 0; i < slots; i++) {
            ItemStack old = read(state, "out", i);
            if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, result)) continue;
            int count = Math.min(result.getCount(), result.getMaxStackSize() - old.getCount());
            if (count <= 0) continue;
            write(state, "out", i, result.copyWithCount(old.getCount() + count));
            result.shrink(count);
            if (result.isEmpty()) return true;
        }
        return false;
    }

    static boolean craft(CompoundTag state) {
        return craft(state, FORGE);
    }

    static boolean craft(CompoundTag state, String id) {
        if (state.getIntOr("joules", 0) < COST) return false;
        var book = book(id);
        if (book == null) return false;
        var key = book.getAsJsonObject("key");
        ItemStack[] grid = new ItemStack[36];
        for (int i = 0; i < 36; i++) grid[i] = read(state, "in", i);
        recipes: for (var recipe : book.getAsJsonObject("recipes").entrySet()) {
            String shape = recipe.getValue().getAsString().replace(" ", "");
            for (int i = 0; i < 36; i++) {
                char c = shape.charAt(i);
                String expected = c == '.' ? "" : key.get(String.valueOf(c)).getAsString();
                if (!expected.equals(identity(grid[i]))) continue recipes;
            }
            if (!push(state, SlimefunItems.stack(recipe.getKey()), 1)) return false;
            for (int i = 0; i < 36; i++) {
                if (grid[i].isEmpty()) continue;
                grid[i].shrink(1);
                write(state, "in", i, grid[i]);
            }
            state.putInt("joules", 0);
            return true;
        }
        return false;
    }

    // Quarries.setup builds one weighted pool in order: coal twice, then the
    // enabled overworld ores; quartz/netherite/netherrack are appended before
    // Advanced, and coal is appended before Void and Infinity. The default
    // upstream config enables each resource below.
    private static final Item[] ORES = {Items.COAL, Items.COAL, Items.IRON_INGOT, Items.GOLD_INGOT,
            Items.COPPER_INGOT, Items.COPPER_INGOT, Items.REDSTONE, Items.LAPIS_LAZULI, Items.EMERALD,
            Items.DIAMOND, Items.QUARTZ, Items.NETHERITE_INGOT, Items.NETHERRACK, Items.NETHERRACK,
            Items.COAL, Items.COAL};
    private record Quarry(int chance, int pool) {}
    private static final Map<String, Quarry> QUARRIES = Map.of("BASIC_QUARRY", new Quarry(6, 10),
            "ADVANCED_QUARRY", new Quarry(4, 14), "VOID_QUARRY", new Quarry(2, 15),
            "INFINITY_QUARRY", new Quarry(1, 16));
    private static final Map<String, Item> OSCILLATORS = Map.of("QUARRY_OSCILLATOR_DIAMOND", Items.DIAMOND,
            "QUARRY_OSCILLATOR_REDSTONE", Items.REDSTONE, "QUARRY_OSCILLATOR_LAPIS_LAZULI", Items.LAPIS_LAZULI,
            "QUARRY_OSCILLATOR_QUARTZ", Items.QUARTZ, "QUARRY_OSCILLATOR_EMERALD", Items.EMERALD);

    private static Item mine(ServerLevel level, Quarry tier, CompoundTag state) {
        var random = level.getRandom();
        if (random.nextInt(tier.chance) != 0) return Items.COBBLESTONE;
        Item boost = OSCILLATORS.get(identity(read(state, "in", 0)));
        // Upstream rolls an oscillator only after the quarry's success roll;
        // the bundled config gives every oscillator a 50% activation chance.
        if (boost != null && random.nextDouble() < .5) return boost;
        int index = random.nextInt(tier.pool);
        return index >= 10 && index < 14 && !level.dimension().equals(Level.NETHER) ? Items.COBBLESTONE : ORES[index];
    }

    public record SingularityMaterial(String name, String input, int cost) {}

    private static Map<String, SingularityMaterial> materialsByInput;

    private static String materialInputRef(String ref) {
        if (ref.startsWith("minecraft:")) {
            return ref.toLowerCase(Locale.ROOT);
        }
        if (SlimefunItems.get(ref) != null) {
            return ref;
        }
        Item vanilla = BuiltInRegistries.ITEM.getValue(
                Identifier.withDefaultNamespace(ref.toLowerCase(Locale.ROOT)));
        return vanilla != null ? BuiltInRegistries.ITEM.getKey(vanilla).toString() : ref;
    }

    /** Singularity input/cost table owned by infinityexpansion.json. */
    public static Map<String, SingularityMaterial> singularityMaterials() {
        if (materialsByInput == null) {
            materialsByInput = new LinkedHashMap<>();
            for (var entry : SlimefunData.singularities.entrySet()) {
                JsonObject spec = entry.getValue().getAsJsonObject();
                String input = materialInputRef(spec.get("in").getAsString());
                materialsByInput.put(input, new SingularityMaterial(
                        entry.getKey(), input, spec.get("cost").getAsInt()));
            }
        }
        return materialsByInput;
    }

    public static SingularityMaterial singularityMaterialForOutput(String outputId) {
        if (!outputId.endsWith("_SINGULARITY")) {
            return null;
        }
        String name = outputId.substring(0, outputId.length() - "_SINGULARITY".length());
        for (SingularityMaterial material : singularityMaterials().values()) {
            if (material.name().equals(name)) {
                return material;
            }
        }
        return null;
    }

    private static boolean construct(CompoundTag state, int speed) {
        ItemStack input = read(state, "in", 0);
        String id = identity(input);
        String locked = state.getStringOr("material", id);
        SingularityMaterial recipe = singularityMaterials().get(locked);
        if (recipe == null) return false;
        int progress = state.getIntOr("built", 0);
        int n = locked.equals(id) ? Math.min(recipe.cost() - progress, Math.min(speed, input.getCount())) : 0;
        if (n > 0) {
            // Electric.dropStateItems refunds this list automatically on break.
            int index = progress / 64;
            int count = progress % 64 + n;
            write(state, "refund", index, input.copyWithCount(Math.min(64, count)));
            if (count > 64) write(state, "refund", index + 1, input.copyWithCount(count - 64));
            input.shrink(n);
            write(state, "in", 0, input);
            progress += n;
            state.putString("material", locked);
            state.putInt("built", progress);
            state.putInt("required", recipe.cost());
        }
        if (progress == recipe.cost() && push(state, SlimefunItems.stack(recipe.name() + "_SINGULARITY"), 1)) {
            for (String field : List.of("refund", "material", "built", "required")) state.remove(field);
        }
        return n > 0;
    }

    private static boolean charge(CompoundTag state, long energy) {
        for (int i = 0; i < 2; i++) {
            ItemStack stack = read(state, "in", i);
            if (stack.getCount() != 1 || SlimefunItems.idOf(stack) == null) continue;
            if (Gadgets.addCharge(stack, energy / 2f)) {
                write(state, "in", i, stack);
                return true;
            }
            if (push(state, stack, 6)) write(state, "in", i, ItemStack.EMPTY);
            if (Gadgets.capacity(stack) > 0) break;
        }
        return false;
    }

    /** Called after Electric's power check; true debits exactly one configured tick. */
    public static boolean tick(ServerLevel level, String id, CompoundTag state, long sfTick) {
        var cfg = Electric.machine(id);
        if (FORGE.equals(id) || ASSEMBLY.equals(id)) {
            int stored = state.getIntOr("joules", 0);
            if (stored >= COST) return false;
            state.putInt("joules", (int) Math.min(COST, stored + cfg.energy()));
            return true;
        }
        Quarry tier = QUARRIES.get(id);
        if (tier != null) {
            if (sfTick % 10 == 0) push(state, new ItemStack(mine(level, tier, state), id.equals("INFINITY_QUARRY") ? 64 : cfg.speed()), 36);
            return true;
        }
        if (id.endsWith("_CHARGER")) return charge(state, cfg.energy());
        return construct(state, cfg.speed());
    }
}

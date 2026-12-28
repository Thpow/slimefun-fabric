package com.slimefun.fabric.horizons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.Holograms;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import com.slimefun.fabric.SlimefunStorage;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Horizons megastructure engine (design doc slice J9, §4.1/§5.2).
 *
 * Multi-layer 3D block patterns from {@code horizons/structures.json} are
 * validated around a placed controller slimefun block. Valid casing blocks
 * set the controller's parallel batch count; formed state, parallels, input
 * buffer and skin-entity uuid live in the controller's {@code machineState}
 * (position-keyed, save-compatible). Formed structures wear display-entity
 * skins (§5.2 "Frame + Skin"); right-clicking the controller with an empty
 * hand projects the missing blocks as client-side ghost blocks visible only
 * to that player — packets, not entities, so nothing can linger.
 *
 * Server cost is bounded: controllers are revalidated round-robin, at most
 * {@link #VALIDATIONS_PER_TICK} per server tick, with each controller normally
 * due once every {@link #VALIDATION_INTERVAL_TICKS} ticks. Each validation is a
 * fixed-size box scan of at most {@code width*depth*height} block lookups.
 *
 * Wiring need: {@code new Megastructures().onInitialize();} in SlimefunMod
 * (not yet wired — see PR description). GameTests self-register through
 * {@link #ensureRegistered()}, which is idempotent, so production wiring
 * never double-registers the handlers.
 */
public final class Megastructures implements ModInitializer {

    private static final int VALIDATIONS_PER_TICK = 2;
    private static final int VALIDATION_INTERVAL_TICKS = 20;
    private static final int GHOST_LIFETIME_TICKS = 100;
    private static final int MAX_GHOST_BLOCKS = 128;
    private static final String SKIN_TAG = "slimefun:hz_skin";
    private static final String RESOURCE = "/slimefun/horizons/structures.json";
    public static final String INPUT_BUS = "HZ_INPUT_BUS";
    public static final String OUTPUT_BUS = "HZ_OUTPUT_BUS";
    public static final String ENERGY_HATCH = "HZ_ENERGY_HATCH";
    private static final String WORLD_ENGINE = "HZ_WORLD_ENGINE";
    private static final int GENESIS_CEREMONY_TICKS = 72_000;
    private static final Map<String, ServerBossEvent> CEREMONY_BARS = new HashMap<>();
    private static boolean genesisSkyDarkened = false;

    // ---------------- data ----------------

    private record Cell(String sfId, Block block, boolean controller, boolean air,
                        boolean any, boolean optional) {}

    private record Recipe(String input, int cost, String out, int voidMass) {
        boolean sfInput() { return input.indexOf(':') < 0; }
        boolean sfOutput() { return out.indexOf(':') < 0; }
    }

    public record Structure(String key, String name, String controller, String casing,
                             int parallelPerCasing, int maxParallels, int tier,
                             int anchorLayer, int anchorRow, int anchorCol,
                             List<String[]> layers, Map<Character, Cell> legend,
                             List<Recipe> recipes, List<String> attunement,
                             boolean consumeAttunement,
                             String dimension, int maxY, int minRadius,
                             net.minecraft.world.entity.EntityType<?> resonanceEntity,
                             int resonanceCount, int resonanceRange, boolean voidAnchor,
                             Block skinBlock, float skinScale,
                             double skinHeight) {
        int height() { return layers.size(); }
        int rows() { return layers.get(0).length; }
        int cols() { return layers.get(0)[0].length(); }
    }

    private static final Map<String, Structure> STRUCTURES = new HashMap<>();
    private static final Map<String, Structure> BY_CONTROLLER = new HashMap<>();

    private static void load() {
        STRUCTURES.clear();
        BY_CONTROLLER.clear();
        try (var reader = new InputStreamReader(
                Megastructures.class.getResourceAsStream(RESOURCE), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                JsonObject d = e.getValue().getAsJsonObject();
                List<String[]> layers = new ArrayList<>();
                for (JsonElement layer : d.getAsJsonArray("layers")) {
                    List<String> rows = new ArrayList<>();
                    for (JsonElement row : layer.getAsJsonArray()) {
                        rows.add(row.getAsString());
                    }
                    layers.add(rows.toArray(new String[0]));
                }
                Map<Character, Cell> legend = new HashMap<>();
                for (Map.Entry<String, JsonElement> le : d.getAsJsonObject("legend").entrySet()) {
                    JsonObject c = le.getValue().getAsJsonObject();
                    legend.put(le.getKey().charAt(0), new Cell(
                            c.has("sf") ? c.get("sf").getAsString() : null,
                            c.has("block") ? BuiltInRegistries.BLOCK.getValue(
                                    Identifier.parse(c.get("block").getAsString())) : null,
                            c.has("controller") && c.get("controller").getAsBoolean(),
                            c.has("air") && c.get("air").getAsBoolean(),
                            c.has("any") && c.get("any").getAsBoolean(),
                            c.has("optional") && c.get("optional").getAsBoolean()));
                }
                List<Recipe> recipes = new ArrayList<>();
                if (d.has("recipes")) {
                    for (JsonElement r : d.getAsJsonArray("recipes")) {
                        JsonObject ro = r.getAsJsonObject();
                        recipes.add(new Recipe(ro.get("in").getAsString(),
                                ro.get("cost").getAsInt(), ro.get("out").getAsString(),
                                ro.has("voidMass") ? ro.get("voidMass").getAsInt() : 0));
                    }
                }
                Block skinBlock = Blocks.MAGMA_BLOCK;
                float skinScale = 0.6f;
                double skinHeight = 1.4;
                if (d.has("skin")) {
                    JsonObject skin = d.getAsJsonObject("skin");
                    if (skin.has("block")) {
                        Block b = BuiltInRegistries.BLOCK.getValue(
                                Identifier.parse(skin.get("block").getAsString()));
                        if (b != null) skinBlock = b;
                    }
                    if (skin.has("scale")) skinScale = skin.get("scale").getAsFloat();
                    if (skin.has("height")) skinHeight = skin.get("height").getAsDouble();
                }
                List<String> attunement = new ArrayList<>();
                if (d.has("attunement")) {
                    for (JsonElement a : d.getAsJsonArray("attunement")) {
                        attunement.add(a.getAsString());
                    }
                }
                JsonObject anchor = d.getAsJsonObject("anchor");
                Structure s = new Structure(e.getKey(),
                        d.has("name") ? d.get("name").getAsString() : e.getKey(),
                        d.get("controller").getAsString(),
                        d.get("casing").getAsString(),
                        d.has("parallelPerCasing") ? d.get("parallelPerCasing").getAsInt() : 4,
                        d.has("maxParallels") ? d.get("maxParallels").getAsInt() : 16,
                        d.has("tier") ? d.get("tier").getAsInt() : 1,
                        anchor.get("layer").getAsInt(), anchor.get("row").getAsInt(),
                        anchor.get("col").getAsInt(),
                        layers, legend, recipes, attunement,
                        d.has("consumeAttunement") && d.get("consumeAttunement").getAsBoolean(),
                        d.has("dimension") ? d.get("dimension").getAsString() : null,
                        d.has("maxY") ? d.get("maxY").getAsInt() : Integer.MAX_VALUE,
                        d.has("minRadius") ? d.get("minRadius").getAsInt() : 0,
                        d.has("resonanceEntity") ? com.slimefun.fabric.EntityLookup.byId(
                                d.get("resonanceEntity").getAsString()) : null,
                        d.has("resonanceCount") ? d.get("resonanceCount").getAsInt() : 0,
                        d.has("resonanceRange") ? d.get("resonanceRange").getAsInt() : 32,
                        d.has("voidAnchor") && d.get("voidAnchor").getAsBoolean(),
                        skinBlock, skinScale, skinHeight);
                STRUCTURES.put(s.key(), s);
                BY_CONTROLLER.put(s.controller(), s);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Could not read " + RESOURCE, ex);
        }
    }

    /** DataLint hook: validates structures.json against registries and the item catalog. */
    public static List<String> validateData() {
        if (STRUCTURES.isEmpty()) {
            load();
        }
        List<String> errors = new ArrayList<>();
        errors.addAll(GenesisPrestige.validateData());
        for (Structure s : STRUCTURES.values()) {
            if (SlimefunItems.get(s.controller()) == null) {
                errors.add(s.key() + ": controller '" + s.controller() + "' is not a slimefun item");
            }
            if (SlimefunItems.get(s.casing()) == null) {
                errors.add(s.key() + ": casing '" + s.casing() + "' is not a slimefun item");
            }
            if (s.maxParallels() < 1) {
                errors.add(s.key() + ": maxParallels must be positive");
            }
            if (s.parallelPerCasing() < 1) {
                errors.add(s.key() + ": parallelPerCasing must be positive");
            }
            if (s.minRadius() < 0) {
                errors.add(s.key() + ": minRadius must be non-negative");
            }
            if (s.resonanceCount() > 0 && s.resonanceEntity() == null) {
                errors.add(s.key() + ": resonanceEntity is missing or unknown");
            }
            if (s.resonanceCount() < 0 || s.resonanceRange() < 1) {
                errors.add(s.key() + ": resonance count/range invalid");
            }
            if (s.dimension() != null) {
                try {
                    Identifier.parse(s.dimension());
                } catch (Exception ex) {
                    errors.add(s.key() + ": dimension '" + s.dimension() + "' is not a valid identifier");
                }
            }
            if (s.anchorLayer() < 0 || s.anchorLayer() >= s.height()
                    || s.anchorRow() < 0 || s.anchorRow() >= s.rows()
                    || s.anchorCol() < 0 || s.anchorCol() >= s.cols()) {
                errors.add(s.key() + ": anchor outside layer bounds");
                continue;
            }
            int controllerCells = 0;
            boolean casingDefined = false;
            for (int l = 0; l < s.height(); l++) {
                if (s.layers().get(l).length != s.rows()) {
                    errors.add(s.key() + ": layer " + l + " is ragged");
                    break;
                }
                for (int r = 0; r < s.rows(); r++) {
                    String row = s.layers().get(l)[r];
                    if (row.length() != s.cols()) {
                        errors.add(s.key() + ": layer " + l + " row " + r + " is ragged");
                        break;
                    }
                    for (int c = 0; c < row.length(); c++) {
                        char ch = row.charAt(c);
                        Cell cell = s.legend().get(ch);
                        if (cell == null) {
                            errors.add(s.key() + ": unknown pattern char '" + ch + "'");
                        } else {
                            if (cell.controller()) controllerCells++;
                            if (cell.sfId() != null) {
                                if (SlimefunItems.get(cell.sfId()) == null) {
                                    errors.add(s.key() + ": legend '" + ch + "' references"
                                            + " unknown slimefun item '" + cell.sfId() + "'");
                                }
                                if (cell.sfId().equals(s.casing())) casingDefined = true;
                            }
                        }
                    }
                }
            }
            if (controllerCells != 1) {
                errors.add(s.key() + ": pattern must contain exactly one controller cell, found "
                        + controllerCells);
            }
            Cell anchorCell = s.legend().get(
                    s.layers().get(s.anchorLayer())[s.anchorRow()].charAt(s.anchorCol()));
            if (anchorCell == null || !anchorCell.controller()) {
                errors.add(s.key() + ": anchor cell is not the controller");
            }
            if (!casingDefined) {
                errors.add(s.key() + ": casing '" + s.casing() + "' never appears in the pattern");
            }
            for (String gate : s.attunement()) {
                if (SlimefunItems.get(gate) == null) {
                    errors.add(s.key() + ": unknown attunement item '" + gate + "'");
                }
            }
            for (Recipe r : s.recipes()) {
                if (r.cost() < 1) {
                    errors.add(s.key() + ": recipe cost must be positive for " + r.input());
                }
                if (r.voidMass() < 0) {
                    errors.add(s.key() + ": recipe voidMass must be non-negative for " + r.input());
                }
                if (r.sfInput()) {
                    if (SlimefunItems.get(r.input()) == null) {
                        errors.add(s.key() + ": unknown recipe input '" + r.input() + "'");
                    }
                } else if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                        Identifier.parse(r.input())) == null) {
                    errors.add(s.key() + ": unknown recipe input '" + r.input() + "'");
                }
                if (r.sfOutput()) {
                    if (SlimefunItems.get(r.out()) == null) {
                        errors.add(s.key() + ": unknown recipe output '" + r.out() + "'");
                    }
                } else if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
                        Identifier.parse(r.out())) == null) {
                    errors.add(s.key() + ": unknown recipe output '" + r.out() + "'");
                }
            }
        }
        for (String hatch : List.of(INPUT_BUS, OUTPUT_BUS, ENERGY_HATCH)) {
            var def = SlimefunItems.get(hatch);
            var carrier = com.slimefun.fabric.MushroomCarriers.MAP.get(hatch);
            var expectedBase = switch (hatch) {
                case INPUT_BUS -> net.minecraft.world.item.Items.BROWN_MUSHROOM_BLOCK;
                case OUTPUT_BUS -> net.minecraft.world.item.Items.RED_MUSHROOM_BLOCK;
                default -> net.minecraft.world.item.Items.MUSHROOM_STEM;
            };
            if (def == null) {
                errors.add("hatch '" + hatch + "' is not a slimefun item");
            } else if (def.base() != expectedBase) {
                errors.add("hatch '" + hatch + "' must use its allocated mushroom casing base");
            }
            if (carrier == null) {
                errors.add("hatch '" + hatch + "' has no mushroom carrier allocation");
            }
        }
        return errors;
    }

    // ---------------- registration ----------------

    private static boolean registered = false;

    @Override
    public void onInitialize() {
        ensureRegistered();
    }

    /** Idempotent registration: safe for the integrator's wiring and for tests. */
    public static synchronized void ensureRegistered() {
        if (registered) {
            return;
        }
        registered = true;
        load();
        var phase = Identifier.fromNamespaceAndPath("slimefun", "horizons_megastructures");
        UseBlockCallback.EVENT.addPhaseOrdering(phase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(phase, Megastructures::onUse);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT.register(GenesisPrestige::useSeed);
        // skin entities are cleaned positionally the moment a controller breaks,
        // before storage wipes the uuid-keyed machineState — no lingering entities
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register(
                (level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel sl) {
                String id = SlimefunBlocks.idAt(sl, pos);
                if (id != null && BY_CONTROLLER.containsKey(id)) {
                    clearSkinEntities(sl, pos);
                    onBroken(sl, pos);
                }
            }
            return true;
        });
        ServerTickEvents.END_SERVER_TICK.register(Megastructures::tick);
    }

    /** Test hook: number of registered structure types. */
    public static int structureCount() {
        if (STRUCTURES.isEmpty()) {
            load();
        }
        return STRUCTURES.size();
    }

    /** Test hook: the structure definition for a controller slimefun id, or null. */
    public static String structureKeyForController(String controllerId) {
        if (STRUCTURES.isEmpty()) {
            load();
        }
        Structure s = BY_CONTROLLER.get(controllerId);
        return s == null ? null : s.key();
    }

    // ---------------- interaction ----------------

    private static InteractionResult onUse(Player player, Level level, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                || !(level instanceof ServerLevel sl)) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        String id = SlimefunBlocks.idAt(level, pos);
        if (id == null) {
            return InteractionResult.PASS;
        }
        if (INPUT_BUS.equals(id) || OUTPUT_BUS.equals(id)) {
            if (SlimefunBlocks.bypassesInteraction(player, hand)
                    || !Researches.isUnlocked(player, id)) {
                return InteractionResult.PASS;
            }
            String key = level.dimension().identifier() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
            com.slimefun.fabric.electric.MachineMenu.open(player, key,
                    INPUT_BUS.equals(id) ? "Input Bus" : "Output Bus");
            return InteractionResult.SUCCESS_SERVER;
        }
        if (!BY_CONTROLLER.containsKey(id)) {
            return InteractionResult.PASS;
        }
        if (SlimefunBlocks.bypassesInteraction(player, hand)
                || !Researches.isUnlocked(player, id)) {
            return InteractionResult.PASS; // the original research gate still owns the denial
        }
        return useController(player, sl, pos, hand);
    }

    private static boolean hasAttunement(Player player, Structure s) {
        for (String gate : s.attunement()) {
            if (!player.getInventory().contains(stack -> gate.equals(SlimefunItems.idOf(stack)))) {
                return false;
            }
        }
        return true;
    }

    private static boolean attune(Player player, SlimefunStorage st, CompoundTag state, Structure s) {
        if (s.attunement().isEmpty() || state.getBooleanOr("hz_attuned", false)) {
            return true;
        }
        if (!hasAttunement(player, s)) {
            player.sendSystemMessage(Component.literal(s.name()
                    + " requires attunement: carry " + String.join(" + ", s.attunement()) + "."));
            return false;
        }
        if (s.consumeAttunement()) {
            for (String gate : s.attunement()) {
                boolean removed = false;
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    ItemStack stack = player.getInventory().getItem(slot);
                    if (!stack.isEmpty() && gate.equals(SlimefunItems.idOf(stack))) {
                        stack.shrink(1);
                        removed = true;
                        break;
                    }
                }
                if (!removed) {
                    return false; // hasAttunement verified all seals first; defensive consistency check
                }
            }
        }
        state.putBoolean("hz_attuned", true);
        st.touchMachines();
        player.sendSystemMessage(Component.literal(s.name() + " attuned."));
        return true;
    }

    /** The real interaction path, exercised directly by GameTests. */
    public static InteractionResult useController(Player player, ServerLevel level, BlockPos pos,
            InteractionHand hand) {
        String id = SlimefunBlocks.idAt(level, pos);
        Structure s = id == null ? null : BY_CONTROLLER.get(id);
        if (s == null) {
            return InteractionResult.PASS;
        }
        String key = key(level, pos);
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        ItemStack held = player.getItemInHand(hand);

        if (held.isEmpty()) {
            boolean formed = validateAndUpdate(level, pos, s);
            if (player.isCrouching() && "HZ_ELEVATOR".equals(s.key())) {
                useElevatorTravel(player, level, pos, formed);
            } else if (!player.isCrouching()) {
                projectGhostPreview(player, level, pos, s);
            } else if (com.slimefun.fabric.electric.Electric.opensInventoryMenu(id)) {
                return InteractionResult.PASS; // sneak-empty-click still opens the generator inventory
            }
            return InteractionResult.SUCCESS_SERVER;
        }

        String inputKey = inputKeyOf(held);
        Recipe recipe = inputKey == null ? null : findRecipe(s, inputKey);
        if (recipe == null) {
            validateAndUpdate(level, pos, s);
            if (com.slimefun.fabric.electric.Electric.opensInventoryMenu(id)) {
                return InteractionResult.PASS; // generator controllers keep fuel/menu access
            }
            player.sendSystemMessage(Component.literal(
                    "The " + s.name() + " has no use for this item."));
            return InteractionResult.SUCCESS_SERVER;
        }
        if (s.consumeAttunement() && !validateAndUpdate(level, pos, s)) {
            player.sendSystemMessage(Component.literal(
                    "Complete the " + s.name() + " before making its attunement offering."));
            return InteractionResult.SUCCESS_SERVER;
        }
        CompoundTag state = st.machineState(key);
        if (!attune(player, st, state, s)) {
            return InteractionResult.SUCCESS_SERVER;
        }
        CompoundTag buffer = state.getCompoundOrEmpty("hz_buffer");
        buffer.putInt(inputKey, buffer.getIntOr(inputKey, 0) + held.getCount());
        state.put("hz_buffer", buffer);
        st.touchMachines();
        if (!player.isCreative()) {
            held.shrink(held.getCount());
        }
        int stored = buffer.getIntOr(inputKey, 0);
        player.sendSystemMessage(Component.literal(s.name() + ": stored " + stored + "/"
                + recipe.cost() + " " + inputKey));
        level.playSound(null, pos, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 0.6f, 1.2f);
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Space Elevator frontier travel: a formed, attuned elevator carries the
     *  crouch-clicking player to Earth Orbit. If no asteroid or station surface
     *  exists in the arrival column, the elevator anchors a small vanilla dock
     *  platform there; the dock is deliberately not valuable casing or loot. */
    private static void useElevatorTravel(Player player, ServerLevel level, BlockPos pos,
            boolean formed) {
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineState(key(level, pos));
        if (!formed) {
            player.sendSystemMessage(Component.literal("The Space Elevator is incomplete."));
            return;
        }
        if (!state.getBooleanOr("hz_attuned", false)) {
            player.sendSystemMessage(Component.literal("The Space Elevator requires attunement first."));
            return;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return;
        }
        var orbitKey = net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                Identifier.fromNamespaceAndPath("slimefun", "earth_orbit"));
        ServerLevel orbit = level.getServer().getLevel(orbitKey);
        if (orbit == null) {
            player.sendSystemMessage(Component.literal("Earth Orbit is not available on this server."));
            return;
        }
        travelToOrbit(sp, pos, orbit);
    }

    /** Public for GameTests: the harness cannot instantiate datapack dimensions,
     *  so tests pass their level while production passes Earth Orbit. */
    public static void travelToOrbit(ServerPlayer player, BlockPos origin, ServerLevel orbit) {
        int x = origin.getX();
        int z = origin.getZ();
        orbit.getChunkAt(new BlockPos(x, 80, z));
        int arrivalY = -1;
        for (int y = orbit.getMaxY() - 1; y > orbit.getMinY() + 4; y--) {
            BlockPos probe = new BlockPos(x, y, z);
            if (!orbit.getBlockState(probe).isAir()
                    && orbit.getBlockState(probe).isSolidRender()
                    && orbit.getBlockState(probe.above()).isAir()) {
                arrivalY = y + 1;
                break;
            }
        }
        if (arrivalY < 0) {
            arrivalY = 81;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos dock = new BlockPos(x + dx, 80, z + dz);
                    if (orbit.getBlockState(dock).isAir()) {
                        orbit.setBlockAndUpdate(dock, Blocks.POLISHED_BLACKSTONE.defaultBlockState());
                    }
                }
            }
        }
        player.teleportTo(orbit, x + 0.5, arrivalY, z + 0.5,
                java.util.Set.of(), player.getYRot(), player.getXRot(), true);
        player.sendSystemMessage(Component.literal("Space Elevator: arrived in Earth Orbit."));
    }

    private static Recipe findRecipe(Structure s, String inputKey) {
        for (Recipe r : s.recipes()) {
            if (r.input().equals(inputKey)) {
                return r;
            }
        }
        return null;
    }

    /** Unified input key: slimefun id for sf items, vanilla key otherwise. */
    private static String inputKeyOf(ItemStack stack) {
        String sf = SlimefunItems.idOf(stack);
        if (sf != null) {
            return sf;
        }
        var key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? null : key.toString();
    }

    /** Drops unprocessed buffered inputs when a controller is dismantled. */
    public static void onBroken(ServerLevel level, BlockPos pos) {
        String id = SlimefunBlocks.idAt(level, pos);
        Structure s = id == null ? null : BY_CONTROLLER.get(id);
        if (s == null) {
            return;
        }
        CompoundTag state = SlimefunStorage.get(level.getServer())
                .machineStateOrNull(key(level, pos));
        if (state == null) {
            return;
        }
        if (WORLD_ENGINE.equals(s.key())) {
            cancelGenesisCeremony(level, pos, state);
        }
        // dismantling a formed controller bypasses validateAndUpdate, so the
        // unformation collapse must fire here before the state is wiped
        if (state.getBooleanOr("hz_formed", false)) {
            FxTimeline.start(level, Vec3.atBottomCenterOf(pos), "collapse");
            SnhSounds.play(level, pos, "megastructure_collapse");
        }
        CompoundTag buffer = state.getCompoundOrEmpty("hz_buffer");
        state.remove("hz_buffer");
        SlimefunStorage.get(level.getServer()).touchMachines();
        for (String input : buffer.keySet()) {
            int remaining = buffer.getIntOr(input, 0);
            while (remaining > 0) {
                ItemStack stack = inputStack(input);
                if (stack.isEmpty()) {
                    break;
                }
                int amount = Math.min(remaining, Math.max(1, stack.getMaxStackSize()));
                stack.setCount(amount);
                Block.popResource(level, pos, stack);
                remaining -= amount;
            }
        }
    }

    private static ItemStack inputStack(String input) {
        if (input.indexOf(':') < 0) {
            ItemStack stack = SlimefunItems.stack(input);
            return stack == null ? ItemStack.EMPTY : stack;
        }
        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(input));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    // ---------------- ghost preview (client-side packets only) ----------------

    private record Ghost(String dim, BlockPos pos, long expireTick) {}

    private static final List<Ghost> GHOSTS = new ArrayList<>();
    private static long serverTick = 0;

    /**
     * Sends the required-but-missing pattern blocks to the interacting player
     * as client-only block updates. The server world is never mutated; after
     * {@link #GHOST_LIFETIME_TICKS} ticks the real state is re-sent, so there
     * is nothing to clean up beyond one packet per block.
     */
    private static void projectGhostPreview(Player player, ServerLevel level, BlockPos controller,
            Structure s) {
        if (!(player instanceof ServerPlayer sp) || sp.connection == null) {
            return;
        }
        Scan scan = scan(level, controller, s);
        if (scan == null) {
            return;
        }
        String dim = level.dimension().identifier().toString();
        int sent = 0;
        for (Missing missing : scan.missing) {
            if (sent >= MAX_GHOST_BLOCKS) {
                break;
            }
            BlockState ghostState = ghostStateFor(missing.cell());
            if (ghostState == null) {
                continue;
            }
            sp.connection.send(new ClientboundBlockUpdatePacket(missing.pos(), ghostState));
            GHOSTS.add(new Ghost(dim, missing.pos().immutable(), serverTick + GHOST_LIFETIME_TICKS));
            sent++;
        }
        if (sent > 0) {
            sp.sendSystemMessage(Component.literal(s.name() + ": " + scan.missing.size()
                    + " block(s) missing — ghost preview for " + (GHOST_LIFETIME_TICKS / 20) + "s."));
        } else if (scan.valid) {
            sp.sendSystemMessage(Component.literal(s.name() + " is complete."));
        }
    }

    private static BlockState ghostStateFor(Cell cell) {
        if (cell.sfId() != null) {
            var def = SlimefunItems.get(cell.sfId());
            if (def != null && def.base() instanceof net.minecraft.world.item.BlockItem bi) {
                return bi.getBlock().defaultBlockState();
            }
            return Blocks.TINTED_GLASS.defaultBlockState();
        }
        if (cell.block() != null) {
            return cell.block().defaultBlockState();
        }
        return null;
    }

    /** Test hook: number of ghost blocks still awaiting reversion. */
    public static int pendingGhostCountForTest() {
        return GHOSTS.size();
    }

    /** Test hook: force-expire every ghost whose deadline is at or below {@code tick}. */
    public static void expireGhostsForTest(net.minecraft.server.MinecraftServer server, long tick) {
        long saved = serverTick;
        serverTick = tick;
        expireGhosts(server);
        serverTick = saved;
    }

    private static void expireGhosts(net.minecraft.server.MinecraftServer server) {
        Iterator<Ghost> it = GHOSTS.iterator();
        while (it.hasNext()) {
            Ghost g = it.next();
            if (g.expireTick() > serverTick) {
                continue;
            }
            it.remove();
            ServerLevel level = levelFor(server, g.dim());
            if (level == null) {
                continue;
            }
            BlockState real = level.getBlockState(g.pos());
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                if (sp.level() == level) {
                    sp.connection.send(new ClientboundBlockUpdatePacket(g.pos(), real));
                }
            }
        }
    }

    private static ServerLevel levelFor(net.minecraft.server.MinecraftServer server, String dim) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.dimension().identifier().toString().equals(dim)) {
                return level;
            }
        }
        return null;
    }

    // ---------------- validation ----------------

    private record Missing(BlockPos pos, Cell cell) {}

    private static final class Scan {
        boolean valid = true;
        int casings = 0;
        final List<BlockPos> casingPositions = new ArrayList<>();
        final List<BlockPos> inputBuses = new ArrayList<>();
        final List<BlockPos> outputBuses = new ArrayList<>();
        final List<BlockPos> energyHatches = new ArrayList<>();
        final List<Missing> missing = new ArrayList<>();
        Rotation rotation = Rotation.NONE;
    }

    private enum Rotation {
        NONE, CW, HALF, CCW;

        /** Rotates (x, z) pattern offsets around Y. */
        BlockPos apply(int x, int y, int z) {
            return switch (this) {
                case NONE -> new BlockPos(x, y, z);
                case CW -> new BlockPos(-z, y, x);
                case HALF -> new BlockPos(-x, y, -z);
                case CCW -> new BlockPos(z, y, -x);
            };
        }
    }

    /**
     * Scans the full pattern box anchored at the controller in all four Y
     * rotations and returns the best (first fully valid, or least-missing)
     * result. Fixed-size scan: height×rows×cols block lookups.
     */
    private static Scan scan(ServerLevel level, BlockPos controller, Structure s) {
        Scan best = null;
        for (Rotation rot : Rotation.values()) {
            Scan scan = scanRotated(level, controller, s, rot);
            if (scan.valid) {
                return scan;
            }
            if (best == null || scan.missing.size() < best.missing.size()) {
                best = scan;
            }
        }
        return best;
    }

    private static Scan scanRotated(ServerLevel level, BlockPos controller, Structure s,
            Rotation rot) {
        Scan scan = new Scan();
        scan.rotation = rot;
        for (int l = 0; l < s.height(); l++) {
            int dy = l - s.anchorLayer();
            for (int r = 0; r < s.rows(); r++) {
                int dx = r - s.anchorRow();
                for (int c = 0; c < s.cols(); c++) {
                    int dz = c - s.anchorCol();
                    Cell cell = s.legend().get(s.layers().get(l)[r].charAt(c));
                    if (cell == null || cell.any()) {
                        continue;
                    }
                    BlockPos pos = controller.offset(rot.apply(dx, dy, dz));
                    if (cell.controller()) {
                        continue; // the controller itself — we're anchored on it
                    }
                    boolean matches;
                    String actualSfId = null;
                    if (cell.sfId() != null && cell.sfId().equals(s.casing())) {
                        actualSfId = SlimefunBlocks.idAt(level, pos);
                        matches = cell.sfId().equals(actualSfId) || isHatch(actualSfId);
                    } else {
                        matches = matches(level, pos, cell);
                    }
                    if (matches && cell.sfId() != null && cell.sfId().equals(s.casing())) {
                        scan.casings++;
                        if (scan.casingPositions.size() < 24) {
                            scan.casingPositions.add(pos.immutable());
                        }
                        if (INPUT_BUS.equals(actualSfId)) {
                            scan.inputBuses.add(pos.immutable());
                        } else if (OUTPUT_BUS.equals(actualSfId)) {
                            scan.outputBuses.add(pos.immutable());
                        } else if (ENERGY_HATCH.equals(actualSfId)) {
                            scan.energyHatches.add(pos.immutable());
                        }
                    }
                    if (!matches && !cell.optional()) {
                        scan.valid = false;
                        scan.missing.add(new Missing(pos, cell));
                    }
                }
            }
        }
        return scan;
    }

    private static boolean isHatch(String id) {
        return INPUT_BUS.equals(id) || OUTPUT_BUS.equals(id) || ENERGY_HATCH.equals(id);
    }

    private static boolean matches(ServerLevel level, BlockPos pos, Cell cell) {
        if (cell.air()) {
            return level.getBlockState(pos).isAir();
        }
        if (cell.block() != null) {
            return level.getBlockState(pos).is(cell.block());
        }
        if (cell.sfId() != null) {
            return cell.sfId().equals(SlimefunBlocks.idAt(level, pos));
        }
        return false;
    }

    /** Frontier placement rule: some post-Infinity structures only form in a
     *  dimension and/or below a fixed height. Omega Spire uses the End void. */
    public static boolean environmentMatches(ServerLevel level, BlockPos pos, Structure s) {
        if (s.dimension() != null && !s.dimension().equals(level.dimension().identifier().toString())) {
            return false;
        }
        if (pos.getY() > s.maxY()) {
            return false;
        }
        long x = pos.getX();
        long z = pos.getZ();
        return x * x + z * z >= (long) s.minRadius() * s.minRadius();
    }

    /** Celestial frontier: the loom only weaves inside an end-crystal resonance
     *  field. Counting entities (not requiring them as casing) lets the field
     *  remain a volatile frontier object rather than static structure tax. */
    public static int resonanceCount(ServerLevel level, BlockPos pos, Structure s) {
        if (s.resonanceEntity() == null || s.resonanceCount() <= 0) {
            return 0;
        }
        double r = s.resonanceRange();
        AABB box = new AABB(pos.getX() - r, pos.getY() - r, pos.getZ() - r,
                pos.getX() + r, pos.getY() + r, pos.getZ() + r);
        int count = 0;
        for (Entity entity : level.getEntitiesOfClass(Entity.class, box,
                e -> e.getType() == s.resonanceEntity() && e.isAlive())) {
            count++;
        }
        return count;
    }


    private static Vec3 voidRescueLanding(ServerLevel level, BlockPos pos, Structure structure) {
        int rimX = structure == null ? 2 : structure.cols() / 2;
        int rimZ = structure == null ? 2 : structure.rows() / 2;
        int height = structure == null ? 6 : structure.height();
        int[][] offsets = {
                {rimX, 0}, {-rimX, 0}, {0, rimZ}, {0, -rimZ},
                {rimX, rimZ}, {rimX, -rimZ}, {-rimX, rimZ}, {-rimX, -rimZ}
        };
        for (int[] offset : offsets) {
            BlockPos ground = new BlockPos(pos.getX() + offset[0], pos.getY() + height - 1,
                    pos.getZ() + offset[1]);
            BlockPos feet = ground.above();
            if (level.getBlockState(ground).isSolidRender()
                    && level.getBlockState(feet).isAir()
                    && level.getBlockState(feet.above()).isAir()) {
                return new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
            }
        }
        // Every normal crown cell is obstructed: choose the first vertical air
        // column above a rim and let the player fall onto that obstruction.
        for (int rise = 1; rise <= 8; rise++) {
            for (int[] offset : offsets) {
                BlockPos feet = new BlockPos(pos.getX() + offset[0], pos.getY() + height + rise,
                        pos.getZ() + offset[1]);
                if (level.getBlockState(feet).isAir()
                        && level.getBlockState(feet.above()).isAir()) {
                    return new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
                }
            }
        }
        return new Vec3(pos.getX() + rimX + 0.5, pos.getY() + height + 8.0,
                pos.getZ() + 0.5);
    }

    /** Omega frontier: collect matter falling through the void mouth below the
     *  spire and rescue players before they leave the entity-able world height.
     *  Catching at the lip is deliberate: entities first spawning below the End's
     *  minimum Y are outside the vanilla entity section store, so a lower scan
     *  would be both later and less reliable. Both behaviors are physical and
     *  server-side, not GUI buttons. */
    public static void updateVoidAnchor(ServerLevel level, BlockPos pos,
            CompoundTag state, SlimefunStorage st) {
        double range = 8;
        AABB box = new AABB(pos.getX() - range, pos.getY() - 64, pos.getZ() - range,
                pos.getX() + range, pos.getY() + 16, pos.getZ() + range);
        int mass = state.getIntOr("hz_void_mass", 0);
        boolean changed = false;
        // Collection is for matter falling through the lip, not items parked
        // on the controller or spire casing. The narrow band catches entities
        // before the End's minimum-Y entity-store edge without eating machine
        // output or unrelated resting drops.
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, box,
                e -> e.isAlive() && e.getY() < pos.getY() + 2 && e.getDeltaMovement().y < -0.02)) {
            mass = (int) Math.min(Integer.MAX_VALUE,
                    (long) mass + Math.max(1, item.getItem().getCount()));
            item.discard();
            changed = true;
        }
        for (ServerPlayer player : level.players()) {
            // Players are not part of the entity-section query used for items;
            // ServerLevel.players() is the real lookup for this rescue path.
            if (!player.isAlive() || !box.contains(player.position())
                    || player.getY() >= pos.getY() + 8 || player.isCreative() || player.isSpectator()
                    || (player.getDeltaMovement().y >= -0.1 && player.fallDistance < 0.5f)) {
                continue;
            }
            Structure structure = STRUCTURES.get(state.getStringOr("hz_structure", ""));
            Vec3 landing = voidRescueLanding(level, pos, structure);
            // Put the faller on a clear solid casing crown, not back into the
            // hollow throat or inside a platform a player built over the rim.
            player.teleportTo(level, landing.x, landing.y, landing.z,
                    java.util.Set.of(), player.getYRot(), player.getXRot(), true);
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
            player.sendSystemMessage(Component.literal(
                    "The Omega Spire catches you before the void can unmake you."));
        }
        if (changed) {
            state.putInt("hz_void_mass", mass);
            st.touchMachines();
            level.playSound(null, pos, SoundEvents.SCULK_SHRIEKER_SHRIEK,
                    SoundSource.BLOCKS, 0.35f, 0.5f);
        }
    }

    /**
     * Validates the structure around a controller and applies the result:
     * formed/unformed state in {@code machineState}, casing-derived parallels,
     * display-entity skin spawn/cleanup, hologram status. This is the real
     * path run by the server tick loop; GameTests call it directly.
     *
     * @return true when the structure is formed after the update.
     */
    public static boolean validateAndUpdate(ServerLevel level, BlockPos pos, Structure s) {
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        String key = key(level, pos);
        Scan scan = scan(level, pos, s);
        boolean formed = scan != null && scan.valid && environmentMatches(level, pos, s);
        CompoundTag state = st.machineState(key);
        boolean wasFormed = state.getBooleanOr("hz_formed", false);

        if (formed) {
            int parallels = Math.max(1, Math.min(s.maxParallels(),
                    scan.casings / s.parallelPerCasing()));
            state.putBoolean("hz_formed", true);
            state.putString("hz_structure", s.key());
            state.putInt("hz_parallels", parallels);
            state.putInt("hz_casings", scan.casings);
            boolean hadEnergyHatch = state.getBooleanOr("hz_energy_hatch", false);
            if (scan.energyHatches.isEmpty()) {
                state.remove("hz_energy_hatch");
                if (hadEnergyHatch) {
                    invalidateEnergyTopology(level, pos, s, st);
                }
            } else {
                state.putBoolean("hz_energy_hatch", true);
            }
            linkEnergyHatches(level, scan, st, key);
            st.touchMachines();
            if (!wasFormed) {
                level.playSound(null, pos, SoundEvents.END_PORTAL_SPAWN,
                        SoundSource.BLOCKS, 0.4f, 1.6f);
                // formation cinematic (art direction 4.5): casing wave sweep +
                // controller ignition in the tier's glow colour, fully data-driven
                FxTimeline.start(level, Vec3.atBottomCenterOf(pos),
                        "formation_t" + s.tier(), Map.of("tier", (double) s.tier()));
                SnhSounds.play(level, pos, "megastructure_form");
            }
            spawnOrRefreshSkin(level, pos, s, state, st);
            // per-tier casing shimmer (art direction 4.5): formed structures
            // breathe their tier glow across the casing shell, budgeted per chunk
            AmbientFx.offerStructureShimmer(level, pos, scan.casingPositions, tierGlow(s.tier()));
            if (s.voidAnchor()) {
                updateVoidAnchor(level, pos, state, st);
            }
            int resonance = resonanceCount(level, pos, s);
            boolean frontierReady = s.resonanceCount() <= 0 || resonance >= s.resonanceCount();
            state.putBoolean("hz_frontier_ready", frontierReady);
            boolean attuned = s.attunement().isEmpty() || state.getBooleanOr("hz_attuned", false);
            String frontier = "";
            if ("HZ_UPLINK".equals(s.key())) {
                String owner = st.blockOwner(level.dimension().identifier().toString(),
                        pos.getX(), pos.getY(), pos.getZ());
                int sails = 0;
                if (!owner.isEmpty()) {
                    try {
                        sails = st.orbitalSails(java.util.UUID.fromString(owner));
                    } catch (IllegalArgumentException badUuid) {
                        sails = 0;
                    }
                }
                frontier = ", " + sails + "/1000 orbital sails";
            }
            if (s.resonanceCount() > 0) {
                frontier += ", resonance " + resonance + "/" + s.resonanceCount();
            }
            if (s.voidAnchor()) {
                frontier += ", void mass " + state.getIntOr("hz_void_mass", 0);
            }
            if (WORLD_ENGINE.equals(s.key())) {
                retryBlockedGenesisCompletion(level, pos, state, st);
            }
            int remaining = state.getIntOr("hz_ceremony_remaining", 0);
            boolean ceremonyActive = WORLD_ENGINE.equals(s.key()) && remaining > 0;
            Component panel = statusPanel(s, parallels, scan.casings, frontier, attuned);
            if (ceremonyActive) {
                // the countdown is a glyph-font component, so it cannot ride
                // the plain-string frontier readout — append it after the panel
                panel = panel.copy()
                        .append(Component.literal(" · Genesis ").setStyle(
                                net.minecraft.network.chat.Style.EMPTY.withColor(0x9AA5B2)))
                        .append(genesisCountdownDigits(remaining))
                        .append(Component.literal(
                                state.getBooleanOr("hz_ceremony_powered", false) ? "" : " · unpowered")
                                .setStyle(net.minecraft.network.chat.Style.EMPTY.withColor(0x9AA5B2)));
            }
            Holograms.panel(level, pos, key, panel);
            if (attuned && frontierReady) {
                processRecipes(level, pos, s, state, st, parallels, scan);
            }
        } else {
            if (wasFormed) {
                FxTimeline.start(level, Vec3.atBottomCenterOf(pos), "collapse");
            SnhSounds.play(level, pos, "megastructure_collapse");
            }
            if (wasFormed || state.contains("hz_formed")) {
                state.remove("hz_formed");
                state.remove("hz_structure");
                state.remove("hz_parallels");
                state.remove("hz_casings");
                boolean hadEnergyHatch = state.getBooleanOr("hz_energy_hatch", false);
                state.remove("hz_energy_hatch");
                if (hadEnergyHatch) {
                    invalidateEnergyTopology(level, pos, s, st);
                }
                st.touchMachines();
            }
            linkEnergyHatches(level, scan, st, "");
            clearSkin(level, pos, state, st);
        }
        return formed;
    }

    /** Reassert a controller registration whose hatch-only attachment flag changed.
     *  EnergyNet topology is indexed by placed-block version, so this restores
     *  direct attachment promptly when the last hatch is removed. */
    private static void invalidateEnergyTopology(ServerLevel level, BlockPos pos, Structure s,
            SlimefunStorage st) {
        st.putBlock(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ(),
                s.controller());
    }

    private static void linkEnergyHatches(ServerLevel level, Scan scan,
            SlimefunStorage st, String controllerKey) {
        if (scan == null) {
            return;
        }
        String dim = level.dimension().identifier().toString();
        for (BlockPos hatch : scan.energyHatches) {
            String hatchKey = dim + ";" + hatch.getX() + ";" + hatch.getY() + ";" + hatch.getZ();
            CompoundTag hatchState = st.machineState(hatchKey);
            String current = hatchState.getStringOr("hz_controller", "");
            if (controllerKey.equals(current)) {
                continue;
            }
            if (controllerKey.isEmpty()) {
                hatchState.remove("hz_controller");
            } else {
                hatchState.putString("hz_controller", controllerKey);
            }
            st.touchMachines();
            // EnergyNet topology caches on the placed-block version. The link is
            // machine state, so reassert the unchanged hatch registration to
            // invalidate that cache exactly when the attachment endpoint changes.
            st.putBlock(dim, hatch.getX(), hatch.getY(), hatch.getZ(), ENERGY_HATCH);
        }
    }

    /** Overload resolving the structure from the placed controller id. */
    public static boolean validateAndUpdate(ServerLevel level, BlockPos pos) {
        String id = SlimefunBlocks.idAt(level, pos);
        Structure s = id == null ? null : BY_CONTROLLER.get(id);
        if (s == null) {
            return false;
        }
        return validateAndUpdate(level, pos, s);
    }

    /**
     * Styled status panel (art direction 4.6): tier-framed hologram whose text
     * carries the tier pip, the structure name in the tier's glow colour (from
     * the fx.json palette — data, not code), an eight-cell font-glyph progress
     * bar showing casing saturation toward maximum parallels, and the
     * parallels/casings/attunement readout. Rendered through the slimefun:gui
     * bitmap font, so vanilla clients see the same glyphs as in chest GUIs.
     */
    public static Component statusPanel(Structure s, int parallels, int casings,
            String frontier, boolean attuned) {
        var guiFont = net.minecraft.network.chat.Style.EMPTY.withFont(
                new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.parse("slimefun:gui")));
        int tierColour = tierGlow(s.tier());
        // progress = casing saturation toward the maximum parallel count
        int saturationTarget = Math.max(1, s.maxParallels() * s.parallelPerCasing());
        double fraction = Math.max(0.0, Math.min(1.0, casings / (double) saturationTarget));
        StringBuilder bar = new StringBuilder();
        int totalStates = (int) Math.round(fraction * 8 * 16);
        for (int cell = 0; cell < 8; cell++) {
            int cellStates = Math.max(0, Math.min(16, totalStates - cell * 16));
            bar.append(com.slimefun.fabric.Glyphs.progress(cellStates));
        }
        return Component.empty()
                .append(Component.literal(String.valueOf(com.slimefun.fabric.Glyphs.pip(s.tier())))
                        .setStyle(guiFont))
                .append(Component.literal(s.name() + "\n").setStyle(
                        net.minecraft.network.chat.Style.EMPTY.withColor(tierColour)))
                .append(Component.literal(bar.toString() + "\n").setStyle(guiFont.withColor(0xFFFFFF)))
                .append(Component.literal(parallels + " parallels · " + casings + " casings"
                        + frontier + (attuned ? "" : " · requires attunement")).setStyle(
                        net.minecraft.network.chat.Style.EMPTY.withColor(0x9AA5B2)));
    }

    /** Test/data access: the structure definition registered under a key. */
    public static Structure structureForTest(String key) {
        ensureRegistered();
        return STRUCTURES.get(key);
    }

    /** Tier glow colour from the fx.json palette (t1_glow..t9_glow); neutral
     *  silver when the key is missing so a data typo never blanks the panel. */
    public static int tierGlow(int tier) {
        var palette = FxTimeline.data().getAsJsonObject("palette");
        if (palette != null && palette.has("t" + tier + "_glow")) {
            try {
                return Integer.parseInt(
                        palette.get("t" + tier + "_glow").getAsString().replace("#", ""), 16);
            } catch (NumberFormatException ignored) {
                // fall through to neutral
            }
        }
        return 0xC9D2DB;
    }

    // ---------------- parallel recipe execution ----------------

    private static void processRecipes(ServerLevel level, BlockPos pos, Structure s,
            CompoundTag state, SlimefunStorage st, int parallels, Scan scan) {
        if (WORLD_ENGINE.equals(s.key())) {
            processWorldEngineRecipes(level, pos, s, state, st, scan);
            return;
        }
        CompoundTag buffer = state.getCompoundOrEmpty("hz_buffer");
        state.put("hz_buffer", buffer);
        drainInputBuses(level, s, st, scan.inputBuses, buffer);
        if (buffer.isEmpty()) {
            return;
        }
        boolean changed = false;
        for (Recipe r : s.recipes()) {
            int stored = buffer.getIntOr(r.input(), 0);
            int batches = Math.min(parallels, stored / r.cost());
            if (r.voidMass() > 0) {
                batches = Math.min(batches, state.getIntOr("hz_void_mass", 0) / r.voidMass());
            }
            if (batches <= 0) {
                continue;
            }
            ItemStack out = outputStack(r, batches);
            if (out.isEmpty()) {
                com.slimefun.fabric.SlimefunMod.LOGGER.warn("[horizons] {} recipe output {} does not resolve; input kept buffered",
                        s.key(), r.out());
                continue;
            }
            if (!scan.outputBuses.isEmpty()) {
                if (!insertIntoOutputBuses(level, st, scan.outputBuses, out)) {
                    // GregTech-style backpressure: a present-but-full output bus
                    // pauses the recipe rather than voiding or spilling product.
                    continue;
                }
            } else {
                Vec3 at = Vec3.atCenterOf(pos.above());
                double dropX = at.x;
                double dropY = at.y + 0.4;
                double dropZ = at.z;
                if (s.voidAnchor()) {
                    // Omega's throat is also its matter-collection mouth. Eject
                    // products onto the controller cap with no initial motion; the
                    // anchor only consumes falling matter, so the craft remains a
                    // pickup instead of becoming fuel again on the next scan.
                    dropX = pos.getX() + 0.5;
                    dropY = pos.getY() + 1.0;
                    dropZ = pos.getZ() + 0.5;
                }
                ItemEntity drop = new ItemEntity(level, dropX, dropY, dropZ, out);
                if (s.voidAnchor()) {
                    drop.setDeltaMovement(Vec3.ZERO);
                } else {
                    drop.setDeltaMovement((level.getRandom().nextDouble() - 0.5) * 0.1,
                            0.18, (level.getRandom().nextDouble() - 0.5) * 0.1);
                }
                if (!level.addFreshEntity(drop)) {
                    // never consume a batch whose product could not enter the world
                    continue;
                }
            }
            buffer.putInt(r.input(), stored - batches * r.cost());
            if (r.voidMass() > 0) {
                state.putInt("hz_void_mass",
                        state.getIntOr("hz_void_mass", 0) - batches * r.voidMass());
            }
            changed = true;
            level.playSound(null, pos, SoundEvents.BLAZE_SHOOT, SoundSource.BLOCKS, 0.5f, 0.8f);
        }
        if (changed) {
            state.put("hz_buffer", buffer);
            st.touchMachines();
        }
    }

    private static void drainInputBuses(ServerLevel level, Structure s, SlimefunStorage st,
            List<BlockPos> buses, CompoundTag buffer) {
        boolean changed = false;
        int slots = com.slimefun.fabric.electric.MachineMenu.inputSlotsFor(INPUT_BUS);
        for (BlockPos bus : buses) {
            CompoundTag busState = st.machineState(key(level, bus));
            var inv = busState.getListOrEmpty("in");
            boolean busChanged = false;
            for (int i = 0; i < Math.min(slots, inv.size()); i++) {
                ItemStack stack = com.slimefun.fabric.electric.Electric.decodeStack(
                        inv.getCompoundOrEmpty(i));
                if (stack.isEmpty()) {
                    continue;
                }
                String inputKey = inputKeyOf(stack);
                if (inputKey == null || findRecipe(s, inputKey) == null) {
                    continue;
                }
                buffer.putInt(inputKey, buffer.getIntOr(inputKey, 0) + stack.getCount());
                com.slimefun.fabric.electric.Electric.writeSlot(inv, i, ItemStack.EMPTY);
                busChanged = true;
                changed = true;
            }
            if (busChanged) {
                busState.put("in", inv);
            }
        }
        if (changed) {
            st.touchMachines();
        }
    }

    /** Atomically insert a product across all output buses. The trial pass runs
     *  against deep state copies; if aggregate space is insufficient nothing is
     *  mutated, so a full bus pauses the recipe without partial output or loss. */
    private static boolean insertIntoOutputBuses(ServerLevel level, SlimefunStorage st,
            List<BlockPos> buses, ItemStack output) {
        int slots = com.slimefun.fabric.electric.MachineMenu.outputSlotsFor(OUTPUT_BUS);
        List<CompoundTag> trials = new ArrayList<>();
        ItemStack trialRemaining = output.copy();
        for (BlockPos bus : buses) {
            CompoundTag trial = st.machineState(key(level, bus)).copy();
            trials.add(trial);
            trialRemaining = com.slimefun.fabric.electric.Electric.insertIntoMachineList(
                    trial, "out", trialRemaining, slots);
        }
        if (!trialRemaining.isEmpty()) {
            return false;
        }
        ItemStack remaining = output.copy();
        for (BlockPos bus : buses) {
            remaining = com.slimefun.fabric.electric.Electric.insertIntoMachineList(
                    st.machineState(key(level, bus)), "out", remaining, slots);
        }
        st.touchMachines();
        return remaining.isEmpty();
    }

    /** Controller validation is the retry point for a backpressured final
     *  Genesis tick. This deliberately runs before the attunement gate: the
     *  ceremony is already active state, and a full bus must not become a
     *  permanent power sink if later attunement data is missing. */
    private static void retryBlockedGenesisCompletion(ServerLevel level, BlockPos pos,
            CompoundTag state, SlimefunStorage st) {
        if (!state.getBooleanOr("hz_ceremony_output_blocked", false)) {
            return;
        }
        // Replacing the bus with an ordinary casing restores hatch-free drop
        // behavior. Complete immediately in either case: the final 8 G J pulse
        // was already consumed to reach this tick, so merely clearing the flag
        // would make the network pay that same pulse a second time.
        completeGenesisCeremony(level, pos, state, st);
    }

    /** The World Engine does not craft instantly: its buffered offering starts
     *  the Genesis ceremony. While formed, the network must supply the 8 G J/t
     *  ceremony draw or the countdown pauses (see Electric.tickNet). */
    private static void processWorldEngineRecipes(ServerLevel level, BlockPos pos, Structure s,
            CompoundTag state, SlimefunStorage st, Scan scan) {
        CompoundTag buffer = state.getCompoundOrEmpty("hz_buffer");
        state.put("hz_buffer", buffer);
        drainInputBuses(level, s, st, scan.inputBuses, buffer);
        if (state.getIntOr("hz_ceremony_remaining", 0) > 0) {
            return;
        }
        for (Recipe r : s.recipes()) {
            int stored = buffer.getIntOr(r.input(), 0);
            if (stored < r.cost()) {
                continue;
            }
            buffer.putInt(r.input(), stored - r.cost());
            state.put("hz_buffer", buffer);
            startGenesisCeremony(level, pos, state, st);
            return;
        }
    }

    private static void startGenesisCeremony(ServerLevel level, BlockPos pos,
            CompoundTag state, SlimefunStorage st) {
        String machineKey = key(level, pos);
        String dim = level.dimension().identifier().toString();
        String owner = st.blockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        String ownerName = ownerName(level.getServer(), owner);
        state.putInt("hz_ceremony_remaining", GENESIS_CEREMONY_TICKS);
        state.putInt("hz_ceremony_total", GENESIS_CEREMONY_TICKS);
        state.putString("hz_ceremony_owner", owner);
        state.putString("hz_ceremony_name", ownerName);
        st.touchMachines();
        ServerBossEvent bar = ceremonyBar(machineKey);
        bar.setProgress(0f);
        for (ServerPlayer sp : level.getServer().getPlayerList().getPlayers()) {
            bar.addPlayer(sp);
        }
        broadcast(level.getServer(), Component.literal(
                "The World Engine begins Genesis ignition: one hour remains."));
        FxTimeline.start(level, Vec3.atBottomCenterOf(pos), "world_engine_start");
        updateGenesisSky(level.getServer(), true);
    }

    private static String ownerName(net.minecraft.server.MinecraftServer server, String owner) {
        if (!owner.isEmpty()) {
            try {
                ServerPlayer sp = server.getPlayerList().getPlayer(java.util.UUID.fromString(owner));
                if (sp != null) {
                    return sp.getGameProfile().name();
                }
            } catch (IllegalArgumentException ignored) {
                // malformed legacy owner data falls through to the generic entry
            }
        }
        return "Unknown Architect";
    }

    private static ServerBossEvent ceremonyBar(String machineKey) {
        return CEREMONY_BARS.computeIfAbsent(machineKey, k -> {
            ServerBossEvent bar = new ServerBossEvent(java.util.UUID.randomUUID(),
                    Component.literal("World Engine — Genesis Ignition"),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            bar.setDarkenScreen(true);
            bar.setCreateWorldFog(true);
            return bar;
        });
    }

    /** Real per-server-tick countdown, independent of controller validation
     *  round-robin frequency. Tests pass {@code force} because the harness's
     *  tick count does not advance between direct calls. */
    private static void tickGenesisCeremonies(net.minecraft.server.MinecraftServer server,
            boolean force) {
        SlimefunStorage st = SlimefunStorage.get(server);
        long now = server.getTickCount();
        boolean sky = false;
        for (String machineKey : st.keysWithId(WORLD_ENGINE)) {
            CompoundTag state = st.machineStateOrNull(machineKey);
            if (state == null) {
                continue;
            }
            int remaining = state.getIntOr("hz_ceremony_remaining", 0);
            if (remaining <= 0) {
                continue;
            }
            int[] parts = parseKey(machineKey);
            ServerLevel level = parts == null ? null
                    : levelFor(server, machineKey.substring(0, machineKey.indexOf(';')));
            if (level == null) {
                continue;
            }
            BlockPos pos = new BlockPos(parts[0], parts[1], parts[2]);
            boolean formed = state.getBooleanOr("hz_formed", false);
            if (formed && state.getBooleanOr("hz_ceremony_powered", false)
                    && (force || state.getLongOr("hz_ceremony_tick", -1L) != now)) {
                state.putLong("hz_ceremony_tick", now);
                remaining--;
                state.putInt("hz_ceremony_remaining", remaining);
                st.touchMachines();
                if (remaining <= 0) {
                    completeGenesisCeremony(level, pos, state, st);
                    continue;
                }
            }
            ServerBossEvent bar = ceremonyBar(machineKey);
            int total = Math.max(1, state.getIntOr("hz_ceremony_total", GENESIS_CEREMONY_TICKS));
            float progress = 1f - Math.max(0, remaining) / (float) total;
            bar.setProgress(Math.max(0f, Math.min(1f, progress)));
            bar.setName(Component.literal("World Engine — Genesis in ")
                    .append(genesisCountdownDigits(remaining))
                    .append(Component.literal(!formed ? " (structure incomplete)"
                            : !state.getBooleanOr("hz_ceremony_powered", false) ? " (unpowered)" : "")));
            for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
                bar.addPlayer(sp);
            }
            // countdown tick: one ambience cue per second while the ceremony runs hot
            if (formed && state.getBooleanOr("hz_ceremony_powered", false) && remaining % 20 == 0) {
                SnhSounds.play(level, pos, "genesis_tick");
            }
            sky |= formed;
        }
        if (server.getTickCount() % 20 == 0 || force) {
            updateGenesisSky(server, sky);
        }
    }

    /** Test hook for the real countdown path. */
    public static void tickGenesisCeremoniesForTest(net.minecraft.server.MinecraftServer server) {
        tickGenesisCeremonies(server, true);
    }

    /** Test hook: active ceremony state for assertions without inspecting NBT. */
    public static int genesisCeremonyRemaining(ServerLevel level, BlockPos pos) {
        CompoundTag state = SlimefunStorage.get(level.getServer()).machineStateOrNull(key(level, pos));
        return state == null ? 0 : state.getIntOr("hz_ceremony_remaining", 0);
    }

    private static void completeGenesisCeremony(ServerLevel level, BlockPos pos,
            CompoundTag state, SlimefunStorage st) {
        String machineKey = key(level, pos);
        Structure structure = BY_CONTROLLER.get(WORLD_ENGINE);
        Scan scan = structure == null ? null : scan(level, pos, structure);
        boolean seedToBus = false;
        if (scan != null && !scan.outputBuses.isEmpty()) {
            ItemStack seed = SlimefunItems.stack("HZ_GENESIS_SEED");
            if (!insertIntoOutputBuses(level, st, scan.outputBuses, seed)) {
                // Genesis ignition is already in progress, so backpressure holds
                // the final tick instead of spilling or voiding its recipe product.
                state.putInt("hz_ceremony_remaining", 1);
                state.putBoolean("hz_ceremony_output_blocked", true);
                state.putBoolean("hz_ceremony_powered", false);
                st.touchMachines();
                return;
            }
            seedToBus = true;
        }
        state.remove("hz_ceremony_remaining");
        state.remove("hz_ceremony_total");
        state.remove("hz_ceremony_tick");
        state.remove("hz_ceremony_output_blocked");
        String owner = state.getStringOr("hz_ceremony_owner", "");
        String ownerName = state.getStringOr("hz_ceremony_name", "Unknown Architect");
        state.remove("hz_ceremony_owner");
        state.remove("hz_ceremony_name");
        st.touchMachines();
        ServerBossEvent bar = CEREMONY_BARS.remove(machineKey);
        if (bar != null) {
            bar.removeAllPlayers();
        }
        if (!seedToBus) {
            dropPrestige(level, pos, "HZ_GENESIS_SEED");
        }
        if (!owner.isEmpty()) {
            try {
                java.util.UUID uuid = java.util.UUID.fromString(owner);
                if (!st.prestigeRewarded(uuid, "creative_capacitor")) {
                    dropPrestige(level, pos, "HZ_CREATIVE_CAPACITOR");
                    st.setPrestigeRewarded(uuid, "creative_capacitor");
                }
                if (!st.prestigeRewarded(uuid, "atlas_crown")) {
                    dropPrestige(level, pos, "HZ_ATLAS_CROWN");
                    st.setPrestigeRewarded(uuid, "atlas_crown");
                }
                st.addHallOfHorizons(uuid, ownerName, System.currentTimeMillis());
            } catch (IllegalArgumentException ignored) {
                // malformed legacy owner data still receives the seed, but no player prestige
            }
        }
        broadcast(level.getServer(), Component.literal(
                "Genesis complete. " + ownerName + " is inscribed in the Hall of Horizons."));
        FxTimeline.start(level, Vec3.atBottomCenterOf(pos), "world_engine_complete");
        level.playSound(null, pos, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                SoundSource.BLOCKS, 1.0f, 1.0f);
    }

    private static void dropPrestige(ServerLevel level, BlockPos pos, String sfId) {
        ItemStack stack = SlimefunItems.stack(sfId);
        if (stack == null || stack.isEmpty()) {
            return;
        }
        ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                stack);
        drop.setDeltaMovement((level.getRandom().nextDouble() - 0.5) * 0.08, 0.22,
                (level.getRandom().nextDouble() - 0.5) * 0.08);
        level.addFreshEntity(drop);
    }

    private static void cancelGenesisCeremony(ServerLevel level, BlockPos pos, CompoundTag state) {
        if (state.getIntOr("hz_ceremony_remaining", 0) <= 0) {
            return;
        }
        String machineKey = key(level, pos);
        ServerBossEvent bar = CEREMONY_BARS.remove(machineKey);
        if (bar != null) {
            bar.removeAllPlayers();
        }
        broadcast(level.getServer(), Component.literal(
                "Genesis ignition collapsed with the World Engine controller."));
    }

    private static void broadcast(net.minecraft.server.MinecraftServer server, Component message) {
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            sp.sendSystemMessage(message);
        }
    }

    /** Genesis countdown digits in the gui bitmap font (art direction: the
     *  ceremony countdown reads as designed type, not ASCII). ASCII digits and
     *  colons map onto the U+E480 glyph set; anything else passes through. */
    public static Component genesisCountdownDigits(int ticks) {
        var guiFont = net.minecraft.network.chat.Style.EMPTY.withFont(
                new net.minecraft.network.chat.FontDescription.Resource(
                        net.minecraft.resources.Identifier.parse("slimefun:gui")));
        String time = formatDuration(ticks);
        StringBuilder glyphs = new StringBuilder();
        for (char c : time.toCharArray()) {
            char glyph = com.slimefun.fabric.Glyphs.countdownDigit(c);
            glyphs.append(glyph != '\0' ? glyph : c);
        }
        return Component.literal(glyphs.toString()).setStyle(guiFont.withColor(0xFFFFFF));
    }

    private static String formatDuration(int ticks) {
        int seconds = Math.max(0, ticks / 20);
        return String.format(java.util.Locale.ROOT, "%d:%02d:%02d",
                seconds / 3600, (seconds / 60) % 60, seconds % 60);
    }

    private static void updateGenesisSky(net.minecraft.server.MinecraftServer server,
            boolean dark) {
        boolean changed = dark != genesisSkyDarkened;
        if (!dark && !changed) {
            return;
        }
        // Darkening is re-sent at the caller's low cadence so players joining
        // mid-ceremony receive the frozen clock too; restoration only needs the
        // transition packet because the real clock keeps advancing afterwards.
        genesisSkyDarkened = dark;
        for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
            if (sp.connection == null) {
                continue;
            }
            if (!dark) {
                sp.connection.send(server.overworld().clockManager().createFullSyncPacket());
                continue;
            }
            var clock = server.registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.WORLD_CLOCK)
                    .getOrThrow(net.minecraft.world.clock.WorldClocks.OVERWORLD);
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(
                    server.overworld().getGameTime(),
                    Map.of(clock, new net.minecraft.world.clock.ClockNetworkState(18_000L, 0f, 0f))));
        }
    }

    private static ItemStack outputStack(Recipe r, int count) {
        if (r.sfOutput()) {
            ItemStack stack = SlimefunItems.stack(r.out());
            if (stack != null) {
                stack.setCount(count);
                return stack;
            }
            return ItemStack.EMPTY;
        }
        var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(r.out()));
        return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
    }

    // ---------------- display-entity skins ----------------

    private static void spawnOrRefreshSkin(ServerLevel level, BlockPos pos, Structure s,
            CompoundTag state, SlimefunStorage st) {
        String existing = state.getStringOr("hz_skin", "");
        if (!existing.isEmpty()) {
            Entity e = level.getEntity(java.util.UUID.fromString(existing));
            if (e instanceof Display.BlockDisplay bd && e.isAlive()) {
                // one transform packet per animation step: slow spin, bounded cost
                bd.setYRot((bd.getYRot() + 6f) % 360f);
                return;
            }
        }
        clearSkinEntities(level, pos);
        @SuppressWarnings("unchecked")
        EntityType<Display.BlockDisplay> type = (EntityType<Display.BlockDisplay>)
                (EntityType<?>) com.slimefun.fabric.EntityLookup.byId("block_display");
        Display.BlockDisplay bd = new Display.BlockDisplay(type, level);
        bd.setBlockState(s.skinBlock().defaultBlockState());
        bd.snapTo(pos.getX() + 0.5, pos.getY() + s.skinHeight(), pos.getZ() + 0.5);
        float half = s.skinScale() / 2f;
        bd.setTransformation(new com.mojang.math.Transformation(
                new org.joml.Vector3f(-half, 0f, -half),
                new org.joml.Quaternionf(),
                new org.joml.Vector3f(s.skinScale(), s.skinScale(), s.skinScale()),
                new org.joml.Quaternionf()));
        bd.setNoGravity(true);
        bd.addTag(SKIN_TAG);
        level.addFreshEntity(bd);
        state.putString("hz_skin", bd.getUUID().toString());
        st.touchMachines();
    }

    private static void clearSkin(ServerLevel level, BlockPos pos, CompoundTag state,
            SlimefunStorage st) {
        if (!state.getStringOr("hz_skin", "").isEmpty()) {
            state.remove("hz_skin");
            st.touchMachines();
        }
        clearSkinEntities(level, pos);
    }

    /**
     * Positional cleanup: discards every skin display entity inside the
     * structure's bounding box. Does not depend on machineState surviving,
     * so breaking the controller (which wipes state) still never leaves
     * entities behind.
     */
    private static void clearSkinEntities(ServerLevel level, BlockPos pos) {
        AABB box = new AABB(pos).inflate(4.0, 5.0, 4.0);
        for (Display.BlockDisplay e : level.getEntitiesOfClass(Display.BlockDisplay.class, box)) {
            if (e.entityTags().contains(SKIN_TAG)) {
                e.discard();
            }
        }
    }

    /** Test hook: number of live skin entities near a controller. */
    public static int skinCount(ServerLevel level, BlockPos pos) {
        AABB box = new AABB(pos).inflate(4.0, 5.0, 4.0);
        int n = 0;
        for (Display.BlockDisplay e : level.getEntitiesOfClass(Display.BlockDisplay.class, box)) {
            if (e.entityTags().contains(SKIN_TAG)) {
                n++;
            }
        }
        return n;
    }

    /** Atlas Crown prestige cosmetic: visible particles, never hidden state or
     *  gameplay power. Runs at a fixed low cadence independent of structures. */
    public static void tickPrestigeCosmetics(net.minecraft.server.MinecraftServer server) {
        if (server.getTickCount() % 10 != 0) {
            return;
        }
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            atlasCrownTrail(player, server.getTickCount() % 40 == 0);
        }
    }

    /** Emits one crown trail step; public so GameTests exercise the same logic
     *  without depending on the server's absolute tick modulo. */
    public static boolean atlasCrownTrail(ServerPlayer player, boolean sparkle) {
        ItemStack helmet = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        if (!"HZ_ATLAS_CROWN".equals(SlimefunItems.idOf(helmet))) {
            return false;
        }
        player.level().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                player.getX(), player.getY() + 1.9, player.getZ(), 1,
                0.18, 0.04, 0.18, 0.0);
        if (sparkle) {
            player.level().sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                    player.getX(), player.getY() + 1.4, player.getZ(), 3,
                    0.25, 0.35, 0.25, 0.02);
        }
        return true;
    }

    // ---------------- tick loop ----------------

    private static final Deque<String> PENDING = new ArrayDeque<>();

    private static void tick(net.minecraft.server.MinecraftServer server) {
        serverTick++;
        expireGhosts(server);
        tickGenesisCeremonies(server, false);
        tickPrestigeCosmetics(server);
        if (STRUCTURES.isEmpty()) {
            return;
        }
        if (PENDING.isEmpty()) {
            SlimefunStorage st = SlimefunStorage.get(server);
            long duePhase = Math.floorMod(serverTick, VALIDATION_INTERVAL_TICKS);
            for (String controllerId : BY_CONTROLLER.keySet()) {
                for (String key : st.keysWithId(controllerId)) {
                    // A full multiblock scan is hundreds of block lookups. Running
                    // two scans every tick made even a handful of endgame controllers
                    // dominate the server thread; stagger controllers deterministically
                    // so each is normally revalidated within one second while the
                    // per-tick cap still bounds bursts.
                    if (Math.floorMod(key.hashCode(), VALIDATION_INTERVAL_TICKS) == duePhase) {
                        PENDING.add(key);
                    }
                }
            }
            if (PENDING.isEmpty()) {
                return;
            }
        }
        for (int i = 0; i < VALIDATIONS_PER_TICK && !PENDING.isEmpty(); i++) {
            String key = PENDING.poll();
            int[] parts = parseKey(key);
            if (parts == null) {
                continue;
            }
            ServerLevel level = levelFor(server, key.substring(0, key.indexOf(';')));
            if (level == null || !level.isLoaded(new BlockPos(parts[0], parts[1], parts[2]))) {
                continue;
            }
            BlockPos pos = new BlockPos(parts[0], parts[1], parts[2]);
            String id = SlimefunBlocks.idAt(level, pos);
            Structure s = id == null ? null : BY_CONTROLLER.get(id);
            if (s == null) {
                // controller gone or replaced: positional cleanup still applies
                clearSkinEntities(level, pos);
                continue;
            }
            validateAndUpdate(level, pos, s);
        }
    }

    private static int[] parseKey(String key) {
        try {
            String[] split = key.split(";");
            return new int[] {Integer.parseInt(split[1]), Integer.parseInt(split[2]),
                    Integer.parseInt(split[3])};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String key(Level level, BlockPos pos) {
        return level.dimension().identifier().toString() + ";" + pos.getX() + ";" + pos.getY()
                + ";" + pos.getZ();
    }
}

package com.slimefun.fabric.androids;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Programmable androids (Slimefun4 port, faithful-lite): an android head
 * consumes fuel for actions. Miner/Woodcutter dig the block in front then
 * move into it; Farmer harvests mature crops nearby; Fisherman rolls the
 * fishing loot table; Butcher slaughters animals. Tier 1 = solid fuel,
 * tier 2 = liquid buckets, tier 3 = nuclear.
 */
public final class Androids {

    private static final int ACTION_DELAY = 40; // ticks between actions

    private Androids() {}

    private enum Fuel {SOLID, LIQUID, NUCLEAR}

    /** fuel item id -> action ticks it provides, per fuel class. */
    private static int fuelTicks(Fuel kind, ItemStack s) {
        String id = SlimefunItems.idOf(s);
        return switch (kind) {
            case SOLID -> {
                if (s.is(Items.COAL_BLOCK)) yield 80;
                if (s.is(Items.BLAZE_ROD)) yield 45;
                if (s.is(Items.DRIED_KELP_BLOCK)) yield 70;
                if (s.is(Items.COAL) || s.is(Items.CHARCOAL)) yield 8;
                if (s.is(Items.BAMBOO)) yield 1;
                if (s.is(net.minecraft.tags.ItemTags.LOGS)) yield 2;
                if (s.is(net.minecraft.tags.ItemTags.PLANKS)) yield 1;
                yield 0;
            }
            case LIQUID -> {
                if (s.is(Items.LAVA_BUCKET)) yield 100;
                if ("BUCKET_OF_OIL".equals(id)) yield 200;
                if ("BUCKET_OF_FUEL".equals(id)) yield 500;
                yield 0;
            }
            case NUCLEAR -> switch (id) {
                case "URANIUM" -> 2500;
                case "NEPTUNIUM" -> 1200;
                case "BOOSTED_URANIUM" -> 3000;
                default -> 0;
            };
        };
    }

    private static Fuel fuelSource(String sfId) {
        if (sfId.contains("_2")) {
            return Fuel.LIQUID;
        }
        if (sfId.contains("_3")) {
            return Fuel.NUCLEAR;
        }
        return Fuel.SOLID;
    }


    public static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (id != null && id.startsWith("PROGRAMMABLE_ANDROID")) {
                String key = level.dimension().identifier().toString()
                        + ";" + hit.getBlockPos().getX() + ";" + hit.getBlockPos().getY()
                        + ";" + hit.getBlockPos().getZ();
                openMenu(player, key, id);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % ACTION_DELAY != 0) {
                return;
            }
            SlimefunStorage st = SlimefunStorage.get(server);
            for (Map.Entry<String, String> e : st.blockMap().entrySet()) {
                if (!e.getValue().startsWith("PROGRAMMABLE_ANDROID")
                        || com.slimefun.fabric.SlimefunCommands.tickSkipped(e.getKey())) {
                    continue;
                }
                tick(st, server, e.getKey(), e.getValue());
            }
        });
    }

    /** @internal exposed for game tests */
    public static void tick(SlimefunStorage st, net.minecraft.server.MinecraftServer server,
            String key, String sfId) {
        String[] p = key.split(";");
        ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.Identifier.parse(p[0])));
        if (level == null) {
            return;
        }
        BlockPos pos = new BlockPos(Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                Integer.parseInt(p[3]));
        CompoundTag state = st.machineState(key);
        Fuel kind = fuelSource(sfId);

        // consume fuel -> action ticks
        if (state.getIntOr("fuel", 0) <= 0) {
            ListTag inv = state.getListOrEmpty("in");
            for (int i = 0; i < inv.size(); i++) {
                ItemStack s = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                int ticks = s.isEmpty() ? 0 : fuelTicks(kind, s);
                if (ticks > 0) {
                    s.shrink(1);
                    writeSlot(inv, i, s, state, "in");
                    state.putInt("fuel", ticks);
                    break;
                }
            }
        }
        if (state.getIntOr("fuel", 0) <= 0) {
            return;
        }

        if (state.getBooleanOr("paused", true)) {
            // SF4 places androids paused — the owner resumes via the GUI.
            state.putBoolean("paused", true);
            return;
        }

        // Script interpreter — ProgrammableAndroid.tick port. One instruction
        // per action tick; fuel-1 per executed instruction; index wraps to 0.
        String[] script = Instructions.parse(
                state.getStringOr("script", Instructions.DEFAULT_SCRIPT));
        int index = state.getIntOr("index", 0) + 1;
        if (index >= script.length) {
            index = 0;
        }
        Instructions ins = Instructions.byName(script[index]);
        if (ins == null) {
            state.putInt("index", index);
            return;
        }
        if (!Instructions.androidType(sfId).allows(ins.type())) {
            state.putInt("index", index);
            return; // instruction not supported — skip but advance
        }
        Direction facing = storedFacing(level, pos, state);
        // write position state before executing so move() carries it over
        state.putInt("index", index);
        state.putInt("fuel", state.getIntOr("fuel", 0) - 1);
        execute(ins, st, level, pos, key, state, facing, kind);
        st.touchMachines();
    }

    /**
     * The android's stored rotation (BlockFace in N/E/S/W), falling back to
     * the skull block's facing on first run — Slimefun4 stores "rotation" as
     * block data the same way.
     */
    private static Direction storedFacing(ServerLevel level, BlockPos pos, CompoundTag state) {
        Direction d = switch (state.getStringOr("rotation", "")) {
            case "EAST" -> Direction.EAST;
            case "SOUTH" -> Direction.SOUTH;
            case "WEST" -> Direction.WEST;
            case "NORTH" -> Direction.NORTH;
            default -> null;
        };
        if (d == null) {
            d = facingOf(level.getBlockState(pos));
            if (!d.getAxis().isHorizontal()) {
                d = Direction.NORTH;
            }
            state.putString("rotation", d.name());
        }
        return d;
    }

    private static Direction facingOf(BlockState st) {
        if (st.is(Blocks.PLAYER_WALL_HEAD) && st.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return st.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        if (st.is(Blocks.PLAYER_HEAD) && st.hasProperty(net.minecraft.world.level.block.SkullBlock.ROTATION)) {
            int rot = st.getValue(net.minecraft.world.level.block.SkullBlock.ROTATION);
            return Direction.fromYRot(rot * 22.5);
        }
        return Direction.NORTH;
    }

    private static void execute(Instructions ins, SlimefunStorage st, ServerLevel level,
            BlockPos pos, String key, CompoundTag state, Direction facing, Fuel kind) {
        BlockPos front = pos.relative(facing);
        switch (ins) {
            case START, WAIT -> { }
            case REPEAT -> state.putInt("index", 0);
            case TURN_LEFT -> turn(level, pos, state, facing, true);
            case TURN_RIGHT -> turn(level, pos, state, facing, false);
            case GO_FORWARD -> moveOnly(st, level, pos, front, key, state, facing);
            case GO_UP -> moveOnly(st, level, pos, pos.above(), key, state, facing);
            case GO_DOWN -> moveOnly(st, level, pos, pos.below(), key, state, facing);
            case DIG_FORWARD -> dig(st, level, front, state);
            case DIG_UP -> dig(st, level, pos.above(), state);
            case DIG_DOWN -> dig(st, level, pos.below(), state);
            case MOVE_AND_DIG_FORWARD -> digAndMove(st, level, pos, front, key, state, facing, false);
            case MOVE_AND_DIG_UP -> digAndMove(st, level, pos, pos.above(), key, state, facing, false);
            case MOVE_AND_DIG_DOWN -> digAndMove(st, level, pos, pos.below(), key, state, facing, false);
            case CHOP_TREE -> chop(st, level, front, state);
            case CATCH_FISH -> fish(level, pos, state);
            case FARM_FORWARD, FARM_EXOTIC_FORWARD -> harvestAt(level, front, state);
            case FARM_DOWN, FARM_EXOTIC_DOWN -> harvestAt(level, pos.below(), state);
            case ATTACK_MOBS_ANIMALS -> attack(level, front, state, e -> true);
            case ATTACK_MOBS -> attack(level, front, state,
                    e -> e instanceof net.minecraft.world.entity.monster.Monster);
            case ATTACK_ANIMALS -> attack(level, front, state,
                    e -> e instanceof net.minecraft.world.entity.animal.Animal);
            case ATTACK_ANIMALS_ADULT -> attack(level, front, state,
                    e -> e instanceof net.minecraft.world.entity.animal.Animal
                            && !((net.minecraft.world.entity.animal.Animal) e).isBaby());
            case INTERFACE_ITEMS -> depositItems(level, front, state);
            case INTERFACE_FUEL -> refuel(level, front, state, kind);
        }
    }

    private static void turn(ServerLevel level, BlockPos pos, CompoundTag state,
            Direction facing, boolean left) {
        // SF4 cycles [N,E,S,W]: TURN_LEFT = -1, TURN_RIGHT = +1
        Direction d = left ? facing.getCounterClockWise() : facing.getClockWise();
        state.putString("rotation", d.name());
        BlockState bs = level.getBlockState(pos);
        if (bs.is(Blocks.PLAYER_HEAD)
                && bs.hasProperty(net.minecraft.world.level.block.SkullBlock.ROTATION)) {
            level.setBlock(pos, bs.setValue(
                    net.minecraft.world.level.block.SkullBlock.ROTATION, rotationOf(d)), 3);
        }
    }

    private static void dig(SlimefunStorage st, ServerLevel level, BlockPos target,
            CompoundTag state) {
        BlockState bs = level.getBlockState(target);
        if (bs.isAir() || bs.getDestroySpeed(level, target) < 0) {
            return;
        }
        String sfId = SlimefunBlocks.idAt(level, target);
        if (sfId != null && (sfId.startsWith("PROGRAMMABLE_ANDROID")
                || sfId.contains("AUTO_CRAFTER") || sfId.endsWith("_ASSEMBLER")
                || "GPS_TRANSMITTER".equals(sfId))) {
            return; // BlockBreakHandler(allowAndroids=false) upstream
        }
        breakInto(st, level, target, state);
    }

    private static void chop(SlimefunStorage st, ServerLevel level, BlockPos front,
            CompoundTag state) {
        if (level.getBlockState(front).is(BlockTags.LOGS)) {
            collectTree(st, level, front, state);
        }
    }

    /** Kill matching living entities in a 1x2 box ahead of the android. */
    private static void attack(ServerLevel level, BlockPos front, CompoundTag state,
            java.util.function.Predicate<net.minecraft.world.entity.LivingEntity> filter) {
        AABB box = AABB.unitCubeFromLowerCorner(
                net.minecraft.world.phys.Vec3.atLowerCornerOf(front)).inflate(0, 1, 0);
        for (Entity e : level.getEntities((Entity) null, box,
                en -> en instanceof net.minecraft.world.entity.LivingEntity le
                        && le.isAlive()
                        && !(en instanceof net.minecraft.world.entity.player.Player)
                        && filter.test(le))) {
            var le = (net.minecraft.world.entity.LivingEntity) e;
            var source = level.damageSources().generic();
            le.getType().getDefaultLootTable()
                    .ifPresent(lt -> le.dropFromLootTable(level, source, false, lt));
            // ButcherAndroidListener bonus drops + experience
            var rand = level.getRandom();
            if (e.getType() == net.minecraft.world.entity.EntityTypes.WITHER_SKELETON
                    && rand.nextInt(250) < 2) {
                pushOut(state, new ItemStack(
                        net.minecraft.world.item.Items.WITHER_SKELETON_SKULL));
            }
            if (e.getType() == net.minecraft.world.entity.EntityTypes.BLAZE) {
                pushOut(state, new ItemStack(net.minecraft.world.item.Items.BLAZE_ROD));
            }
            if (e.getType() == net.minecraft.world.entity.EntityTypes.VINDICATOR) {
                pushOut(state, new ItemStack(net.minecraft.world.item.Items.EMERALD,
                        1 + rand.nextInt(2)));
            }
            var orb = new net.minecraft.world.entity.ExperienceOrb(level,
                    e.getX(), e.getY(), e.getZ(), 1 + rand.nextInt(6));
            level.addFreshEntity(orb);
            le.discard();
        }
        // pull the drops lying in front into the android's output slots
        for (var ie : level.getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(
                        net.minecraft.world.entity.item.ItemEntity.class), box, ie -> true)) {
            ItemStack it = ((net.minecraft.world.entity.item.ItemEntity) ie).getItem();
            pushOut(state, it.copy());
            ie.discard();
        }
    }

    private static boolean harvestAt(ServerLevel level, BlockPos p, CompoundTag state) {
        BlockState s = level.getBlockState(p);
        if (s.getBlock() instanceof CropBlock crop && crop.isMaxAge(s)) {
            var drops = net.minecraft.world.level.block.Block.getDrops(s, level, p,
                    level.getBlockEntity(p));
            level.setBlock(p, crop.getStateForAge(0), 3);
            for (ItemStack d : drops) {
                pushOut(state, d);
            }
            return true;
        }
        return false;
    }

    /**
     * Open the android UI — the regular machine slots plus an "Edit Script"
     * book and a pause/resume toggle (Slimefun4 ProgrammableAndroid menu).
     */
    public static void openMenu(net.minecraft.world.entity.player.Player player,
            String posKey, String sfId) {
        net.minecraft.nbt.CompoundTag st = SlimefunStorage.get(
                player.level().getServer()).machineState(posKey);
        boolean paused = st.getBooleanOr("paused", false);
        ItemStack edit = new ItemStack(Items.WRITABLE_BOOK);
        edit.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("Edit Script"));
        ItemStack pause = new ItemStack(paused ? Items.DYE.lime() : Items.REDSTONE_TORCH);
        pause.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal(paused ? "Resume" : "Pause"));
        java.util.Map<Integer, ItemStack> icons = java.util.Map.of(4, edit, 45, pause);
        com.slimefun.fabric.electric.MachineMenu.open(player, posKey, "Android - " + sfId,
                icons, (slot, button, type, sp, key) -> {
                    if (slot == 4) {
                        ScriptMenu.open(sp, key, sfId);
                        return true;
                    }
                    if (slot == 45) {
                        SlimefunStorage storage = SlimefunStorage.get(sp.level().getServer());
                        net.minecraft.nbt.CompoundTag s = storage.machineState(key);
                        s.putBoolean("paused", !s.getBooleanOr("paused", false));
                        storage.touchMachines();
                        openMenu(sp, key, sfId);
                        return true;
                    }
                    return false;
                });
    }

    private static void depositItems(ServerLevel level, BlockPos faced, CompoundTag state) {
        if (!(level.getBlockEntity(faced) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity disp)) {
            return;
        }
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < out.size(); i++) {
            ItemStack stack = Electric.decodeStack(out.getCompoundOrEmpty(i));
            if (stack.isEmpty()) {
                continue;
            }
            for (int s = 0; s < disp.getContainerSize() && !stack.isEmpty(); s++) {
                ItemStack cur = disp.getItem(s);
                if (cur.isEmpty()) {
                    disp.setItem(s, stack.copy());
                    stack.setCount(0);
                } else if (ItemStack.isSameItemSameComponents(cur, stack)
                        && cur.getCount() < cur.getMaxStackSize()) {
                    int move = Math.min(stack.getCount(), cur.getMaxStackSize() - cur.getCount());
                    cur.grow(move);
                    stack.shrink(move);
                    disp.setItem(s, cur);
                }
            }
            writeSlot(out, i, stack, state, "out");
        }
        disp.setChanged();
    }

    private static void refuel(ServerLevel level, BlockPos faced, CompoundTag state, Fuel kind) {
        if (!(level.getBlockEntity(faced) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity disp)) {
            return;
        }
        ListTag inv = state.getListOrEmpty("in");
        for (int s = 0; s < disp.getContainerSize(); s++) {
            ItemStack fuel = disp.getItem(s);
            if (fuel.isEmpty() || fuelTicks(kind, fuel) <= 0) {
                continue;
            }
            // merge into the android's input slots
            for (int i = 0; i < inv.size(); i++) {
                ItemStack cur = Electric.decodeStack(inv.getCompoundOrEmpty(i));
                if (cur.isEmpty()) {
                    writeSlot(inv, i, fuel.copy(), state, "in");
                    fuel.setCount(0);
                    break;
                }
                if (ItemStack.isSameItemSameComponents(cur, fuel)
                        && cur.getCount() < cur.getMaxStackSize()) {
                    int move = Math.min(fuel.getCount(), cur.getMaxStackSize() - cur.getCount());
                    cur.grow(move);
                    fuel.shrink(move);
                    writeSlot(inv, i, cur, state, "in");
                    if (fuel.isEmpty()) {
                        break;
                    }
                }
            }
            disp.setItem(s, fuel.isEmpty() ? ItemStack.EMPTY : fuel);
            disp.setChanged();
        }
    }

        // ---------------- actions ----------------

    private static boolean digAndMove(SlimefunStorage st, ServerLevel level, BlockPos pos,
            BlockPos front, String key, CompoundTag state, Direction facing, boolean logsOnly) {
        BlockState target = level.getBlockState(front);
        if (target.isAir()) {
            return false;
        }
        String sfTarget = SlimefunBlocks.idAt(level, front);
        if (sfTarget != null && (sfTarget.startsWith("PROGRAMMABLE_ANDROID")
                || sfTarget.contains("AUTO_CRAFTER") || sfTarget.endsWith("_ASSEMBLER")
                || "GPS_TRANSMITTER".equals(sfTarget))) {
            return false; // BlockBreakHandler(allowAndroids=false) upstream
        }
        if (target.getDestroySpeed(level, front) < 0) {
            return false; // bedrock/barrier — SlimefunTag.UNBREAKABLE_MATERIALS
        }
        if (logsOnly && !target.is(BlockTags.LOGS)) {
            return false;
        }
        if (logsOnly) {
            // chop the contiguous trunk (up to 24 logs)
            collectTree(st, level, front, state);
        } else {
            breakInto(st, level, front, state);
        }
        return move(st, level, pos, front, key, state, facing);
    }

    private static void collectTree(SlimefunStorage st, ServerLevel level, BlockPos start,
            CompoundTag state) {
        Set<BlockPos> seen = new java.util.HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        int broken = 0;
        while (!queue.isEmpty() && broken < 24) {
            BlockPos p = queue.poll();
            BlockState log = level.getBlockState(p);
            if (!seen.add(p) || !log.is(BlockTags.LOGS)) {
                continue;
            }
            breakInto(st, level, p, state);
            // SF4 WoodcutterAndroid.replant: the ground-level log regrows
            // as its sapling when the soil below suits it.
            if (p.getY() == start.getY()) {
                replant(level, p, log);
            }
            broken++;
            for (Direction d : Direction.values()) {
                queue.add(p.relative(d));
            }
        }
    }

    private static void replant(ServerLevel level, BlockPos p, BlockState log) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getKey(log.getBlock()).getPath();
        String saplingId;
        Block soil;
        if (id.contains("crimson")) {
            saplingId = "crimson_fungus";
            soil = null;
        } else if (id.contains("warped")) {
            saplingId = "warped_fungus";
            soil = null;
        } else if (id.contains("mangrove")) {
            saplingId = "mangrove_propagule";
            soil = null;
        } else {
            String base = id.contains("dark_oak") ? "dark_oak"
                    : id.contains("pale_oak") ? "pale_oak"
                    : id.contains("oak") ? "oak"
                    : id.contains("birch") ? "birch"
                    : id.contains("jungle") ? "jungle"
                    : id.contains("spruce") ? "spruce"
                    : id.contains("acacia") ? "acacia"
                    : id.contains("cherry") ? "cherry" : null;
            saplingId = base == null ? null : base + "_sapling";
            soil = null;
        }
        if (saplingId == null) {
            return;
        }
        Block sapling = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getValue(net.minecraft.resources.Identifier
                        .withDefaultNamespace(saplingId));
        if (sapling == null) {
            return;
        }
        BlockState below = level.getBlockState(p.below());
        boolean ok = saplingId.contains("fungus")
                ? fungusSoil(below)
                : saplingId.equals("mangrove_propagule")
                        ? below.is(Blocks.MUD) || below.is(Blocks.CLAY) || dirtSoil(below)
                        : dirtSoil(below);
        if (ok) {
            level.setBlock(p, sapling.defaultBlockState(), 3);
        } else {
            Block.popResource(level, p, new ItemStack(sapling));
        }
    }

    /** SlimefunTag.DIRT_VARIANTS. */
    private static boolean dirtSoil(BlockState s) {
        return s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.FARMLAND)
                || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MYCELIUM) || s.is(Blocks.PODZOL)
                || s.is(Blocks.MUD) || s.is(Blocks.ROOTED_DIRT) || s.is(Blocks.DIRT_PATH);
    }

    /** SlimefunTag.FUNGUS_SOIL = nylium + soul_soil + dirt_variants. */
    private static boolean fungusSoil(BlockState s) {
        return s.is(Blocks.CRIMSON_NYLIUM) || s.is(Blocks.WARPED_NYLIUM)
                || s.is(Blocks.SOUL_SOIL) || dirtSoil(s);
    }

    private static void breakInto(SlimefunStorage st, ServerLevel level, BlockPos pos,
            CompoundTag state) {
        String sfId = SlimefunBlocks.idAt(level, pos);
        if (sfId != null) {
            // SF4 onAndroidBreak: the sf item + block contents go into the
            // android's output instead of world drops.
            ItemStack sfStack = SlimefunItems.get(sfId) != null
                    ? SlimefunItems.stack(sfId) : ItemStack.EMPTY;
            if (!sfStack.isEmpty()) {
                pushOut(state, sfStack);
            }
            String dim = level.dimension().identifier().toString();
            ItemStack ped = st.pedestalItem(dim, pos.getX(), pos.getY(), pos.getZ());
            if (!ped.isEmpty()) {
                pushOut(state, ped);
            }
            String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
            collectState(st, level, key, state);
            collectState(st, level, "cargo:" + key, state);
            st.clearPedestal(dim, pos.getX(), pos.getY(), pos.getZ());
            st.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
            st.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
            st.clearMachineState(key);
            st.clearMachineState("cargo:" + key);
            st.clearCharge(key);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            return;
        }
        BlockState target = level.getBlockState(pos);
        var drops = net.minecraft.world.level.block.Block.getDrops(target, level, pos,
                level.getBlockEntity(pos));
        level.destroyBlock(pos, false);
        for (ItemStack d : drops) {
            pushOut(state, d);
        }
    }

    private static void collectState(SlimefunStorage st, ServerLevel level, String key,
            CompoundTag state) {
        CompoundTag m = st.machineState(key);
        if (m == null) {
            return;
        }
        for (String listKey : new String[] {"in", "out", "items"}) {
            for (var t : m.getListOrEmpty(listKey)) {
                ItemStack s = Electric.decodeStack(
                        t instanceof CompoundTag c ? c : new CompoundTag());
                if (!s.isEmpty()) {
                    pushOut(state, s);
                }
            }
        }
    }

    /** Move the android head into the target position (Slimefun4 move semantics). */
    private static boolean move(SlimefunStorage st, ServerLevel level, BlockPos from, BlockPos to,
            String key, CompoundTag state, Direction facing) {
        String dim = level.dimension().identifier().toString();
        String owner = st.blockOwner(dim, from.getX(), from.getY(), from.getZ());
        String sfId = st.blockId(dim, from.getX(), from.getY(), from.getZ());
        level.setBlock(to, Blocks.PLAYER_HEAD.defaultBlockState()
                .setValue(net.minecraft.world.level.block.SkullBlock.ROTATION,
                        rotationOf(facing)), 3);
        level.destroyBlock(from, false);
        st.removeBlock(dim, from.getX(), from.getY(), from.getZ());
        st.putBlock(dim, to.getX(), to.getY(), to.getZ(), sfId);
        st.putBlockOwner(dim, to.getX(), to.getY(), to.getZ(), owner);
        String newKey = dim + ";" + to.getX() + ";" + to.getY() + ";" + to.getZ();
        st.moveMachineState(key, newKey);
        st.touchMachines();
        return true;
    }

    private static int rotationOf(Direction d) {
        return (int) Math.round(-d.toYRot() / 22.5) & 15;
    }

    private static boolean moveOnly(SlimefunStorage st, ServerLevel level, BlockPos pos,
            BlockPos front, String key, CompoundTag state, Direction facing) {
        if (!level.getBlockState(front).isAir()) {
            return false;
        }
        return move(st, level, pos, front, key, state, facing);
    }


    private static boolean fish(ServerLevel level, BlockPos pos, CompoundTag state) {
        boolean water = false;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (level.getBlockState(p).getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
                water = true;
                break;
            }
        }
        if (!water) {
            return false;
        }
        LootParams params = new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, new ItemStack(Items.FISHING_ROD))
                .create(LootContextParamSets.FISHING);
        var table = level.getServer().reloadableRegistries().getLootTable(
                net.minecraft.world.level.storage.loot.BuiltInLootTables.FISHING);
        List<ItemStack> loot = table.getRandomItems(params);
        for (ItemStack d : loot) {
            pushOut(state, d);
        }
        return !loot.isEmpty();
    }


    // ---------------- inventory helpers ----------------

    private static void pushOut(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                writeSlot(out, i, stack, state, "out");
                return;
            }
            if (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() + stack.getCount() <= 64) {
                ItemStack merged = cur.copy();
                merged.grow(stack.getCount());
                writeSlot(out, i, merged, state, "out");
                return;
            }
        }
    }

    private static void writeSlot(ListTag inv, int i, ItemStack s, CompoundTag state, String key) {
        while (inv.size() <= i) {
            inv.add(new CompoundTag());
        }
        inv.set(i, Electric.encodeStack(s.isEmpty() ? ItemStack.EMPTY : s));
        state.put(key, inv);
    }
}

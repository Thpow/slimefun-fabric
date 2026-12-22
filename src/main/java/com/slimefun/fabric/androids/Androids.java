package com.slimefun.fabric.androids;

import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.Electric;
import java.util.ArrayList;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * Programmable androids (Slimefun4 port, faithful-lite): an android head
 * consumes fuel for actions. Miner/Woodcutter dig the block in front then
 * move into it; Farmer harvests mature crops nearby; Fisherman rolls the
 * fishing loot table; Butcher slaughters animals. Tier 1 = solid fuel,
 * tier 2 = liquid buckets, tier 3 = nuclear.
 */
public final class Androids {

    private static final int ACTION_DELAY = 10; // upstream custom-ticker-delay default: 0.5s

    private Androids() {}

    private enum Fuel {SOLID, LIQUID, NUCLEAR}

    /** fuel item id -> action ticks it provides, per fuel class. */
    private static int fuelTicks(Fuel kind, ItemStack s) {
        String id = SlimefunItems.idOf(s);
        return switch (kind) {
            case SOLID -> {
                if (s.is(Items.COAL_BLOCK)) yield 160;
                if (s.is(Items.BLAZE_ROD)) yield 90;
                if (s.is(Items.DRIED_KELP_BLOCK)) yield 140;
                if (s.is(Items.COAL) || s.is(Items.CHARCOAL)) yield 16;
                if (s.is(Items.BAMBOO)) yield 2;
                if (s.is(net.minecraft.tags.ItemTags.LOGS)) yield 4;
                if (s.is(net.minecraft.tags.ItemTags.PLANKS)) yield 2;
                yield 0;
            }
            case LIQUID -> {
                if (s.is(Items.LAVA_BUCKET)) yield 200;
                if ("BUCKET_OF_OIL".equals(id)) yield 400;
                if ("BUCKET_OF_FUEL".equals(id)) yield 1000;
                yield 0;
            }
            case NUCLEAR -> switch (id) {
                case "URANIUM" -> 5000;
                case "NEPTUNIUM" -> 2400;
                case "BOOSTED_URANIUM" -> 6000;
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

        // SF4 only consumes fuel while unpaused. Refuelling takes the whole
        // action tick: no instruction is executed until the next tick.
        if (state.getBooleanOr("paused", true)) {
            state.putBoolean("paused", true);
            return;
        }
        if (state.getIntOr("fuel", 0) <= 0) {
            consumeFuel(state, kind);
            st.touchMachines();
            return;
        }

        // ProgrammableAndroid.tick: one instruction per action tick. Fuel is
        // decremented before validation; invalid/unsupported instructions cost
        // fuel but do not advance the script index.
        String[] script = Instructions.parse(
                state.getStringOr("script", Instructions.DEFAULT_SCRIPT));
        int index = state.getIntOr("index", 0) + 1;
        if (index >= script.length) {
            index = 0;
        }
        state.putInt("fuel", state.getIntOr("fuel", 0) - 1);
        Instructions ins = Instructions.byName(script[index]);
        if (ins == null || !Instructions.androidType(sfId).allows(ins.type())) {
            st.touchMachines();
            return;
        }
        Direction facing = storedFacing(level, pos, state);
        if (ins == Instructions.CHOP_TREE) {
            // Woodcutters advance only after the vein in front is exhausted.
            if (chop(st, level, pos.relative(facing), state)) {
                state.putInt("index", index);
            }
        } else {
            // Write position state before executing so move() carries it over.
            state.putInt("index", index);
            execute(ins, st, level, pos, key, state, facing, kind);
        }
        st.touchMachines();
    }

    /** Consume one valid fuel item from the android input buffer. */
    private static void consumeFuel(CompoundTag state, Fuel kind) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            ItemStack fuel = Electric.decodeStack(inv.getCompoundOrEmpty(i));
            int ticks = fuel.isEmpty() ? 0 : fuelTicks(kind, fuel);
            if (ticks > 0) {
                fuel.shrink(1);
                writeSlot(inv, i, fuel, state, "in");
                state.putInt("fuel", ticks);
                if (kind == Fuel.LIQUID) {
                    pushOut(state, new ItemStack(Items.BUCKET));
                }
                return;
            }
        }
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
            case CATCH_FISH -> fish(level, pos, state, tierOf(kind));
            case FARM_FORWARD, FARM_EXOTIC_FORWARD -> harvestAt(level, front, state);
            case FARM_DOWN, FARM_EXOTIC_DOWN -> harvestAt(level, pos.below(), state);
            case ATTACK_MOBS_ANIMALS -> attack(level, pos, facing, tierOf(kind), state, e -> true);
            case ATTACK_MOBS -> attack(level, pos, facing, tierOf(kind), state,
                    e -> e instanceof net.minecraft.world.entity.monster.Monster);
            case ATTACK_ANIMALS -> attack(level, pos, facing, tierOf(kind), state,
                    e -> e instanceof net.minecraft.world.entity.animal.Animal);
            case ATTACK_ANIMALS_ADULT -> attack(level, pos, facing, tierOf(kind), state,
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
        if (bs.isAir() || bs.getDestroySpeed(level, target) < 0
                || SlimefunBlocks.idAt(level, target) != null) {
            return;
        }
        List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(
                bs, level, target, level.getBlockEntity(target), null,
                new ItemStack(Items.DIAMOND_PICKAXE));
        if (!drops.isEmpty() && level.getWorldBorder().isWithinBounds(target)) {
            breakInto(st, level, target, state);
        }
    }

    private static boolean chop(SlimefunStorage st, ServerLevel level, BlockPos front,
            CompoundTag state) {
        if (!level.getWorldBorder().isWithinBounds(front)
                || !level.getBlockState(front).is(BlockTags.LOGS)) {
            return true;
        }
        collectTree(st, level, front, state);
        return false;
    }

    /** Damage one matching entity using ButcherAndroid's tiered radius/facing rules. */
    private static void attack(ServerLevel level, BlockPos androidPos, Direction facing, int tier,
            CompoundTag state, java.util.function.Predicate<net.minecraft.world.entity.LivingEntity> filter) {
        double damage = tier >= 3 ? 20.0 : 4.0 * tier;
        double radius = 4.0 + tier;
        AABB box = new AABB(
                androidPos.getX() - radius, androidPos.getY() - radius, androidPos.getZ() - radius,
                androidPos.getX() + radius, androidPos.getY() + radius, androidPos.getZ() + radius);
        for (Entity entity : level.getEntities((Entity) null, box,
                en -> en instanceof net.minecraft.world.entity.LivingEntity le
                        && le.isAlive()
                        && !(en instanceof net.minecraft.world.entity.player.Player)
                        && !(en instanceof net.minecraft.world.entity.decoration.ArmorStand)
                        && filter.test(le))) {
            boolean inFront = switch (facing) {
                case NORTH -> entity.getZ() < androidPos.getZ();
                case EAST -> entity.getX() > androidPos.getX();
                case SOUTH -> entity.getZ() > androidPos.getZ();
                case WEST -> entity.getX() < androidPos.getX();
                default -> false;
            };
            if (!inFront) {
                continue;
            }
            var living = (net.minecraft.world.entity.LivingEntity) entity;
            living.hurtServer(level, level.damageSources().generic(), (float) damage);
            if (!living.isAlive()) {
                collectButcherDrops(level, living, state);
            }
            break;
        }
    }

    /** ButcherAndroidListener: capture drops, special bonus drops and bonus xp. */
    private static void collectButcherDrops(ServerLevel level,
            net.minecraft.world.entity.LivingEntity killed, CompoundTag state) {
        AABB close = killed.getBoundingBox().inflate(0.5);
        for (var item : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                close, entity -> true)) {
            pushOut(state, item.getItem().copy());
            item.discard();
        }
        var random = level.getRandom();
        if (killed.getType() == net.minecraft.world.entity.EntityTypes.WITHER_SKELETON
                && random.nextInt(250) < 2) {
            pushOut(state, new ItemStack(Items.WITHER_SKELETON_SKULL));
        }
        if (killed.getType() == net.minecraft.world.entity.EntityTypes.BLAZE) {
            pushOut(state, new ItemStack(Items.BLAZE_ROD));
        }
        if (killed.getType() == net.minecraft.world.entity.EntityTypes.VINDICATOR) {
            pushOut(state, new ItemStack(Items.EMERALD, 1 + random.nextInt(2)));
        }
        level.addFreshEntity(new net.minecraft.world.entity.ExperienceOrb(level,
                killed.getX(), killed.getY(), killed.getZ(), 1 + random.nextInt(6)));
    }

    private static boolean harvestAt(ServerLevel level, BlockPos p, CompoundTag state) {
        if (!level.getWorldBorder().isWithinBounds(p)) {
            return false;
        }
        BlockState blockState = level.getBlockState(p);
        var ageProperty = ageProperty(blockState);
        if (ageProperty == null || blockState.getValue(ageProperty) < maxAge(blockState)) {
            return false;
        }
        ItemStack drop = cropDrop(level, blockState);
        if (!drop.isEmpty() && pushOut(state, drop)) {
            level.setBlock(p, blockState.setValue(ageProperty, 0), 3);
            return true;
        }
        return false;
    }

    private static net.minecraft.world.level.block.state.properties.IntegerProperty ageProperty(
            BlockState state) {
        for (var property : new net.minecraft.world.level.block.state.properties.IntegerProperty[] {
                BlockStateProperties.AGE_1, BlockStateProperties.AGE_2, BlockStateProperties.AGE_3,
                BlockStateProperties.AGE_7, BlockStateProperties.AGE_15, BlockStateProperties.AGE_25}) {
            if (state.hasProperty(property)) {
                return property;
            }
        }
        return null;
    }

    private static int maxAge(BlockState state) {
        if (state.is(Blocks.COCOA)) return 2;
        if (state.is(Blocks.WHEAT) || state.is(Blocks.CARROTS) || state.is(Blocks.POTATOES)) return 7;
        if (state.is(Blocks.BEETROOTS) || state.is(Blocks.NETHER_WART)
                || state.is(Blocks.SWEET_BERRY_BUSH)) return 3;
        return Integer.MAX_VALUE;
    }

    /** FarmerAndroid.getDropFromCrop: produce only, no seeds/loot-table drops. */
    private static ItemStack cropDrop(ServerLevel level, BlockState state) {
        var random = level.getRandom();
        if (state.is(Blocks.WHEAT)) return new ItemStack(Items.WHEAT, random.nextInt(2) + 1);
        if (state.is(Blocks.POTATOES)) return new ItemStack(Items.POTATO, random.nextInt(3) + 1);
        if (state.is(Blocks.CARROTS)) return new ItemStack(Items.CARROT, random.nextInt(3) + 1);
        if (state.is(Blocks.BEETROOTS)) return new ItemStack(Items.BEETROOT, random.nextInt(3) + 1);
        if (state.is(Blocks.COCOA)) return new ItemStack(Items.COCOA_BEANS, random.nextInt(3) + 1);
        if (state.is(Blocks.NETHER_WART)) return new ItemStack(Items.NETHER_WART, random.nextInt(3) + 1);
        if (state.is(Blocks.SWEET_BERRY_BUSH)) {
            return new ItemStack(Items.SWEET_BERRIES, random.nextInt(3) + 1);
        }
        return ItemStack.EMPTY;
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
        if (!"ANDROID_INTERFACE_ITEMS".equals(SlimefunBlocks.idAt(level, faced))
                || !(level.getBlockEntity(faced) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity disp)) {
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
        if (!"ANDROID_INTERFACE_FUEL".equals(SlimefunBlocks.idAt(level, faced))
                || !(level.getBlockEntity(faced) instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity disp)) {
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
        boolean unbreakable = target.getDestroySpeed(level, front) < 0;
        List<ItemStack> drops = target.isAir() ? List.of() : net.minecraft.world.level.block.Block.getDrops(
                target, level, front, level.getBlockEntity(front), null,
                new ItemStack(Items.DIAMOND_PICKAXE));
        if (!unbreakable && !drops.isEmpty()) {
            // MinerAndroid explicitly does not break blocks with Slimefun data.
            if (SlimefunBlocks.idAt(level, front) == null
                    && level.getWorldBorder().isWithinBounds(front)) {
                breakInto(st, level, front, state);
                return move(st, level, pos, front, key, state, facing);
            }
            return false;
        }
        // With no mineable drop upstream still attempts movement; this is what
        // lets MOVE_AND_DIG advance through empty space.
        return move(st, level, pos, front, key, state, facing);
    }

    private static void collectTree(SlimefunStorage st, ServerLevel level, BlockPos start,
            CompoundTag state) {
        // Upstream dough Vein.find(target, 160): depth-first expansion through
        // vertical, cardinal and horizontal-diagonal neighbors, then break only
        // the last discovered log per CHOP_TREE action.
        List<BlockPos> vein = new ArrayList<>();
        expandLogVein(level, start, vein);
        if (vein.isEmpty()) {
            return;
        }
        BlockPos p = vein.get(vein.size() - 1);
        BlockState log = level.getBlockState(p);
        // Woodcutters collect the log itself, never a loot-table roll. Even if
        // output is full, upstream still breaks/replants the log.
        pushOut(state, new ItemStack(log.getBlock()));
        if (p.getY() == start.getY()) {
            replant(level, p, log);
        } else {
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    private static final BlockPos[] LOG_VEIN_OFFSETS = {
            new BlockPos(0, 1, 0), new BlockPos(0, -1, 0),
            new BlockPos(0, 0, -1), new BlockPos(1, 0, 0),
            new BlockPos(0, 0, 1), new BlockPos(-1, 0, 0),
            new BlockPos(1, 0, -1), new BlockPos(-1, 0, -1),
            new BlockPos(1, 0, 1), new BlockPos(-1, 0, 1)};

    private static void expandLogVein(ServerLevel level, BlockPos anchor, List<BlockPos> vein) {
        if (vein.size() >= 160) {
            return;
        }
        vein.add(anchor);
        for (BlockPos offset : LOG_VEIN_OFFSETS) {
            BlockPos next = anchor.offset(offset);
            if (!vein.contains(next) && level.getBlockState(next).is(BlockTags.LOGS)) {
                expandLogVein(level, next, vein);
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
            // Upstream drops the sapling and still removes the log when the
            // soil is unsuitable.
            Block.popResource(level, p, new ItemStack(sapling));
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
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
                level.getBlockEntity(pos), null, new ItemStack(Items.DIAMOND_PICKAXE));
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
        if (!level.getBlockState(to).isAir() || to.getY() <= level.getMinY()
                || to.getY() >= level.getMaxY() || !level.getWorldBorder().isWithinBounds(to)) {
            return false;
        }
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


    private static boolean fish(ServerLevel level, BlockPos pos, CompoundTag state, int tier) {
        if (!level.getBlockState(pos.below()).is(Blocks.WATER)) {
            return false;
        }
        if (level.getRandom().nextInt(100) >= 10 * tier) {
            return true;
        }
        pushOut(state, new ItemStack(randomFishingLoot(level)));
        return true;
    }

    private static int tierOf(Fuel kind) {
        return kind == Fuel.NUCLEAR ? 3 : kind == Fuel.LIQUID ? 2 : 1;
    }

    /** FishermanAndroid's weighted custom table; total weight 150. */
    private static net.minecraft.world.item.Item randomFishingLoot(ServerLevel level) {
        int roll = level.getRandom().nextInt(150);
        for (net.minecraft.world.item.Item item : new net.minecraft.world.item.Item[] {
                Items.COD, Items.SALMON, Items.PUFFERFISH, Items.TROPICAL_FISH}) {
            if ((roll -= 25) < 0) {
                return item;
            }
        }
        Object[][] junk = {
                {Items.BONE, 10}, {Items.STRING, 10}, {Items.INK_SAC, 8}, {Items.KELP, 6},
                {Items.STICK, 5}, {Items.ROTTEN_FLESH, 3}, {Items.LEATHER, 2}, {Items.BAMBOO, 3},
                {Items.SADDLE, 1}, {Items.NAME_TAG, 1}, {Items.NAUTILUS_SHELL, 1}};
        for (Object[] entry : junk) {
            if ((roll -= (Integer) entry[1]) < 0) {
                return (net.minecraft.world.item.Item) entry[0];
            }
        }
        return Items.NAUTILUS_SHELL;
    }


    // ---------------- inventory helpers ----------------

    private static boolean pushOut(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6 && !stack.isEmpty(); i++) {
            ItemStack cur = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()) {
                int move = Math.min(stack.getCount(), stack.getMaxStackSize());
                ItemStack inserted = stack.copy();
                inserted.setCount(move);
                writeSlot(out, i, inserted, state, "out");
                stack.shrink(move);
                continue;
            }
            if (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() < cur.getMaxStackSize()) {
                int move = Math.min(stack.getCount(), cur.getMaxStackSize() - cur.getCount());
                cur.grow(move);
                stack.shrink(move);
                writeSlot(out, i, cur, state, "out");
            }
        }
        return stack.isEmpty();
    }

    private static void writeSlot(ListTag inv, int i, ItemStack s, CompoundTag state, String key) {
        while (inv.size() <= i) {
            inv.add(new CompoundTag());
        }
        inv.set(i, Electric.encodeStack(s.isEmpty() ? ItemStack.EMPTY : s));
        state.put(key, inv);
    }
}

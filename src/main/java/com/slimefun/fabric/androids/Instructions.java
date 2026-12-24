package com.slimefun.fabric.androids;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Port of Slimefun4's Instruction enum — the programmable android script
 * vocabulary. Each instruction is gated by the {@link Type} of android that
 * may execute it; {@link Type#isType} mirrors Slimefun4's
 * {@code AndroidType.isType} semantics.
 */
public enum Instructions {
    START(Type.NONE, Items.NETHER_STAR),
    REPEAT(Type.NONE, Items.REPEATING_COMMAND_BLOCK),
    WAIT(Type.NONE, Items.CLOCK),
    GO_FORWARD(Type.NON_FIGHTER, Items.ARROW),
    GO_UP(Type.NON_FIGHTER, Items.ARROW),
    GO_DOWN(Type.NON_FIGHTER, Items.ARROW),
    TURN_LEFT(Type.NONE, Items.GLAZED_TERRACOTTA.magenta()),
    TURN_RIGHT(Type.NONE, Items.GLAZED_TERRACOTTA.lime()),
    DIG_UP(Type.MINER, Items.NETHERITE_PICKAXE),
    DIG_FORWARD(Type.MINER, Items.DIAMOND_PICKAXE),
    DIG_DOWN(Type.MINER, Items.IRON_PICKAXE),
    MOVE_AND_DIG_FORWARD(Type.MINER, Items.GOLDEN_PICKAXE),
    MOVE_AND_DIG_UP(Type.MINER, Items.STONE_PICKAXE),
    MOVE_AND_DIG_DOWN(Type.MINER, Items.WOODEN_PICKAXE),
    ATTACK_MOBS_ANIMALS(Type.FIGHTER, Items.DIAMOND_SWORD),
    ATTACK_MOBS(Type.FIGHTER, Items.IRON_SWORD),
    ATTACK_ANIMALS(Type.FIGHTER, Items.STONE_SWORD),
    ATTACK_ANIMALS_ADULT(Type.FIGHTER, Items.WOODEN_SWORD),
    CHOP_TREE(Type.WOODCUTTER, Items.DIAMOND_AXE),
    CATCH_FISH(Type.FISHERMAN, Items.FISHING_ROD),
    FARM_FORWARD(Type.FARMER, Items.DIAMOND_HOE),
    FARM_DOWN(Type.FARMER, Items.IRON_HOE),
    FARM_EXOTIC_FORWARD(Type.ADVANCED_FARMER, Items.NETHERITE_HOE),
    FARM_EXOTIC_DOWN(Type.ADVANCED_FARMER, Items.GOLDEN_HOE),
    INTERFACE_ITEMS(Type.NONE, Items.HOPPER),
    INTERFACE_FUEL(Type.NONE, Items.COAL);

    public static final int MAX_SCRIPT_LENGTH = 54;
    public static final String DEFAULT_SCRIPT = "START-TURN_LEFT-REPEAT";

    private final Type type;
    private final Item icon;

    Instructions(Type type, Item icon) {
        this.type = type;
        this.icon = icon;
    }

    /** Mirror of Slimefun4 AndroidType. */
    public enum Type {
        NONE, MINER, FARMER, ADVANCED_FARMER, WOODCUTTER, FIGHTER, FISHERMAN, NON_FIGHTER;

        /** Equivalent of {@code android.getAndroidType().isType(required)}. */
        public boolean allows(Type required) {
            return required == NONE || required == this || (required == NON_FIGHTER && this != FIGHTER);
        }
    }

    public Type type() { return type; }
    public Item icon() { return icon; }

    /** The android's own type derived from its item id. */
    public static Type androidType(String sfId) {
        if (sfId.endsWith("_BUTCHER")) return Type.FIGHTER;
        if (sfId.endsWith("_MINER")) return Type.MINER;
        if (sfId.endsWith("_WOODCUTTER")) return Type.WOODCUTTER;
        if (sfId.endsWith("_FISHERMAN")) return Type.FISHERMAN;
        if (sfId.endsWith("_FARMER")) {
            return sfId.equals("PROGRAMMABLE_ANDROID_FARMER") ? Type.FARMER : Type.ADVANCED_FARMER;
        }
        return Type.NONE;
    }

    public static Instructions byName(String name) {
        try {
            return Instructions.valueOf(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Parse "START-DIG_FORWARD-REPEAT" into instruction names; nulls become empty strings. */
    public static String[] parse(String script) {
        if (script == null || script.isEmpty()) {
            script = DEFAULT_SCRIPT;
        }
        return script.split("-", -1);
    }
}

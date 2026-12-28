package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * SlimeTinker experience and promotion. Composition/level state is visible
 * lore only; promotion copies the promoted vanilla item's visible model and
 * equipment components instead of mutating the item's registry base type.
 */
public final class TinkerProgression {

    private static final Pattern LEVEL_LINE = Pattern.compile("Level: (\\d+) \\((\\d+) / (\\d+)\\)");
    private static final Pattern MOD_LINE = Pattern.compile("Modifier Slots: (\\d+)");
    private static final double EXP_GROWTH = 1.3;

    public record Progress(int level, int exp, int requiredExp, int modSlots) {}

    private TinkerProgression() {}

    public static void register() {
        // Kill experience is granted by the upstream EntityKilledListener
        // pipeline in TinkerKillXpMixin.
        // Block-break tool experience is granted inside the drop-settling
        // pipeline (TinkerBlockDropMixin), matching upstream BlockBreakListener.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                    || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getMainHandItem();
            String type = toolType(held);
            BlockState state = level.getBlockState(hit.getBlockPos());
            boolean dirtLike = state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK);
            if (dirtLike && ("HOE".equals(type) || "SHOVEL".equals(type))) {
                addExp(held, 1, sp);
            }
            return InteractionResult.PASS;
        });
    }

    public static boolean isTool(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && id.startsWith("TOOL_") && !id.endsWith("_DUMMY")
                && !"TOOL_INFO".equals(id)
                && TinkerTools.materialFromVisibleLore(stack, 'H') != null;
    }

    public static boolean isArmour(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && id.startsWith("ARMOUR_") && !id.endsWith("_DUMMY")
                && !"ARMOUR_INFO".equals(id)
                && TinkerTools.materialFromVisibleLore(stack, 'P') != null;
    }

    private static String toolType(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (!isTool(stack)) {
            return null;
        }
        if (id.startsWith("TOOL_PICKAXE")) {
            return "PICK";
        }
        for (String type : new String[] {"SHOVEL", "AXE", "HOE", "SWORD"}) {
            if (id.startsWith("TOOL_" + type)) {
                return type;
            }
        }
        return null;
    }

    private static String armourType(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (!isArmour(stack)) {
            return null;
        }
        if (id.startsWith("ARMOUR_HELM")) {
            return "HELMET";
        }
        if (id.startsWith("ARMOUR_CHESTPLATE")) {
            return "CHESTPLATE";
        }
        if (id.startsWith("ARMOUR_LEGGINGS")) {
            return "LEGGINGS";
        }
        if (id.startsWith("ARMOUR_BOOTS")) {
            return "BOOTS";
        }
        return null;
    }

    /** Upstream BlockBreakListener#shouldGrantExp: ageable crops only when mature
     *  and otherwise only the mapped block's matching tool family. */
    public static boolean shouldGrantExp(ItemStack stack, BlockState state) {
        String type = toolType(stack);
        if (type == null) {
            return false;
        }
        IntegerProperty age = ageProperty(state);
        if (age != null) {
            int current = state.getValue(age);
            int max = age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
            return current == max && "HOE".equals(type);
        }
        String mapped = mappedTool(state);
        return type.equals(mapped);
    }

    private static IntegerProperty ageProperty(BlockState state) {
        for (net.minecraft.world.level.block.state.properties.Property<?> property : state.getProperties()) {
            if ("age".equals(property.getName()) && property instanceof IntegerProperty integer) {
                return integer;
            }
        }
        return null;
    }

    private static String mappedTool(BlockState state) {
        if (PICKAXE_BLOCKS.contains(state.getBlock())) {
            return "PICK";
        }
        if (SHOVEL_BLOCKS.contains(state.getBlock())) {
            return "SHOVEL";
        }
        if (AXE_BLOCKS.contains(state.getBlock())) {
            return "AXE";
        }
        if (HOE_BLOCKS.contains(state.getBlock())) {
            return "HOE";
        }
        return null;
    }

    private static final Set<net.minecraft.world.level.block.Block> PICKAXE_BLOCKS = Set.of(
            Blocks.STONE, Blocks.END_STONE, Blocks.TERRACOTTA, Blocks.PRISMARINE,
            Blocks.CRYING_OBSIDIAN, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.MOSSY_COBBLESTONE,
            Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE,
            Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE,
            Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.EMERALD_ORE,
            Blocks.DEEPSLATE_EMERALD_ORE, Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
            Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.NETHER_GOLD_ORE,
            Blocks.NETHER_QUARTZ_ORE, Blocks.GRANITE, Blocks.POLISHED_GRANITE, Blocks.DIORITE,
            Blocks.POLISHED_DIORITE, Blocks.ANDESITE, Blocks.POLISHED_ANDESITE, Blocks.DEEPSLATE,
            Blocks.COBBLED_DEEPSLATE, Blocks.POLISHED_DEEPSLATE, Blocks.CALCITE, Blocks.TUFF,
            Blocks.DRIPSTONE_BLOCK, Blocks.OBSIDIAN, Blocks.ANCIENT_DEBRIS, Blocks.COBBLESTONE,
            Blocks.AMETHYST_CLUSTER, Blocks.GLOWSTONE, Blocks.NETHERRACK);

    private static final Set<net.minecraft.world.level.block.Block> SHOVEL_BLOCKS = Set.of(
            Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.ROOTED_DIRT,
            Blocks.CRIMSON_NYLIUM, Blocks.WARPED_NYLIUM, Blocks.SAND, Blocks.RED_SAND,
            Blocks.GRAVEL, Blocks.CLAY, Blocks.SOUL_SAND, Blocks.SOUL_SOIL, Blocks.MYCELIUM,
            Blocks.MOSS_BLOCK);

    private static final Set<net.minecraft.world.level.block.Block> AXE_BLOCKS = Set.of(
            Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.BIRCH_LOG, Blocks.JUNGLE_LOG,
            Blocks.ACACIA_LOG, Blocks.DARK_OAK_LOG, Blocks.CRIMSON_STEM, Blocks.WARPED_STEM,
            Blocks.STRIPPED_OAK_LOG, Blocks.STRIPPED_SPRUCE_LOG, Blocks.STRIPPED_BIRCH_LOG,
            Blocks.STRIPPED_JUNGLE_LOG, Blocks.STRIPPED_ACACIA_LOG, Blocks.STRIPPED_DARK_OAK_LOG,
            Blocks.STRIPPED_CRIMSON_STEM, Blocks.STRIPPED_WARPED_STEM, Blocks.STRIPPED_OAK_WOOD,
            Blocks.STRIPPED_SPRUCE_WOOD, Blocks.STRIPPED_BIRCH_WOOD, Blocks.STRIPPED_JUNGLE_WOOD,
            Blocks.STRIPPED_ACACIA_WOOD, Blocks.STRIPPED_DARK_OAK_WOOD,
            Blocks.STRIPPED_CRIMSON_HYPHAE, Blocks.STRIPPED_WARPED_HYPHAE, Blocks.OAK_WOOD,
            Blocks.SPRUCE_WOOD, Blocks.BIRCH_WOOD, Blocks.JUNGLE_WOOD, Blocks.ACACIA_WOOD,
            Blocks.DARK_OAK_WOOD, Blocks.CRIMSON_HYPHAE, Blocks.WARPED_HYPHAE, Blocks.CACTUS,
            Blocks.BROWN_MUSHROOM_BLOCK, Blocks.RED_MUSHROOM_BLOCK, Blocks.MUSHROOM_STEM,
            Blocks.PUMPKIN, Blocks.MELON);

    private static final Set<net.minecraft.world.level.block.Block> HOE_BLOCKS = Set.of(
            Blocks.SEA_PICKLE, Blocks.VINE, Blocks.GLOW_LICHEN, Blocks.LILY_PAD);

    public static Progress progress(ItemStack stack) {
        int level = 0;
        int exp = 0;
        int required = 100;
        int slots = 0;
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore != null) {
            for (Component line : lore.lines()) {
                String text = line.getString();
                Matcher levelMatcher = LEVEL_LINE.matcher(text);
                if (levelMatcher.matches()) {
                    level = Integer.parseInt(levelMatcher.group(1));
                    exp = Integer.parseInt(levelMatcher.group(2));
                    required = Integer.parseInt(levelMatcher.group(3));
                }
                Matcher modMatcher = MOD_LINE.matcher(text);
                if (modMatcher.matches()) {
                    slots = Integer.parseInt(modMatcher.group(1));
                }
            }
        }
        return new Progress(level, exp, required, slots);
    }

    /** Upstream Experience#addExp, including overflow discard and one-level-per-call. */
    public static void addExp(ItemStack stack, int amount, ServerPlayer player) {
        addExp(stack, amount, player, true);
    }

    /** Upstream Experience#addExp. toolAction selects the emerald modifier
     *  behavior: tool actions (block break/interact) add the level flat, while
     *  kill rewards multiply by 10% per level. */
    public static void addExp(ItemStack stack, int amount, ServerPlayer player, boolean toolAction) {
        if ((!isTool(stack) && !isArmour(stack)) || amount <= 0) {
            return;
        }
        int emeraldLevel = TinkerMods.state(stack, "EMERALD").level();
        if (emeraldLevel > 0) {
            amount = toolAction ? amount + emeraldLevel
                    : (int) Math.ceil(amount * (1 + emeraldLevel * 0.1));
        }
        String rod = TinkerTools.materialFromVisibleLore(stack, 'R');
        if ("COPPER".equals(rod)) {
            player.giveExperiencePoints(amount);
            return;
        }
        if ("COPPER_SINGULARITY".equals(rod)) {
            player.giveExperiencePoints((int) Math.ceil(amount * 1.5));
            return;
        }

        Progress old = progress(stack);
        int level = old.level();
        int exp = old.exp();
        int required = old.requiredExp();
        int slots = old.modSlots();
        boolean promoted = false;
        if (exp + amount >= required) {
            level++;
            slots++;
            required = (int) (required * EXP_GROWTH);
            exp = 0;
            promoted = promote(stack, level);
            player.sendSystemMessage(Component.literal(
                    "Your assembled tool has leveled up! +1 Modifier Slot"));
            silverChecks(stack, player);
        } else {
            exp += amount;
        }
        rewriteLore(stack, new Progress(level, exp, required, slots));
        if (promoted) {
            player.sendSystemMessage(Component.literal("Your tool has been promoted!"));
        }
    }

    /** Upstream Experience#silverChecks: on level-up a silver/silver-singularity
     *  head (tool) or links (armour) grants 1 (or 1-3 for singularity) random
     *  enchantment increments. */
    private static void silverChecks(ItemStack stack, ServerPlayer player) {
        boolean tool = isTool(stack);
        String material = TinkerTools.materialFromVisibleLore(stack, tool ? 'H' : 'L');
        if (material == null || !(material.equals("SILVER") || material.equals("SILVER_SINGULARITY"))) {
            return;
        }
        int number = material.equals("SILVER_SINGULARITY") ? 3 : 1;
        int count = java.util.concurrent.ThreadLocalRandom.current().nextInt(1, number + 1);
        var registry = player.level().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        java.util.List<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> all = new java.util.ArrayList<>();
        registry.listElements().forEach(all::add);
        for (int i = 0; i < count; i++) {
            var enchant = all.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(all.size()));
            var enchantments = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                    stack.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                            net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY));
            enchantments.set(enchant, enchantments.getLevel(enchant) + 1);
            stack.set(net.minecraft.core.component.DataComponents.ENCHANTMENTS, enchantments.toImmutable());
        }
        player.sendSystemMessage(Component.literal(
                "It also gained [" + count + "] random enchantment(s)! Hope it's good :>"));
    }

    private static boolean promote(ItemStack stack, int level) {
        Item target = promotedBase(stack, level);
        if (target == null) {
            return false;
        }
        ItemStack reference = new ItemStack(target);
        copy(stack, reference, DataComponents.TOOL);
        copy(stack, reference, DataComponents.ATTRIBUTE_MODIFIERS);
        copy(stack, reference, DataComponents.MAX_DAMAGE);
        copy(stack, reference, DataComponents.ENCHANTABLE);
        copy(stack, reference, DataComponents.REPAIRABLE);
        copy(stack, reference, DataComponents.WEAPON);
        copy(stack, reference, DataComponents.EQUIPPABLE);
        stack.set(DataComponents.ITEM_MODEL,
                net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(target));
        stack.set(DataComponents.DAMAGE, 0);
        return true;
    }

    private static <T> void copy(ItemStack stack, ItemStack reference, DataComponentType<T> type) {
        T value = reference.get(type);
        if (value != null) {
            stack.set(type, value);
        }
    }

    private static Item promotedBase(ItemStack stack, int level) {
        String toolType = toolType(stack);
        if (toolType != null) {
            boolean gold = level == 3;
            boolean iron = level == 6;
            boolean diamond = level == 8;
            boolean netherite = level == 10;
            if (!gold && !iron && !diamond && !netherite) {
                return null;
            }
            return switch (toolType) {
                case "SHOVEL" -> netherite ? Items.NETHERITE_SHOVEL : diamond ? Items.DIAMOND_SHOVEL
                        : iron ? Items.IRON_SHOVEL : Items.GOLDEN_SHOVEL;
                case "PICK" -> netherite ? Items.NETHERITE_PICKAXE : diamond ? Items.DIAMOND_PICKAXE
                        : iron ? Items.IRON_PICKAXE : Items.GOLDEN_PICKAXE;
                case "AXE" -> netherite ? Items.NETHERITE_AXE : diamond ? Items.DIAMOND_AXE
                        : iron ? Items.IRON_AXE : Items.GOLDEN_AXE;
                case "HOE" -> netherite ? Items.NETHERITE_HOE : diamond ? Items.DIAMOND_HOE
                        : iron ? Items.IRON_HOE : Items.GOLDEN_HOE;
                case "SWORD" -> netherite ? Items.NETHERITE_SWORD : diamond ? Items.DIAMOND_SWORD
                        : iron ? Items.IRON_SWORD : Items.GOLDEN_SWORD;
                default -> null;
            };
        }
        String armourType = armourType(stack);
        if (armourType == null) {
            return null;
        }
        boolean chain = level == 3;
        boolean iron = level == 6;
        boolean diamond = level == 8;
        boolean netherite = level == 10;
        if (!chain && !iron && !diamond && !netherite) {
            return null;
        }
        return switch (armourType) {
            case "HELMET" -> netherite ? Items.NETHERITE_HELMET : diamond ? Items.DIAMOND_HELMET
                    : iron ? Items.IRON_HELMET : Items.CHAINMAIL_HELMET;
            case "CHESTPLATE" -> netherite ? Items.NETHERITE_CHESTPLATE : diamond ? Items.DIAMOND_CHESTPLATE
                    : iron ? Items.IRON_CHESTPLATE : Items.CHAINMAIL_CHESTPLATE;
            case "LEGGINGS" -> netherite ? Items.NETHERITE_LEGGINGS : diamond ? Items.DIAMOND_LEGGINGS
                    : iron ? Items.IRON_LEGGINGS : Items.CHAINMAIL_LEGGINGS;
            case "BOOTS" -> netherite ? Items.NETHERITE_BOOTS : diamond ? Items.DIAMOND_BOOTS
                    : iron ? Items.IRON_BOOTS : Items.CHAINMAIL_BOOTS;
            default -> null;
        };
    }

    public static void rewriteLore(ItemStack stack, Progress progress) {
        ItemLore oldLore = stack.get(DataComponents.LORE);
        List<Component> extra = oldLore != null && oldLore.lines().size() > 12
                ? oldLore.lines().subList(12, oldLore.lines().size()) : List.of();
        rewriteLore(stack, progress, extra);
    }

    public static void rewriteLore(ItemStack stack, Progress progress, List<Component> extraLines) {
        List<Component> replacement;
        if (isTool(stack)) {
            replacement = TinkerTools.toolLore(
                    nullToEmpty(TinkerTools.materialFromVisibleLore(stack, 'H')),
                    nullToEmpty(TinkerTools.materialFromVisibleLore(stack, 'B')),
                    nullToEmpty(TinkerTools.materialFromVisibleLore(stack, 'R')),
                    progress.level(), progress.exp(), progress.requiredExp(), progress.modSlots());
        } else {
            replacement = TinkerTools.armourLore(
                    nullToEmpty(TinkerTools.materialFromVisibleLore(stack, 'P')),
                    nullToEmpty(TinkerTools.materialFromVisibleLore(stack, 'G')),
                    nullToEmpty(TinkerTools.materialFromVisibleLore(stack, 'L')),
                    progress.level(), progress.exp(), progress.requiredExp(), progress.modSlots());
        }
        if (!extraLines.isEmpty()) {
            replacement = new ArrayList<>(replacement);
            replacement.addAll(extraLines);
        }
        stack.set(DataComponents.LORE, new ItemLore(replacement));
    }

    private static String nullToEmpty(String value) {
        return value != null ? value : "";
    }
}

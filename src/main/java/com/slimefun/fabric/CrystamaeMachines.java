package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Non-spell CrystamaeHistoria machine mechanics. Menus are represented by
 * click insertion/withdrawal; storied/gilded state is visible in item names
 * and lore so vanilla clients can see it.
 */
public final class CrystamaeMachines implements ModInitializer {

    private static final Map<String, Integer> CHRONICLERS = Map.of(
            "CRY_CHRONICLER_PANEL_1", 1, "CRY_CHRONICLER_PANEL_2", 2,
            "CRY_CHRONICLER_PANEL_3", 3, "CRY_CHRONICLER_PANEL_4", 4,
            "CRY_CHRONICLER_PANEL_5", 5);
    private static final Map<String, Integer> ALTARS = Map.of(
            "CRY_REALISATION_ALTAR_1", 1, "CRY_REALISATION_ALTAR_2", 2,
            "CRY_REALISATION_ALTAR_3", 3, "CRY_REALISATION_ALTAR_4", 4,
            "CRY_REALISATION_ALTAR_5", 5);
    private static final Map<String, Integer> BASINS = Map.of(
            "CRY_LIQUEFACTION_BASIN_1", 500, "CRY_LIQUEFACTION_BASIN_2", 1250,
            "CRY_LIQUEFACTION_BASIN_3", 2500, "CRY_LIQUEFACTION_BASIN_4", 5000,
            "CRY_LIQUEFACTION_BASIN_5", 10000);

    /** upstream Exalted items (crystamaehistoria Exalted): behavior params per id.
     *  harvester/agronomist: crop harvest range; pharo/totem: animal love range;
     *  beacon/baelfire: effect amplifier; dawn/dusk: player time; sun/storm: weather. */
    private static final Map<String, int[]> EXALTED = Map.of(
            "CRY_EXALTED_HARVESTER", new int[]{4, 0},
            "CRY_EXALTED_AGRONOMIST", new int[]{9, 0},
            "CRY_EXALTED_FERTILITY_PHARO", new int[]{9, 1},
            "CRY_EXALTED_FERTILITY_TOTEM", new int[]{13, 1},
            "CRY_EXALTED_BEACON", new int[]{2, 2},
            "CRY_EXALTED_BAELFIRE", new int[]{3, 2});
    /** upstream ExpCollector tiers: maxVolume, range (crystamaehistoria Gadgets). */
    private static final Map<String, int[]> EXP_COLLECTORS = Map.of(
            "CRY_EXP_COLLECTOR_1", new int[]{2500, 4},
            "CRY_EXP_COLLECTOR_2", new int[]{10000, 8},
            "CRY_EXP_COLLECTOR_3", new int[]{999999, 8});
    private static final String MACHINE_PREFIX = "crystamach_machine;";
    private static final String ALTAR_PREFIX = "crystamach_altar;";
    private static final String BUD_INDEX = "crystamach_bud_index";
    private static final String LEGACY_ALTAR_PREFIX = "crystamae_altar:";
    private static final String LEGACY_BUD_INDEX = "crystamae_buds";
    private static final String PLAYER_PREFIX = "crystamach_player;";
    private static final int PROCESS_INTERVAL = 10;
    private static final Map<UUID, BlockPos> BROKEN_ALTARS = new HashMap<>();
    private static final Map<UUID, Integer> BROKEN_GILDERS = new HashMap<>();
    private static final Set<String> SPELL_OUTPUTS = Set.of(
            "CRY_CHARGED_PLATE_1", "CRY_STAVE_CONFIGURATOR");
    private static final Set<String> META_BYPASS = Set.of(
            "BEE_NEST", "BEEHIVE", "ENCHANTED_BOOK", "FILLED_MAP", "FIREWORK_ROCKET",
            "FIREWORK_STAR", "LINGERING_POTION", "PLAYER_HEAD", "POTION",
            "SPLASH_POTION", "SPAWNER", "SUSPICIOUS_STEW", "TIPPED_ARROW",
            "WRITTEN_BOOK", "AXOLOTL_BUCKET", "COD_BUCKET", "PUFFERFISH_BUCKET",
            "SALMON_BUCKET", "TROPICAL_FISH_BUCKET");

    private static List<BasinRecipe> recipes;
    private static Map<String, String> drainingRecipes;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register(CrystamaeMachines::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register(CrystamaeMachines::onBeforeBreak);
        PlayerBlockBreakEvents.AFTER.register(CrystamaeMachines::onAfterBreak);
        ServerTickEvents.END_SERVER_TICK.register(CrystamaeMachines::tick);
        ServerTickEvents.START_LEVEL_TICK.register(CrystamaeMachines::drainInPortals);
    }

    // ------------------------------------------------------------------
    // Visible story state
    // ------------------------------------------------------------------

    private record StoryEntry(int rarity, int type, boolean unique) {}
    private record StoryInfo(int max, int chronicled, List<StoryEntry> entries, boolean gilded) {
        boolean hasRemainingSlots() {
            return chronicled < max;
        }

        int regularCount() {
            int count = 0;
            for (StoryEntry entry : entries) {
                if (!entry.unique()) {
                    count++;
                }
            }
            return count;
        }
        boolean hasUnique() {
            for (StoryEntry entry : entries) {
                if (entry.unique()) {
                    return true;
                }
            }
            return false;
        }
    }
    private record BasinRecipe(Ingredient input, Ingredient output, String outputId,
            Map<String, Integer> liquids, String requirement) {}
    record CrystalPart(int rarity, int type) {}

    public static String materialKey(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().toUpperCase(Locale.ROOT);
    }

    /** Upstream StoryUtils.canBeStoried, including the panel tier gate. */
    public static boolean canBeStoried(ItemStack stack, int tier) {
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(stack));
        return def != null && def.tier <= tier && isAllowedForStories(stack);
    }

    private static boolean isAllowedForStories(ItemStack stack) {
        String sf = SlimefunItems.idOf(stack);
        if (sf == null) {
            String material = materialKey(stack);
            return META_BYPASS.contains(material) || isStoried(stack) || !hasCustomMeta(stack);
        }
        return stack.getItem() == Items.SPAWNER;
    }

    private static boolean hasCustomMeta(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_NAME)
                || !stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().isEmpty()
                || !stack.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()
                || !stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).isEmpty()
                || stack.getOrDefault(DataComponents.DAMAGE, 0) > 0
                || stack.has(DataComponents.UNBREAKABLE);
    }

    public static boolean isStoried(ItemStack stack) {
        return readStoryInfo(stack) != null;
    }

    public static boolean isFullyStoried(ItemStack stack) {
        StoryInfo info = readStoryInfo(stack);
        return info != null && !info.hasRemainingSlots() && info.hasUnique();
    }

    public static boolean isGilded(ItemStack stack) {
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            if ("GILDED".equals(line.getString())) {
                return true;
            }
        }
        return false;
    }

    /** Initializes the random upstream story potential for a newly chronicled item. */
    public static boolean makeStoried(ItemStack stack, Level level) {
        if (isStoried(stack)) {
            return true;
        }
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(stack));
        if (def == null) {
            return false;
        }
        int min = CrystamaeMachinesData.TIER_MIN_STORIES[def.tier - 1];
        int max = CrystamaeMachinesData.TIER_MAX_STORIES[def.tier - 1];
        int potential = min + level.getRandom().nextInt(max - min + 1);
        rewriteStoryStack(stack, new StoryInfo(potential, 0, List.of(), false));
        return true;
    }

    private static StoryInfo readStoryInfo(ItemStack stack) {
        int max = -1;
        int chronicled = 0;
        boolean gilded = false;
        List<StoryEntry> entries = new ArrayList<>();
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith("Chronicled: ")) {
                try {
                    String[] parts = text.substring("Chronicled: ".length()).split(" / ");
                    chronicled = Integer.parseInt(parts[0].trim());
                    max = Integer.parseInt(parts[1].trim());
                } catch (RuntimeException ex) {
                    return null;
                }
            } else if ("GILDED".equals(text)) {
                gilded = true;
            } else if (text.startsWith("[") && text.endsWith(")")) {
                int close = text.indexOf(']');
                int openType = text.lastIndexOf(" (");
                if (close > 1 && openType > close) {
                    int rarity = rarityIndex(text.substring(1, close));
                    int type = typeIndex(text.substring(openType + 2, text.length() - 1));
                    if (rarity >= 0 && type >= 0) {
                        entries.add(new StoryEntry(rarity, type, rarity == 5));
                    }
                }
            }
        }
        return max > 0 && chronicled >= 0 ? new StoryInfo(max, chronicled, entries, gilded) : null;
    }

    private static int rarityIndex(String name) {
        for (int i = 0; i < CrystamaeMachinesData.RARITIES.length; i++) {
            if (CrystamaeMachinesData.RARITIES[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static int typeIndex(String name) {
        for (int i = 0; i < CrystamaeMachinesData.TYPES.length; i++) {
            if (CrystamaeMachinesData.TYPES[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    /** Adds the next random non-unique story; on completion also applies the unique story. */
    public static boolean addNextStory(ItemStack stack, Level level) {
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(stack));
        StoryInfo info = readStoryInfo(stack);
        if (def == null || info == null || !info.hasRemainingSlots()) {
            return false;
        }
        int rarity = rollStoryRarity(def.tier, level);
        int type = def.pools.get(level.getRandom().nextInt(def.pools.size()));
        List<StoryEntry> entries = new ArrayList<>(info.entries());
        entries.add(new StoryEntry(rarity, type, false));
        int chronicled = info.chronicled() + 1;
        if (chronicled == info.max()) {
            entries.add(new StoryEntry(5, def.uniqueType, true));
        }
        rewriteStoryStack(stack, new StoryInfo(info.max(), chronicled, entries, info.gilded()));
        return true;
    }

    private static int rollStoryRarity(int tier, Level level) {
        int[] chances = CrystamaeMachinesData.TIER_CHANCES[tier - 1];
        int roll = level.getRandom().nextInt(100) + 1;
        int mythical = chances[4];
        int epic = chances[4] + chances[3];
        int rare = chances[4] + chances[3] + chances[2];
        int uncommon = chances[4] + chances[3] + chances[2] + chances[1];
        if (roll <= mythical) {
            return 4;
        }
        if (roll <= epic) {
            return 3;
        }
        if (roll <= rare) {
            return 2;
        }
        if (roll <= uncommon) {
            return 1;
        }
        return 0;
    }

    private static void rewriteStoryStack(ItemStack stack, StoryInfo info) {
        String material = materialKey(stack);
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(material);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Storied " + titleCase(material))
                .setStyle(Style.EMPTY.withBold(true).withColor(0x55FFFF).withItalic(false)));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.literal(""));
        lore.add(Component.literal("Chronicled: " + info.chronicled() + " / " + info.max())
                .setStyle(Style.EMPTY.withColor(0xAAAAAA).withItalic(false)));
        for (StoryEntry entry : info.entries()) {
            lore.add(Component.literal(""));
            String rarity = CrystamaeMachinesData.RARITIES[entry.rarity()];
            String type = CrystamaeMachinesData.TYPES[entry.type()];
            String name = entry.unique() && def != null
                    ? def.uniqueName : CrystamaeMachinesData.GENERIC_STORIES[entry.type()].name;
            lore.add(Component.literal("[" + rarity + "] " + name + " (" + type + ")")
                    .setStyle(Style.EMPTY.withBold(true).withColor(rarityColor(entry.rarity()))
                            .withItalic(false)));
            if (!entry.unique()) {
                CrystamaeMachinesData.GenericStory story =
                        CrystamaeMachinesData.GENERIC_STORIES[entry.type()];
                lore.add(passive(story.lore1));
                lore.add(passive(story.lore2));
            }
        }
        if (info.gilded()) {
            lore.add(Component.literal(""));
            lore.add(Component.literal("GILDED")
                    .setStyle(Style.EMPTY.withBold(true).withColor(0xFFAA00).withItalic(false)));
        }
        stack.set(DataComponents.LORE, new ItemLore(lore));
        if (!info.hasRemainingSlots()) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        } else {
            stack.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        }
    }

    private static Component passive(String text) {
        return Component.literal(text).setStyle(Style.EMPTY.withColor(0xAAAAAA).withItalic(false));
    }

    private static int rarityColor(int rarity) {
        return switch (rarity) {
            case 0 -> 0xAAAAAA;
            case 1 -> 0x55FF55;
            case 2 -> 0x5555FF;
            case 3 -> 0xAA00AA;
            case 4 -> 0xFFAA00;
            default -> 0xFF5555;
        };
    }

    private static String titleCase(String material) {
        StringBuilder out = new StringBuilder();
        for (String part : material.toLowerCase(Locale.ROOT).split("_")) {
            if (!part.isEmpty()) {
                if (out.length() > 0) {
                    out.append(' ');
                }
                out.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
            }
        }
        return out.toString();
    }

    private static StoryEntry removeFirstStory(ItemStack stack) {
        StoryInfo info = readStoryInfo(stack);
        if (info == null || info.entries().isEmpty()) {
            return null;
        }
        int index = 0;
        for (int i = 0; i < info.entries().size(); i++) {
            index = i;
            if (!info.entries().get(i).unique()) {
                break;
            }
        }
        List<StoryEntry> entries = new ArrayList<>(info.entries());
        StoryEntry removed = entries.remove(index);
        rewriteStoryStack(stack, new StoryInfo(info.max(), info.chronicled(), entries, info.gilded()));
        return removed;
    }

    private static void makeGilded(ItemStack stack) {
        StoryInfo info = readStoryInfo(stack);
        if (info != null) {
            rewriteStoryStack(stack, new StoryInfo(info.max(), info.chronicled(), info.entries(), true));
        }
    }

    /** Test/inspection helper: number of visible regular stories on the item. */
    public static int visibleStoryCount(ItemStack stack) {
        StoryInfo info = readStoryInfo(stack);
        return info == null ? 0 : info.regularCount();
    }

    /** Test/inspection helper: whether the unique story is visible on the item. */
    public static boolean hasVisibleUniqueStory(ItemStack stack) {
        StoryInfo info = readStoryInfo(stack);
        return info != null && info.hasUnique();
    }

    // ------------------------------------------------------------------
    // Click interactions
    // ------------------------------------------------------------------

    private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand,
            BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
        if (id == null) {
            return InteractionResult.PASS;
        }
            if (com.slimefun.fabric.SlimefunBlocks.bypassesInteraction(player, hand)) {
                return InteractionResult.PASS;
            }
        if (CHRONICLERS.containsKey(id)) {
            return interactChronicler(player, level, hit.getBlockPos(), CHRONICLERS.get(id));
        }
        if (ALTARS.containsKey(id)) {
            return interactAltar(player, level, hit.getBlockPos(), ALTARS.get(id));
        }
        if ("CRY_PRISMATIC_GILDER".equals(id)) {
            return interactGilder(player, level, hit.getBlockPos());
        }
        if ("CRY_EXALTATION_STAND".equals(id)) {
            return interactExaltationStand(player, level, hit.getBlockPos());
        }
        if (EXP_COLLECTORS.containsKey(id)) {
            return interactExpCollector(player, level, hit.getBlockPos());
        }
        return InteractionResult.PASS;
    }

    /** upstream ExaltationStand: the displayed ExaltedItem fires its behavior every
     *  few ticks. Items are stored in block state; a display item entity shows them. */
    private static void processExaltationStand(ServerLevel level, BlockPos pos) {
        CompoundTag state = machineState(level, pos);
        ItemStack displayed = Electric.decodeStack(state.getCompoundOrEmpty("item"));
        if (displayed.isEmpty()) {
            return;
        }
        String exaltedId = com.slimefun.fabric.SlimefunItems.idOf(displayed);
        int[] cfg = exaltedId == null ? null : EXALTED.get(exaltedId);
        if (cfg == null) {
            return;
        }
        int range = cfg[0];
        int kind = cfg[1];
        if (kind == 0) {
            // harvester: pick mature crops in range, break and replant (upstream exact)
            for (int i = 0; i < range; i++) {
                int x = level.getRandom().nextInt(-range, range + 1);
                int z = level.getRandom().nextInt(-range, range + 1);
                BlockPos crop = pos.offset(x, 0, z);
                var bs = level.getBlockState(crop);
                if (bs.getBlock() instanceof net.minecraft.world.level.block.CropBlock cropBlock
                        && cropBlock.isMaxAge(bs)) {
                    level.destroyBlock(crop, true);
                    level.setBlockAndUpdate(crop, bs.getBlock().defaultBlockState());
                }
            }
        } else if (kind == 1) {
            // fertility: one random animal in range goes into love mode (100 ticks upstream)
            var box = new net.minecraft.world.phys.AABB(pos).inflate(range);
            var animals = level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, box);
            if (!animals.isEmpty()) {
                animals.get(level.getRandom().nextInt(animals.size())).setInLoveTime(100);
            }
        } else if (kind == 2) {
            // beacon: 6 effect types, 40 ticks duration, range 25 (upstream exact)
            int amp = cfg[0];
            var effects = new String[]{"speed", "absorption", "haste", "saturation",
                    "resistance", "regeneration"};
            var box = new net.minecraft.world.phys.AABB(pos).inflate(25);
            for (var player : level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, box)) {
                for (String eff : effects) {
                    var holder = net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT
                            .get(net.minecraft.resources.Identifier.parse(eff));
                    holder.ifPresent(h -> player.addEffect(
                            new net.minecraft.world.effect.MobEffectInstance(h, 40, amp - 1)));
                }
            }
        }
    }

    /** upstream ExaltationStand click: empty hand retrieves, exalted item places. */
    private static InteractionResult interactExaltationStand(Player player, Level level, BlockPos pos) {
        CompoundTag state = machineState(level, pos);
        ItemStack displayed = Electric.decodeStack(state.getCompoundOrEmpty("item"));
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (!displayed.isEmpty()) {
            giveOrDrop(player, displayed);
            state.put("item", new CompoundTag());
            SlimefunStorage.get(level.getServer()).touchMachines();
            return InteractionResult.SUCCESS;
        }
        String heldId = com.slimefun.fabric.SlimefunItems.idOf(held);
        if (heldId != null && EXALTED.containsKey(heldId)) {
            state.put("item", Electric.encodeStack(held.copyWithCount(1)));
            held.shrink(1);
            SlimefunStorage.get(level.getServer()).touchMachines();
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.FAIL;
    }

    /** upstream ExpCollector tick: suck xp orbs within range, capped at maxVolume. */
    private static void processExpCollector(ServerLevel level, SlimefunStorage st, String key,
            BlockPos pos, int[] cfg) {
        int maxVolume = cfg[0];
        int range = cfg[1];
        CompoundTag state = machineState(level, pos);
        int amount = state.getIntOr("xp", 0);
        boolean updated = false;
        var box = new net.minecraft.world.phys.AABB(pos).inflate(range);
        for (var orb : level.getEntities(net.minecraft.world.entity.EntityTypes.EXPERIENCE_ORB,
                box, e -> true)) {
            var xpOrb = (net.minecraft.world.entity.ExperienceOrb) orb;
            int value = xpOrb.getValue();
            if (amount + value <= maxVolume) {
                amount += value;
                xpOrb.discard();
                updated = true;
            }
        }
        if (updated) {
            state.putInt("xp", amount);
            SlimefunStorage.get(level.getServer()).touchMachines();
        }
    }

    /** upstream: the owner clicks to withdraw everything; non-owners get nothing. */
    private static InteractionResult interactExpCollector(Player player, Level level, BlockPos pos) {
        CompoundTag state = machineState(level, pos);
        int amount = state.getIntOr("xp", 0);
        // upstream binds the owner at placement; use the storage owner record and
        // fall back to first-interaction for collectors placed before this mechanic
        var st0 = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String owner = st0.blockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
        if (owner == null || owner.isEmpty()) {
            owner = state.getStringOr("owner", "");
        }
        if (owner.isEmpty()) {
            state.putString("owner", player.getUUID().toString());
            SlimefunStorage.get(level.getServer()).touchMachines();
            owner = player.getUUID().toString();
        }
        if (!owner.equals(player.getUUID().toString())) {
            return InteractionResult.FAIL;
        }
        if (amount > 0) {
            state.putInt("xp", 0);
            SlimefunStorage.get(level.getServer()).touchMachines();
            player.giveExperiencePoints(amount);
            player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "+" + amount + " XP"));
        }
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult interactChronicler(Player player, Level level, BlockPos pos,
            int panelTier) {
        CompoundTag state = machineState(level, pos);
        ItemStack input = Electric.decodeStack(state.getCompoundOrEmpty("input"));
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (held.isEmpty()) {
            if (!input.isEmpty()) {
                giveOrDrop(player, input);
                state.put("input", new CompoundTag());
                touch(level);
            } else {
                tell(player, "Chronicler Panel tier " + panelTier + ": insert a chronicle-able item.");
            }
            return InteractionResult.SUCCESS;
        }
        if (!input.isEmpty()) {
            tell(player, "The Chronicler Panel is already occupied.");
            return InteractionResult.FAIL;
        }
        if (!canBeStoried(held, panelTier + 1)) {
            tell(player, "This item cannot be chronicled by a tier " + panelTier + " panel.");
            return InteractionResult.FAIL;
        }
        ItemStack one = held.copyWithCount(1);
        makeStoried(one, level);
        state.put("input", Electric.encodeStack(one));
        held.shrink(1);
        touch(level);
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult interactAltar(Player player, Level level, BlockPos pos,
            int altarTier) {
        CompoundTag state = machineState(level, pos);
        ItemStack input = Electric.decodeStack(state.getCompoundOrEmpty("input"));
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (held.isEmpty()) {
            if (!input.isEmpty()) {
                giveOrDrop(player, input);
                state.put("input", new CompoundTag());
                touch(level);
            } else {
                tell(player, "Realisation Altar tier " + altarTier + ": insert a fully storied item.");
            }
            return InteractionResult.SUCCESS;
        }
        if (!input.isEmpty()) {
            tell(player, "The Realisation Altar is already occupied.");
            return InteractionResult.FAIL;
        }
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(held));
        if (!isStoried(held) || !isFullyStoried(held)) {
            tell(player, "Only fully storied items can be realised.");
            return InteractionResult.FAIL;
        }
        if (def == null || def.tier > altarTier + 1) {
            tell(player, "This altar cannot realise that story tier.");
            return InteractionResult.FAIL;
        }
        state.put("input", Electric.encodeStack(held.copyWithCount(1)));
        held.shrink(1);
        touch(level);
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult interactGilder(Player player, Level level, BlockPos pos) {
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        CompoundTag state = machineState(level, pos);
        int fill = state.getIntOr("fill", 0);
        if (held.isEmpty()) {
            tell(player, "Prismatic Gilder charge: " + fill + "/5");
            return InteractionResult.SUCCESS;
        }
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(held));
        if (def == null || !isStoried(held) || !isFullyStoried(held) || isGilded(held)) {
            return InteractionResult.FAIL;
        }
        if (fill < def.tier) {
            spawnParticles(level, pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5,
                    ParticleTypes.ENCHANTED_HIT, 3);
            return InteractionResult.FAIL;
        }
        ItemStack gilded = held.copyWithCount(1);
        makeGilded(gilded);
        state.putInt("fill", fill - def.tier);
        held.shrink(1);
        Block.popResource(level, pos.above(), gilded);
        unlockStoryGilded(level, player.getUUID(), materialKey(gilded));
        touch(level);
        return InteractionResult.SUCCESS;
    }

    /** Test helper setting a gilder's stored charge. */
    public static void setGilderFill(Level level, BlockPos pos, int fill) {
        machineState(level, pos).putInt("fill", fill);
        touch(level);
    }

    public static int gilderFill(Level level, BlockPos pos) {
        return machineState(level, pos).getIntOr("fill", 0);
    }

    private static void reportBasin(Player player, CompoundTag state) {
        StringBuilder text = new StringBuilder("Liquefaction Basin contents: ");
        int total = 0;
        for (String type : CrystamaeMachinesData.TYPES) {
            int amount = state.getIntOr("crysta_" + type, 0);
            if (amount > 0) {
                text.append(type).append('=').append(amount).append(' ');
                total += amount;
            }
        }
        tell(player, (total == 0 ? text.append("empty") : text).toString().trim());
    }

    // ------------------------------------------------------------------
    // Machine processing
    // ------------------------------------------------------------------

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % PROCESS_INTERVAL != 0) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(server);
        java.util.Set<String> tickKeys = new java.util.HashSet<>();
        for (String tid : CHRONICLERS.keySet()) tickKeys.addAll(st.keysWithId(tid));
        for (String tid : ALTARS.keySet()) tickKeys.addAll(st.keysWithId(tid));
        for (String tid : BASINS.keySet()) tickKeys.addAll(st.keysWithId(tid));
        for (String tid : EXP_COLLECTORS.keySet()) tickKeys.addAll(st.keysWithId(tid));
        tickKeys.addAll(st.keysWithId("CRY_EXALTATION_STAND"));
        tickKeys.addAll(st.keysWithId("CRY_PRISMATIC_GILDER"));
        for (String tk : tickKeys) {
            if (!com.slimefun.fabric.ChunkGate.isLoaded(server, tk)) continue;
            String tv = st.blockMap().get(tk);
            if (tv == null) continue;
            var e = java.util.Map.entry(tk, tv);
            ServerLevel level = levelFor(server, e.getKey());
            BlockPos pos = posFromKey(e.getKey());
            if (level == null || pos == null) {
                continue;
            }
            String id = e.getValue();
            if (CHRONICLERS.containsKey(id)) {
                processChronicler(level, pos, CHRONICLERS.get(id));
            } else if (ALTARS.containsKey(id)) {
                processAltar(level, st, e.getKey(), pos, ALTARS.get(id));
            } else if (BASINS.containsKey(id)) {
                consumeBasinItems(level, pos, BASINS.get(id));
            } else if ("CRY_EXALTATION_STAND".equals(id)) {
                processExaltationStand(level, pos);
            } else if (EXP_COLLECTORS.containsKey(id)) {
                processExpCollector(level, st, e.getKey(), pos, EXP_COLLECTORS.get(id));
            } else if ("CRY_PRISMATIC_GILDER".equals(id)) {
                consumeGilderItems(level, pos);
            }
        }
    }

    private static void drainInPortals(ServerLevel level) {
        if (!Addons.isEnabled("crystamaehistoria")) {
            return;
        }
        Map<String, String> recipes = drainingRecipes();
        for (ItemEntity item : level.getEntities(EntityTypes.ITEM, entity -> {
            String id = SlimefunItems.idOf(entity.getItem());
            return entity.isAlive() && id != null && recipes.containsKey(id);
        })) {
            for (BlockPos pos : BlockPos.betweenClosed(item.getBoundingBox())) {
                if (level.getBlockState(pos).is(Blocks.NETHER_PORTAL)) {
                    String output = recipes.get(SlimefunItems.idOf(item.getItem()));
                    item.setItem(SlimefunItems.stack(output, item.getItem().getCount()));
                    break;
                }
            }
        }
    }

    private static Map<String, String> drainingRecipes() {
        if (drainingRecipes == null) {
            Map<String, String> inputs = new HashMap<>();
            for (JsonElement element : SlimefunData.recipes) {
                JsonObject row = element.getAsJsonObject();
                if (!row.has("type") || !"NETHER_DRAINING".equals(row.get("type").getAsString())) {
                    continue;
                }
                String output = row.get("out").getAsString();
                for (JsonElement slot : row.getAsJsonArray("grid")) {
                    if (slot.isJsonObject() && slot.getAsJsonObject().has("sf")) {
                        inputs.put(slot.getAsJsonObject().get("sf").getAsString(), output);
                    }
                }
            }
            drainingRecipes = Map.copyOf(inputs);
        }
        return drainingRecipes;
    }

    /** One Chronicler Panel work pass. */
    public static void processChronicler(ServerLevel level, BlockPos pos, int panelTier) {
        CompoundTag state = machineState(level, pos);
        ItemStack input = Electric.decodeStack(state.getCompoundOrEmpty("input"));
        if (input.isEmpty()) {
            if (panelTier >= 5) {
                tryPickUpChroniclerItem(level, pos, state);
            }
            return;
        }
        if (!canBeStoried(input, panelTier + 1)) {
            ejectChroniclerItem(level, state, Vec3.atCenterOf(pos).offsetRandom(level.getRandom(), 0.5f), input);
            return;
        }
        StoryInfo info = readStoryInfo(input);
        if (info == null) {
            makeStoried(input, level);
            info = readStoryInfo(input);
            state.put("input", Electric.encodeStack(input));
            touch(level);
        }
        if (!info.hasRemainingSlots()) {
            if (panelTier >= 5) {
                ejectChroniclerItem(level, state, Vec3.atCenterOf(pos.below()), input);
            }
            return;
        }
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(input));
        int chance = CrystamaeMachinesData.TIER_CHRONICLING[def.tier - 1];
        if (level.getRandom().nextInt(10000) < chance) {
            addNextStory(input, level);
            StoryInfo now = readStoryInfo(input);
            state.put("input", Electric.encodeStack(input));
            if (now != null && !now.hasRemainingSlots()) {
                String ownerText = SlimefunStorage.get(level.getServer()).blockOwner(
                        dimKey(level), pos.getX(), pos.getY(), pos.getZ());
                UUID owner = parseUuid(ownerText);
                if (owner != null) {
                    unlockUniqueStory(level, owner, materialKey(input));
                    addChronicle(level, owner, materialKey(input));
                }
                spawnParticles(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                        ParticleTypes.ENCHANT, 30);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.LIGHTNING_BOLT_THUNDER,
                        net.minecraft.sounds.SoundSource.BLOCKS, 0.35f, 1.8f);
            }
            touch(level);
        }
    }

    private static void ejectChroniclerItem(ServerLevel level, CompoundTag state, Vec3 pos, ItemStack input) {
        ItemEntity drop = new ItemEntity(level, pos.x, pos.y, pos.z, input);
        drop.setDefaultPickUpDelay();
        if (level.addFreshEntity(drop)) {
            state.remove("input");
            touch(level);
        }
    }

    private static void tryPickUpChroniclerItem(ServerLevel level, BlockPos pos, CompoundTag state) {
        Vec3 center = Vec3.atCenterOf(pos);
        double surface = level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y);
        AABB box = new AABB(center, center).inflate(0.3)
                .expandTowards(0, Math.max(0, surface - 0.5), 0);
        List<ItemEntity> entities = level.getEntitiesOfClass(ItemEntity.class, box, ItemEntity::isAlive);
        if (entities.isEmpty()) {
            return;
        }
        ItemEntity entity = entities.getFirst();
        ItemStack stack = entity.getItem();
        state.put("input", Electric.encodeStack(stack.copyWithCount(1)));
        if (stack.getCount() == 1) {
            entity.discard();
        } else {
            stack.shrink(1);
            entity.setItem(stack);
        }
        touch(level);
    }

    /** One Realisation Altar growth/process pass. */
    public static void processAltar(ServerLevel level, SlimefunStorage st, String blockKey,
            BlockPos altarPos, int altarTier) {
        migrateLegacyAltar(st, blockKey);
        growBuds(level, st, ALTAR_PREFIX + blockKey);
        CompoundTag state = machineState(level, altarPos);
        ItemStack input = Electric.decodeStack(state.getCompoundOrEmpty("input"));
        if (input.isEmpty()) {
            if (altarTier >= 5) {
                tryPickUpAltarItem(level, st, altarPos, altarTier);
            }
            return;
        }
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(input));
        if (def == null || def.tier > altarTier + 1 || !isFullyStoried(input)) {
            Block.popResource(level, altarPos, input);
            state.put("input", new CompoundTag());
            st.touchMachines();
            return;
        }
        if (input.getCount() > 1) {
            ItemStack extra = input.copyWithCount(input.getCount() - 1);
            input.setCount(1);
            Block.popResource(level, altarPos, extra);
        }
        if (level.getRandom().nextInt(6) != 0) {
            return;
        }
        int x = level.getRandom().nextInt(-3, 4);
        int z = level.getRandom().nextInt(-3, 4);
        BlockPos budPos = altarPos.offset(x, 0, z);
        if (!level.getBlockState(budPos).isAir()
                || !level.getBlockState(budPos.below()).isSolidRender()) {
            return;
        }
        StoryEntry story = removeFirstStory(input);
        if (story == null) {
            return;
        }
        level.setBlock(budPos, Blocks.SMALL_AMETHYST_BUD.defaultBlockState(), 3);
        CompoundTag bud = new CompoundTag();
        bud.putInt("r", story.rarity());
        bud.putInt("t", story.type());
        bud.putBoolean("u", story.unique());
        bud.putBoolean("g", isGilded(input));
        bud.putString("m", materialKey(input));
        bud.putString("a", ALTAR_PREFIX + blockKey);
        st.machineState(BUD_INDEX).put(posKey(dimKey(level), budPos), bud);
        ListTag buds = st.machineState(ALTAR_PREFIX + blockKey).getListOrEmpty("buds");
        buds.add(StringTag.valueOf(posKey(dimKey(level), budPos)));
        st.machineState(ALTAR_PREFIX + blockKey).put("buds", buds);
        StoryInfo remaining = readStoryInfo(input);
        if (remaining == null || remaining.entries().isEmpty()) {
            state.put("input", new CompoundTag());
            UUID owner = parseUuid(st.blockOwner(dimKey(level), altarPos.getX(), altarPos.getY(), altarPos.getZ()));
            if (owner != null) {
                addRealisation(level, owner, materialKey(input));
            }
        } else {
            state.put("input", Electric.encodeStack(input));
        }
        spawnParticles(level, budPos.getX() + 0.5, budPos.getY() + 0.2, budPos.getZ() + 0.5,
                ParticleTypes.CRIMSON_SPORE, 3);
        spawnParticles(level, altarPos.getX() + 0.5, altarPos.getY() + 0.4, altarPos.getZ() + 0.5,
                net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFF0), 2);
        st.touchMachines();
    }

    private static void tryPickUpAltarItem(ServerLevel level, SlimefunStorage st,
            BlockPos altarPos, int altarTier) {
        AABB box = new AABB(altarPos.getX() + 0.2, altarPos.getY() + 1.0, altarPos.getZ() + 0.2,
                altarPos.getX() + 0.8, altarPos.getY() + 1.6, altarPos.getZ() + 0.8);
        List<ItemEntity> entities = level.getEntitiesOfClass(ItemEntity.class, box, ItemEntity::isAlive);
        if (entities.isEmpty()) {
            return;
        }
        ItemEntity entity = entities.get(0);
        ItemStack stack = entity.getItem();
        CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(materialKey(stack));
        if (def == null || def.tier > altarTier + 1 || !isFullyStoried(stack)) {
            return;
        }
        machineState(level, altarPos).put("input", Electric.encodeStack(stack.copyWithCount(1)));
        if (stack.getCount() == 1) {
            entity.discard();
        } else {
            stack.shrink(1);
            entity.setItem(stack);
        }
        st.touchMachines();
    }

    private static void growBuds(ServerLevel level, SlimefunStorage st, String altarStateKey) {
        CompoundTag altarState = st.machineState(altarStateKey);
        ListTag buds = altarState.getListOrEmpty("buds");
        if (buds.isEmpty()) {
            return;
        }
        CompoundTag index = st.machineState(BUD_INDEX);
        ListTag kept = new ListTag();
        boolean changed = false;
        for (Tag tag : buds) {
            String key = tag.asString().orElse("");
            BlockPos pos = unposKey(key);
            if (pos == null || !index.contains(key)) {
                changed = true;
                continue;
            }
            if (!level.hasChunkAt(pos)) {
                kept.add(tag);
                continue;
            }
            var state = level.getBlockState(pos);
            if (state.is(Blocks.SMALL_AMETHYST_BUD)) {
                if (level.getRandom().nextInt(10) == 0) {
                    level.setBlock(pos, Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState(), 3);
                }
                kept.add(tag);
            } else if (state.is(Blocks.MEDIUM_AMETHYST_BUD)) {
                if (level.getRandom().nextInt(20) == 0) {
                    level.setBlock(pos, Blocks.LARGE_AMETHYST_BUD.defaultBlockState(), 3);
                }
                kept.add(tag);
            } else if (state.is(Blocks.LARGE_AMETHYST_BUD)) {
                spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.2, pos.getZ() + 0.5,
                        ParticleTypes.WAX_OFF, 3);
                kept.add(tag);
            } else {
                index.remove(key);
                changed = true;
            }
        }
        if (changed || kept.size() != buds.size()) {
            altarState.put("buds", kept);
        }
        st.touchMachines();
    }

    // ------------------------------------------------------------------
    // Liquefaction Basin
    // ------------------------------------------------------------------

    /** Consumes item entities over a basin. */
    public static void consumeBasinItems(ServerLevel level, BlockPos pos, int maxVolume) {
        CompoundTag state = basinState(level, pos);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, basinBox(pos), ItemEntity::isAlive)) {
            ItemStack stack = entity.getItem();
            String id = SlimefunItems.idOf(stack);
            CrystalPart crystal = crystalPart(id);
            if (crystal != null) {
                if (addCrystalToBasin(level, pos, state, maxVolume, stack, crystal)) {
                    entity.discard();
                } else {
                    rejectItem(entity);
                }
            } else if (isSpellPlate(id)) {
                ItemStack charged = processBasinPlate(level, pos, state, stack);
                if (charged.isEmpty()) {
                    rejectItem(entity);
                } else if ("CRY_CHARGED_PLATE_1".equals(id) && stack.getCount() == 1) {
                    entity.setItem(charged);
                } else {
                    spawnMachineDrop(level, entity.position(), charged);
                    consumeBasinInput(entity);
                }
            } else if (craftBasinItem(level, pos, state, stack, entity.blockPosition())) {
                consumeBasinInput(entity);
            } else {
                rejectItem(entity);
            }
        }
        if (fillLevel(state) > 0 && level.getRandom().nextInt(5) == 0) {
            spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                    ParticleTypes.SMOKE, 1);
        }
    }

    static InteractionResult interactBasin(Player player, ServerLevel level, BlockPos pos, String machine) {
        Integer maxVolume = machine == null ? null : BASINS.get(machine);
        if (maxVolume == null) {
            return InteractionResult.PASS;
        }
        CompoundTag state = basinState(level, pos);
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            reportBasin(player, state);
            return InteractionResult.SUCCESS;
        }
        String id = SlimefunItems.idOf(held);
        CrystalPart crystal = crystalPart(id);
        if (crystal != null) {
            if (!addCrystalToBasin(level, pos, state, maxVolume, held, crystal)) {
                return InteractionResult.FAIL;
            }
            held.shrink(held.getCount());
            return InteractionResult.SUCCESS;
        }
        if (isSpellPlate(id)) {
            ItemStack charged = processBasinPlate(level, pos, state, held);
            if (charged.isEmpty()) {
                return InteractionResult.FAIL;
            }
            held.shrink(1);
            if (held.isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, charged);
            } else {
                giveOrDrop(player, charged);
            }
            return InteractionResult.SUCCESS;
        }
        if (craftBasinItem(level, pos, state, held, pos.above())) {
            held.shrink(1);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static boolean addCrystalToBasin(ServerLevel level, BlockPos pos, CompoundTag state,
            int maxVolume, ItemStack stack, CrystalPart crystal) {
        int amount = CrystamaeMachinesData.CRYSTA_VALUES[crystal.rarity()] * stack.getCount();
        if (fillLevel(state) + amount > maxVolume) {
            return false;
        }
        String key = "crysta_" + CrystamaeMachinesData.TYPES[crystal.type()];
        state.putInt(key, state.getIntOr(key, 0) + amount);
        spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                ParticleTypes.CAMPFIRE_COSY_SMOKE, 1);
        touch(level);
        return true;
    }

    static CrystalPart crystalPart(String sfId) {
        if (sfId == null || !sfId.startsWith("CRY_CRYSTAL_")) {
            return null;
        }
        String rest = sfId.substring("CRY_CRYSTAL_".length());
        for (int r = 0; r < CrystamaeMachinesData.RARITIES.length; r++) {
            String prefix = CrystamaeMachinesData.RARITIES[r] + "_";
            if (rest.startsWith(prefix)) {
                int type = typeIndex(rest.substring(prefix.length()));
                if (type >= 0) {
                    return new CrystalPart(r, type);
                }
            }
        }
        return null;
    }

    private static boolean isSpellPlate(String id) {
        return "CRY_SPELL_PLATE_1".equals(id) || "CRY_CHARGED_PLATE_1".equals(id);
    }

    private static ItemStack processBasinPlate(ServerLevel level, BlockPos pos, CompoundTag state, ItemStack plate) {
        var liquids = dominantLiquids(state);
        if (liquids.size() != 3) {
            return ItemStack.EMPTY;
        }
        Set<String> elements = Set.of(liquids.get(0).getKey(), liquids.get(1).getKey(), liquids.get(2).getKey());
        var spell = CrystamaeHistoriaMagic.spellForElements(elements);
        ItemStack charged = CrystamaeHistoriaMagic.chargePlate(plate, spell, fillLevel(state));
        emptyBasin(state);
        touch(level);
        if (!charged.isEmpty()) {
            if ("CRY_SPELL_PLATE_1".equals(SlimefunItems.idOf(plate))) {
                UUID owner = basinOwner(level, pos);
                if (owner != null) {
                    unlockSpell(level, owner, spell.id());
                }
            }
            spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                    ParticleTypes.WITCH, 20);
        }
        return charged;
    }

    private static UUID basinOwner(ServerLevel level, BlockPos pos) {
        return parseUuid(SlimefunStorage.get(level.getServer()).blockOwner(
                dimKey(level), pos.getX(), pos.getY(), pos.getZ()));
    }

    private static List<Map.Entry<String, Integer>> dominantLiquids(CompoundTag state) {
        List<Map.Entry<String, Integer>> sorted = new ArrayList<>();
        for (String type : CrystamaeMachinesData.TYPES) {
            int amount = state.getIntOr("crysta_" + type, 0);
            if (amount > 0) {
                sorted.add(Map.entry(type, amount));
            }
        }
        sorted.sort(Map.Entry.<String, Integer>comparingByValue().reversed());
        return sorted.stream().limit(3).toList();
    }

    private static boolean craftBasinItem(ServerLevel level, BlockPos pos, CompoundTag state, ItemStack input,
            BlockPos outputPos) {
        var liquids = dominantLiquids(state);
        if (liquids.size() != 3) {
            return false;
        }
        UUID owner = basinOwner(level, pos);
        for (BasinRecipe recipe : basinRecipes()) {
            if (!recipe.input().matchesIgnoreCount(input)
                    || !recipeMatches(recipe, liquids)
                    || !meetsRequirement(recipe.requirement(), level, pos, owner)) {
                continue;
            }
            ItemStack output = recipe.output().stack();
            CrystamaeSatchel.preserveUpgradeContents(input, output);
            spawnMachineDrop(level, Vec3.atCenterOf(outputPos), output);
            emptyBasin(state);
            spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                    ParticleTypes.WITCH, 20);
            touch(level);
            return true;
        }
        return false;
    }

    private static void consumeBasinInput(ItemEntity entity) {
        ItemStack stack = entity.getItem();
        if (stack.getCount() > 1) {
            entity.setItem(stack.copyWithCount(stack.getCount() - 1));
        } else {
            entity.discard();
        }
    }

    private static boolean recipeMatches(BasinRecipe recipe, List<Map.Entry<String, Integer>> liquids) {
        for (var liquid : liquids) {
            Integer required = recipe.liquids().get(liquid.getKey());
            if (required == null || required > liquid.getValue()) {
                return false;
            }
        }
        return true;
    }

    private static void emptyBasin(CompoundTag state) {
        for (String type : CrystamaeMachinesData.TYPES) {
            state.remove("crysta_" + type);
        }
    }

    private static int fillLevel(CompoundTag state) {
        int total = 0;
        for (String type : CrystamaeMachinesData.TYPES) {
            total += state.getIntOr("crysta_" + type, 0);
        }
        return total;
    }

    /** Test/inspection helper for one crysta type in a basin. */
    public static int basinAmount(Level level, BlockPos pos, String type) {
        return basinState(level, pos).getIntOr("crysta_" + type, 0);
    }

    /** Test helper for directly setting basin contents. */
    public static void setBasinAmount(Level level, BlockPos pos, String type, int amount) {
        basinState(level, pos).putInt("crysta_" + type, amount);
        touch(level);
    }

    public static int basinRecipeCount() {
        return basinRecipes().size();
    }

    private static List<BasinRecipe> basinRecipes() {
        if (recipes != null) {
            return recipes;
        }
        List<BasinRecipe> out = new ArrayList<>();
        for (JsonElement element : SlimefunData.recipes) {
            JsonObject row = element.getAsJsonObject();
            if (!row.has("liquefaction") || !row.has("grid")) {
                continue;
            }
            String outputId = row.get("out").isJsonPrimitive() ? row.get("out").getAsString() : null;
            if (outputId != null && SPELL_OUTPUTS.contains(outputId)) {
                continue;
            }
            JsonElement center = row.getAsJsonArray("grid").get(4);
            if (!center.isJsonObject()) {
                continue;
            }
            Ingredient input = Ingredient.parse(center.getAsJsonObject());
            Ingredient output = row.get("out").isJsonPrimitive()
                    ? Ingredient.sf(outputId, row.has("outCount") ? row.get("outCount").getAsInt() : 1)
                    : Ingredient.parse(row.getAsJsonObject("out"));
            if (input == null || output == null) {
                continue;
            }
            JsonObject liquid = row.getAsJsonObject("liquefaction").getAsJsonObject("liquid");
            Map<String, Integer> liquids = new HashMap<>();
            for (String type : liquid.keySet()) {
                liquids.put(type, liquid.get(type).getAsInt());
            }
            String requirement = row.getAsJsonObject("liquefaction").has("requirement")
                    ? row.getAsJsonObject("liquefaction").get("requirement").getAsString() : null;
            out.add(new BasinRecipe(input, output, outputId, Map.copyOf(liquids), requirement));
        }
        recipes = List.copyOf(out);
        return recipes;
    }

    private static boolean meetsRequirement(String requirement, ServerLevel level, BlockPos pos,
            UUID owner) {
        if (requirement == null) {
            return true;
        }
        LocalDate now = LocalDate.now();
        return switch (requirement) {
            case "day" -> level.getOverworldClockTime() % 24000 < 12000;
            case "night" -> level.getOverworldClockTime() % 24000 >= 12000;
            case "clear_weather" -> !level.isRaining() && !level.isThundering();
            case "storm" -> level.isRaining() || level.isThundering();
            case "beach_biome" -> level.getBiome(pos).unwrapKey()
                    .map(k -> k.identifier().toString().equals("minecraft:beach")).orElse(false);
            case "christmas" -> between(now, LocalDate.of(now.getYear(), 12, 20),
                    LocalDate.of(now.getYear() + 1, 1, 5));
            case "valentines" -> between(now, LocalDate.of(now.getYear(), 2, 6),
                    LocalDate.of(now.getYear(), 2, 20));
            case "birthday_cheesy" -> between(now, LocalDate.of(now.getYear(), 3, 28),
                    LocalDate.of(now.getYear(), 3, 30));
            case "birthday_bwhite" -> between(now, LocalDate.of(now.getYear(), 9, 9),
                    LocalDate.of(now.getYear(), 9, 11));
            case "birthday_decoy" -> between(now, LocalDate.of(now.getYear(), 12, 10),
                    LocalDate.of(now.getYear(), 12, 12));
            case "birthday_oddish" -> between(now, LocalDate.of(now.getYear(), 2, 11),
                    LocalDate.of(now.getYear(), 2, 13));
            case "tenth_anniversary" -> between(now, LocalDate.of(2023, 3, 8),
                    LocalDate.of(2023, 3, 22));
            case "max_story_rank" -> owner != null
                    && storiesUnlocked(level, owner) >= CrystamaeMachinesData.BLOCKS.size();
            case "max_gilding_rank" -> owner != null
                    && storiesGilded(level, owner) >= CrystamaeMachinesData.BLOCKS.size();
            case "max_spell_rank" -> owner != null && spellRank(level, owner) == SpellRank.GRANDMASTER_MAGI;
            default -> false;
        };
    }

    private static boolean between(LocalDate now, LocalDate startExclusive, LocalDate endExclusive) {
        return now.isAfter(startExclusive) && now.isBefore(endExclusive);
    }

    // ------------------------------------------------------------------
    // Prismatic Gilder
    // ------------------------------------------------------------------

    /** Consumes prismatic crystals around the gilder. */
    public static void consumeGilderItems(ServerLevel level, BlockPos pos) {
        AABB pull = new AABB(pos).inflate(3.0);
        Vec3 center = Vec3.atCenterOf(pos);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, pull, ItemEntity::isAlive)) {
            if ("CRY_CRYSTAL_PRISMATIC".equals(SlimefunItems.idOf(entity.getItem()))) {
                Vec3 delta = center.subtract(entity.position()).normalize().scale(0.08);
                entity.setDeltaMovement(entity.getDeltaMovement().add(delta));
            }
        }
        AABB inner = new AABB(pos.getX() - 0.25, pos.getY() - 0.25, pos.getZ() - 0.25,
                pos.getX() + 1.25, pos.getY() + 1.25, pos.getZ() + 1.25);
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, inner, ItemEntity::isAlive)) {
            if (!"CRY_CRYSTAL_PRISMATIC".equals(SlimefunItems.idOf(entity.getItem()))) {
                rejectItem(entity);
                continue;
            }
            CompoundTag state = machineState(level, pos);
            int fill = state.getIntOr("fill", 0);
            if (fill >= 5) {
                rejectItem(entity);
                continue;
            }
            state.putInt("fill", Math.min(5, fill + 1));
            ItemStack stack = entity.getItem();
            if (stack.getCount() > 1) {
                stack.shrink(1);
                entity.setItem(stack);
            } else {
                entity.discard();
            }
            spawnParticles(level, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                    net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFF0AA), 5);
            touch(level);
        }
    }

    // ------------------------------------------------------------------
    // Breaking buds / machines
    // ------------------------------------------------------------------

    private static boolean onBeforeBreak(Level level, Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide()) {
            return true;
        }
        if (state.is(Blocks.LARGE_AMETHYST_BUD) && harvestLargeBud(level, pos, true)) {
            return false;
        }
        String sfId = SlimefunBlocks.idAt(level, pos);
        if (sfId != null && ALTARS.containsKey(sfId)) {
            BROKEN_ALTARS.put(player.getUUID(), pos.immutable());
        } else if ("CRY_PRISMATIC_GILDER".equals(sfId)) {
            BROKEN_GILDERS.put(player.getUUID(), machineState(level, pos).getIntOr("fill", 0));
        }
        return true;
    }

    private static void onAfterBreak(Level level, Player player, BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide()) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        if (state.is(Blocks.SMALL_AMETHYST_BUD) || state.is(Blocks.MEDIUM_AMETHYST_BUD)) {
            String key = posKey(dimKey(level), pos);
            CompoundTag bud = findBud(st, key);
            if (!bud.isEmpty()) {
                st.machineState(BUD_INDEX).remove(key);
                removeBudFromAltar(st, bud.getStringOr("a", ""), key);
                st.touchMachines();
            }
        }
        BlockPos altar = BROKEN_ALTARS.remove(player.getUUID());
        if (altar != null && altar.equals(pos) && level instanceof ServerLevel server) {
            killAltar(server, st, pos);
        }
        Integer gilderFill = BROKEN_GILDERS.remove(player.getUUID());
        if (gilderFill != null && gilderFill > 0) {
            level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    2.0f, true, Level.ExplosionInteraction.NONE);
        }
    }

    /** Harvests a realised large bud. Returns false when it was only a vanilla bud. */
    public static boolean harvestLargeBud(Level level, BlockPos pos, boolean manual) {
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        String key = posKey(dimKey(level), pos);
        CompoundTag bud = findBud(st, key);
        if (bud.isEmpty()) {
            return false;
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        int rarity = bud.getIntOr("r", 0);
        if (bud.contains("e")) {
            String element = CrystamaeMachinesData.TYPES[bud.getIntOr("e", 0)];
            Block.popResource(level, pos,
                    SlimefunItems.stack("CRY_CRYSTAL_" + CrystamaeMachinesData.RARITIES[rarity] + "_" + element));
        } else {
            dropShardProfile(level, pos, rarity, bud.getIntOr("t", 0),
                    bud.getBooleanOr("u", false), bud.getStringOr("m", ""),
                    bud.getBooleanOr("g", false) && manual);
        }
        st.machineState(BUD_INDEX).remove(key);
        removeBudFromAltar(st, bud.getStringOr("a", ""), key);
        st.touchMachines();
        return true;
    }

    /** Exact upstream StoryShardProfile.dropShards behavior. */
    public static void dropShardProfile(Level level, BlockPos pos, int rarity, int type,
            boolean unique, String material, boolean gildedManual) {
        int[] profile;
        if (unique) {
            CrystamaeMachinesData.BlockDef def = CrystamaeMachinesData.BLOCKS.get(material);
            profile = def != null ? def.uniqueShards : null;
        } else {
            profile = CrystamaeMachinesData.GENERIC_STORIES[type].shards;
        }
        if (profile == null) {
            profile = new int[9];
        }
        rarity = Math.max(0, Math.min(5, rarity));
        for (int shardType = 0; shardType < 9; shardType++) {
            int amount = profile[shardType] * gildedMultiplier(level, gildedManual);
            if (amount > 0) {
                Block.popResource(level, pos, SlimefunItems.stack("CRY_CRYSTAL_"
                        + CrystamaeMachinesData.RARITIES[rarity] + "_"
                        + CrystamaeMachinesData.TYPES[shardType], amount));
            }
            if (gildedManual && rarity != 5 && level.getRandom().nextInt(100) < rarity + 1) {
                Block.popResource(level, pos, SlimefunItems.stack("CRY_ARCANE_SIGIL"));
            }
        }
    }

    private static int gildedMultiplier(Level level, boolean gilded) {
        if (!gilded) {
            return 1;
        }
        int roll = level.getRandom().nextInt(100) + 1;
        if (roll < 5) {
            return 4;
        }
        if (roll < 25) {
            return 3;
        }
        return 2;
    }

    private static void killAltar(ServerLevel level, SlimefunStorage st, BlockPos altarPos) {
        String blockKey = posKey(dimKey(level), altarPos);
        migrateLegacyAltar(st, blockKey);
        String altarKey = ALTAR_PREFIX + blockKey;
        CompoundTag altarState = st.machineState(altarKey);
        CompoundTag index = st.machineState(BUD_INDEX);
        for (Tag tag : altarState.getListOrEmpty("buds")) {
            String key = tag.asString().orElse("");
            BlockPos pos = unposKey(key);
            if (pos != null) {
                var state = level.getBlockState(pos);
                if (state.is(Blocks.SMALL_AMETHYST_BUD) || state.is(Blocks.MEDIUM_AMETHYST_BUD)
                        || state.is(Blocks.LARGE_AMETHYST_BUD)) {
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                }
            }
            index.remove(key);
        }
        CompoundTag machine = st.machineStateOrNull(MACHINE_PREFIX + blockKey);
        if (machine != null) {
            ItemStack input = Electric.decodeStack(machine.getCompoundOrEmpty("input"));
            if (!input.isEmpty()) {
                spawnMachineDrop(level, Vec3.atCenterOf(altarPos), input);
            }
        }
        st.clearMachineState(altarKey);
        st.clearMachineState(MACHINE_PREFIX + blockKey);
        st.touchMachines();
    }

    private static CompoundTag findBud(SlimefunStorage st, String key) {
        CompoundTag index = st.machineState(BUD_INDEX);
        if (!index.contains(key)) {
            CompoundTag legacy = st.machineStateOrNull(LEGACY_BUD_INDEX);
            String altar = legacy == null ? "" : legacy.getCompoundOrEmpty(key).getStringOr("a", "");
            if (!altar.isEmpty()) {
                migrateLegacyAltar(st, altar);
            }
        }
        return index.getCompoundOrEmpty(key);
    }

    private static void migrateLegacyAltar(SlimefunStorage st, String blockKey) {
        String legacyKey = LEGACY_ALTAR_PREFIX + blockKey;
        CompoundTag legacyAltar = st.machineStateOrNull(legacyKey);
        if (legacyAltar == null) {
            return;
        }
        CompoundTag legacyIndex = st.machineStateOrNull(LEGACY_BUD_INDEX);
        if (legacyIndex != null) {
            String altarKey = ALTAR_PREFIX + blockKey;
            CompoundTag altar = st.machineState(altarKey);
            ListTag buds = altar.getListOrEmpty("buds");
            CompoundTag index = st.machineState(BUD_INDEX);
            for (Tag tag : legacyAltar.getListOrEmpty("buds")) {
                String key = tag.asString().orElse("");
                CompoundTag bud = legacyIndex.getCompoundOrEmpty(key);
                if (!blockKey.equals(bud.getStringOr("a", ""))) {
                    continue;
                }
                if (!index.contains(key)) {
                    bud.putString("a", altarKey);
                    index.put(key, bud);
                    buds.add(tag);
                }
                legacyIndex.remove(key);
            }
            altar.put("buds", buds);
        }
        st.clearMachineState(legacyKey);
    }

    private static void removeBudFromAltar(SlimefunStorage st, String altarKey, String budKey) {
        if (altarKey.isEmpty()) {
            return;
        }
        CompoundTag altar = st.machineState(altarKey);
        ListTag kept = new ListTag();
        for (Tag tag : altar.getListOrEmpty("buds")) {
            if (!budKey.equals(tag.asString().orElse(""))) {
                kept.add(tag);
            }
        }
        altar.put("buds", kept);
    }

    // ------------------------------------------------------------------
    // Player statistics used by ranks
    // ------------------------------------------------------------------

    public static void unlockUniqueStory(Level level, UUID player, String material) {
        storyStats(level, player, material).putBoolean("unlocked", true);
    }

    public static void unlockStoryGilded(Level level, UUID player, String material) {
        storyStats(level, player, material).putBoolean("gilded", true);
    }

    public static void addChronicle(Level level, UUID player, String material) {
        CompoundTag stats = storyStats(level, player, material);
        stats.putInt("chronicled", stats.getIntOr("chronicled", 0) + 1);
    }

    public static void addRealisation(Level level, UUID player, String material) {
        CompoundTag stats = storyStats(level, player, material);
        stats.putInt("realised", stats.getIntOr("realised", 0) + 1);
    }

    public static int storiesUnlocked(Level level, UUID player) {
        int count = 0;
        CompoundTag stories = playerStats(level, player).getCompoundOrEmpty("stories");
        for (String material : stories.keySet()) {
            if (stories.getCompoundOrEmpty(material).getBooleanOr("unlocked", false)) {
                count++;
            }
        }
        return count;
    }

    public static int storiesGilded(Level level, UUID player) {
        int count = 0;
        CompoundTag stories = playerStats(level, player).getCompoundOrEmpty("stories");
        for (String material : stories.keySet()) {
            if (stories.getCompoundOrEmpty(material).getBooleanOr("gilded", false)) {
                count++;
            }
        }
        return count;
    }

    private static CompoundTag storyStats(Level level, UUID player, String material) {
        CompoundTag playerState = playerStats(level, player);
        CompoundTag stories = playerState.getCompoundOrEmpty("stories");
        CompoundTag stats = stories.getCompoundOrEmpty(material);
        stories.put(material, stats);
        playerState.put("stories", stories);
        return stats;
    }

    private static CompoundTag playerStats(Level level, UUID player) {
        return SlimefunStorage.get(level.getServer()).machineState(PLAYER_PREFIX + player);
    }

    public enum SpellRank {
        GRANDMASTER_MAGI(100), MASTER_MAGI(90), MAGI(70), SORCERER(50),
        CONJURER(30), WIZARD(20), MAGE(10), APPRENTICE(0);

        private final int percentRequired;

        SpellRank(int percentRequired) {
            this.percentRequired = percentRequired;
        }
    }

    public static SpellRank spellRank(Level level, UUID player) {
        int total = CrystamaeHistoriaMagic.SPELLS.size();
        int percent = total == 0 ? 0 : spellsUnlocked(level, player) * 100 / total;
        for (SpellRank rank : SpellRank.values()) {
            if (percent >= rank.percentRequired) return rank;
        }
        return SpellRank.APPRENTICE;
    }

    public static int spellsUnlocked(Level level, UUID player) {
        CompoundTag spells = readSpellStats(level, player);
        int unlocked = 0;
        for (String spell : CrystamaeHistoriaMagic.SPELLS.keySet()) {
            if (spells.getCompoundOrEmpty(spell).getBooleanOr("unlocked", false)) {
                unlocked++;
            }
        }
        return unlocked;
    }

    public static int spellUsages(Level level, UUID player, String spell) {
        return readSpellStats(level, player).getCompoundOrEmpty(spell).getIntOr("uses", 0);
    }

    private static CompoundTag readSpellStats(Level level, UUID player) {
        CompoundTag stats = SlimefunStorage.get(level.getServer()).machineStateOrNull(PLAYER_PREFIX + player);
        return stats == null ? new CompoundTag() : stats.getCompoundOrEmpty("spells");
    }

    private static CompoundTag spellStats(Level level, UUID player, String spell) {
        CompoundTag stats = playerStats(level, player);
        CompoundTag spells = stats.getCompoundOrEmpty("spells");
        CompoundTag progress = spells.getCompoundOrEmpty(spell);
        spells.put(spell, progress);
        stats.put("spells", spells);
        return progress;
    }

    static void unlockSpell(Level level, UUID player, String spell) {
        spellStats(level, player, spell).putBoolean("unlocked", true);
        touch(level);
    }

    static void addSpellUsage(Level level, UUID player, String spell) {
        CompoundTag progress = spellStats(level, player, spell);
        int casts = progress.getIntOr("uses", 0);
        if (casts < Integer.MAX_VALUE) {
            progress.putInt("uses", casts + 1);
            touch(level);
        }
    }

    // ------------------------------------------------------------------
    // Shared helpers
    // ------------------------------------------------------------------

    private static CompoundTag basinState(Level level, BlockPos pos) {
        CompoundTag state = machineState(level, pos);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String oldKey = "cry_basin:" + dimKey(level) + ";" + pos.asLong();
        CompoundTag old = storage.machineStateOrNull(oldKey);
        if (old != null) {
            for (String type : CrystamaeMachinesData.TYPES) {
                int amount = old.getIntOr(type, 0);
                if (amount > 0) {
                    String key = "crysta_" + type;
                    state.putInt(key, state.getIntOr(key, 0) + amount);
                }
            }
            storage.clearMachineState(oldKey);
        }
        return state;
    }

    private static CompoundTag machineState(Level level, BlockPos pos) {
        String key = dimKey(level) + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        return SlimefunStorage.get(level.getServer()).machineState(MACHINE_PREFIX + key);
    }

    private static void touch(Level level) {
        SlimefunStorage.get(level.getServer()).touchMachines();
    }

    private static void giveOrDrop(Player player, ItemStack stack) {
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    private static void spawnMachineDrop(ServerLevel level, Vec3 pos, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, pos.x, pos.y, pos.z, stack);
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    private static void tell(Player player, String message) {
        player.sendSystemMessage(Component.literal(message));
    }

    private static void rejectItem(ItemEntity item) {
        double x = (-0.9 + item.level().getRandom().nextDouble() * (1.1 - (-0.9)));
        double z = (-0.9 + item.level().getRandom().nextDouble() * (1.1 - (-0.9)));
        item.setDeltaMovement(x, 0.5, z);
    }

    private static AABB basinBox(BlockPos pos) {
        return new AABB(pos.getX() + 0.2, pos.getY() + 0.2, pos.getZ() + 0.2,
                pos.getX() + 0.8, pos.getY() + 0.8, pos.getZ() + 0.8);
    }

    private static void spawnParticles(Level level, double x, double y, double z,
            net.minecraft.core.particles.ParticleOptions particle, int count) {
        if (level instanceof ServerLevel server) {
            server.sendParticles(particle, x, y, z, count, 0.2, 0.2, 0.2, 0.02);
        }
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.substring(0, key.indexOf(';'));
        ResourceKey<Level> resourceKey = ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION,
                net.minecraft.resources.Identifier.parse(dim));
        return server.getLevel(resourceKey);
    }

    private static BlockPos posFromKey(String key) {
        String[] parts = key.split(";");
        if (parts.length != 4) {
            return null;
        }
        try {
            return new BlockPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                    Integer.parseInt(parts[3]));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String posKey(String dim, BlockPos pos) {
        return dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }

    private static BlockPos unposKey(String key) {
        return posFromKey(key);
    }

    private static UUID parseUuid(String text) {
        try {
            return UUID.fromString(text);
        } catch (RuntimeException ex) {
            return null;
        }
    }
}

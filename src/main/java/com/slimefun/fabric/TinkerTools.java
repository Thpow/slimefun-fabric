package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** SlimeTinker part parsing and upstream ToolTable tool construction. */
public final class TinkerTools {

    private static final int CLICK_INFO = 0xe4ed32;
    private static final int ITEM_TOOL = 0xc2fc03;
    private static final int PASSIVE = 0xaaaaaa;
    private static final String LINE = "-".repeat(25);
    private static final String[] HEAD_TYPES = {"SHOVEL", "SWORD", "PICK", "AXE", "HOE"};

    public record Part(String type, String material) {}

    private TinkerTools() {}

    public static Part headPart(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (id == null || !id.startsWith("PART_HEAD_")) {
            return null;
        }
        String rest = id.substring("PART_HEAD_".length());
        for (String type : HEAD_TYPES) {
            if (!rest.startsWith(type)) {
                continue;
            }
            String material = rest.substring(type.length());
            if (TinkerMaterials.isMaterial(material)) {
                return new Part(type, material);
            }
        }
        return null;
    }

    public static String bindingMaterial(ItemStack stack) {
        return materialAfter(stack, "PART_BINDING_");
    }

    public static String rodMaterial(ItemStack stack) {
        return materialAfter(stack, "PART_ROD_");
    }

    private static String materialAfter(ItemStack stack, String prefix) {
        String id = SlimefunItems.idOf(stack);
        if (id == null || !id.startsWith(prefix)) {
            return null;
        }
        String material = id.substring(prefix.length());
        return TinkerMaterials.isMaterial(material) ? material : null;
    }

    private static final String[] ARMOUR_TYPES = {"CHESTPLATE", "LEGGINGS", "HELMET", "BOOTS"};

    public static Part platePart(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        if (id == null || !id.startsWith("PART_PLATES_")) {
            return null;
        }
        String rest = id.substring("PART_PLATES_".length());
        for (String type : ARMOUR_TYPES) {
            if (!rest.startsWith(type)) {
                continue;
            }
            String material = rest.substring(type.length());
            if (TinkerMaterials.isMaterial(material)) {
                return new Part(type, material);
            }
        }
        return null;
    }

    public static String gambesonMaterial(ItemStack stack) {
        return materialAfter(stack, "PART_GAMBESON_");
    }

    public static String linksMaterial(ItemStack stack) {
        return materialAfter(stack, "PART_LINKS_");
    }

    /** Build assembled armour exactly as upstream ArmourTable#getTool does. */
    public static ItemStack buildArmour(ItemStack plates, ItemStack gambeson, ItemStack links) {
        Part platePart = platePart(plates);
        String gambesonMaterial = gambesonMaterial(gambeson);
        String linksMaterial = linksMaterial(links);
        if (platePart == null || gambesonMaterial == null || linksMaterial == null) {
            return ItemStack.EMPTY;
        }
        String id = switch (platePart.type()) {
            case "HELMET" -> "ARMOUR_HELM";
            case "CHESTPLATE" -> "ARMOUR_CHESTPLATE";
            case "LEGGINGS" -> "ARMOUR_LEGGINGS";
            case "BOOTS" -> "ARMOUR_BOOTS";
            default -> throw new IllegalStateException("Unexpected armour type: " + platePart.type());
        };
        Item vanillaBase = switch (platePart.type()) {
            case "HELMET" -> Items.LEATHER_HELMET;
            case "CHESTPLATE" -> Items.LEATHER_CHESTPLATE;
            case "LEGGINGS" -> Items.LEATHER_LEGGINGS;
            case "BOOTS" -> Items.LEATHER_BOOTS;
            default -> throw new IllegalStateException("Unexpected armour type: " + platePart.type());
        };
        ItemStack template = SlimefunItems.stack(id);
        ItemStack armour = new ItemStack(vanillaBase);
        CustomData identity = template.get(DataComponents.CUSTOM_DATA);
        if (identity != null) {
            armour.set(DataComponents.CUSTOM_DATA, CustomData.of(identity.copyTag().copy()));
        }
        armour.set(DataComponents.CUSTOM_NAME, assembledName(
                platePart.material(), gambesonMaterial, linksMaterial, platePart.type()));
        armour.set(DataComponents.LORE, new ItemLore(armourLore(
                platePart.material(), gambesonMaterial, linksMaterial, 0, 0, 100, 0)));
        return armour;
    }

    public static List<Component> armourLore(
            String plates, String gambeson, String links, int level, int exp, int requiredExp, int modSlots) {
        List<Component> lore = new ArrayList<>();
        lore.add(gray(LINE));
        lore.add(materialLine("P: ", plates));
        lore.add(materialLine("G: ", gambeson));
        lore.add(materialLine("L: ", links));
        lore.add(gray(LINE));
        lore.add(traitLine(plates, "plates"));
        lore.add(traitLine(gambeson, "gambeson"));
        lore.add(traitLine(links, "links"));
        lore.add(gray(LINE));
        lore.add(Component.empty()
                .append(colored("Level: ", ITEM_TOOL))
                .append(colored(String.valueOf(level), 0xffffff))
                .append(gray(" (" + exp + " / " + requiredExp + ")")));
        lore.add(Component.empty()
                .append(colored("Modifier Slots: ", ITEM_TOOL))
                .append(colored(String.valueOf(modSlots), 0xffffff)));
        lore.add(gray(LINE));
        return lore;
    }

    public static boolean cannotDrop(ItemStack stack) {
        if (TinkerProgression.isTool(stack)) {
            String rod = materialFromVisibleLore(stack, 'R');
            return "SOLDER".equals(rod) || "UNPATENTABLIUM".equals(rod);
        }
        return TinkerProgression.isArmour(stack) && "SOLDER".equals(materialFromVisibleLore(stack, 'L'));
    }

    /** Build the assembled tool exactly as upstream ToolTable#getTool does. */
    public static ItemStack buildTool(ItemStack head, ItemStack binding, ItemStack rod) {
        Part headPart = headPart(head);
        String binderMaterial = bindingMaterial(binding);
        String rodMaterial = rodMaterial(rod);
        if (headPart == null || binderMaterial == null || rodMaterial == null) {
            return ItemStack.EMPTY;
        }
        boolean explosive = "REINFORCED_ALLOY".equals(headPart.material())
                || "INFINITY_SINGULARITY".equals(headPart.material())
                || "OSMIUM".equals(headPart.material())
                || "HARDENED_METAL".equals(rodMaterial);
        String toolType = switch (headPart.type()) {
            case "SHOVEL" -> "SHOVEL";
            case "PICK" -> "PICKAXE";
            case "AXE" -> "AXE";
            case "HOE" -> "HOE";
            case "SWORD" -> "SWORD";
            default -> throw new IllegalStateException("Unexpected part type: " + headPart.type());
        };
        String id = "TOOL_" + toolType + (explosive ? "_EXP" : "");
        ItemStack template = SlimefunItems.stack(id);
        Item vanillaBase = switch (toolType) {
            case "SHOVEL" -> Items.STONE_SHOVEL;
            case "PICKAXE" -> Items.STONE_PICKAXE;
            case "AXE" -> Items.STONE_AXE;
            case "HOE" -> Items.STONE_HOE;
            case "SWORD" -> Items.STONE_SWORD;
            default -> throw new IllegalStateException("Unexpected tool type: " + toolType);
        };

        ItemStack tool = new ItemStack(vanillaBase);
        CustomData identity = template.get(DataComponents.CUSTOM_DATA);
        if (identity != null) {
            tool.set(DataComponents.CUSTOM_DATA, CustomData.of(identity.copyTag().copy()));
        }
        tool.set(DataComponents.CUSTOM_NAME, assembledName(
                headPart.material(), binderMaterial, rodMaterial, headPart.type()));
        tool.set(DataComponents.LORE, new ItemLore(toolLore(
                headPart.material(), binderMaterial, rodMaterial, 0, 0, 100, 0)));
        return tool;
    }

    public static Component assembledName(String head, String binder, String rod, String type) {
        return Component.empty()
                .append(colored(titleCase(head), TinkerMaterials.color(head)))
                .append(Component.literal("-"))
                .append(colored(titleCase(binder), TinkerMaterials.color(binder)))
                .append(Component.literal("-"))
                .append(colored(titleCase(rod), TinkerMaterials.color(rod)))
                .append(Component.literal(" "))
                .append(colored(titleCase(type), 0xffffff));
    }

    public static List<Component> toolLore(
            String head, String binder, String rod, int level, int exp, int requiredExp, int modSlots) {
        List<Component> lore = new ArrayList<>();
        lore.add(gray(LINE));
        lore.add(materialLine("H: ", head));
        lore.add(materialLine("B: ", binder));
        lore.add(materialLine("R: ", rod));
        lore.add(gray(LINE));
        lore.add(traitLine(head, "head"));
        lore.add(traitLine(binder, "binder"));
        lore.add(traitLine(rod, "rod"));
        lore.add(gray(LINE));
        lore.add(Component.empty()
                .append(colored("Level: ", ITEM_TOOL))
                .append(colored(String.valueOf(level), 0xffffff))
                .append(gray(" (" + exp + " / " + requiredExp + ")")));
        lore.add(Component.empty()
                .append(colored("Modifier Slots: ", ITEM_TOOL))
                .append(colored(String.valueOf(modSlots), 0xffffff)));
        lore.add(gray(LINE));
        return lore;
    }

    private static Component materialLine(String prefix, String material) {
        return Component.empty()
                .append(colored(prefix, CLICK_INFO))
                .append(colored(titleCase(material), TinkerMaterials.color(material)));
    }

    private static Component traitLine(String material, String part) {
        String trait = TinkerMaterials.traitName(material, part);
        return colored(trait != null ? trait : "None", TinkerMaterials.color(material));
    }

    private static Component colored(String text, int rgb) {
        return Component.literal(text).setStyle(Style.EMPTY
                .withColor(TextColor.fromRgb(rgb)).withItalic(false));
    }

    private static Component gray(String text) {
        return colored(text, PASSIVE);
    }

    /** Upstream ThemeUtils#toTitleCase for the underscore-delimited ids used here. */
    public static String titleCase(String string) {
        StringBuilder builder = new StringBuilder();
        boolean capNext = true;
        for (char character : string.toCharArray()) {
            character = capNext ? Character.toUpperCase(character) : Character.toLowerCase(character);
            builder.append(character);
            capNext = " _'-/".indexOf(character) >= 0;
        }
        String built = builder.toString();
        for (char c : " _'-/".toCharArray()) {
            built = built.replace(c, ' ');
        }
        return built;
    }

    /** Parse the material shown in the visible H:/B:/R: lore lines. */
    public static String materialFromVisibleLore(ItemStack stack, char slot) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null) {
            return null;
        }
        String prefix = slot + ": ";
        for (Component line : lore.lines()) {
            String text = line.getString();
            if (!text.startsWith(prefix)) {
                continue;
            }
            String wanted = text.substring(prefix.length());
            // Visible names are title case; recover the upstream id by matching
            // against extracted material metadata rather than trusting casing.
            return TITLE_CASE_IDS.get(wanted);
        }
        return null;
    }

    // Precomputed once: recomputing titleCase() for every material x every lore
    // line x every trait tick is the same NBT-scan hot-loop class as the menu
    // decode spiral — the gametest harness measured minutes per tick.
    private static final java.util.Map<String, String> TITLE_CASE_IDS = buildTitleCaseIds();

    private static java.util.Map<String, String> buildTitleCaseIds() {
        java.util.Map<String, String> map = new java.util.HashMap<>();
        for (String material : materialIds()) {
            map.put(titleCase(material), material);
        }
        return java.util.Collections.unmodifiableMap(map);
    }

    private static List<String> materialIds() {
        // Materials are stable after startup; reflection-free access is enough
        // for the 100 upstream materials represented in tinker_materials.json.
        // This method is intentionally package-private data rather than hidden
        // item state: composition remains visible in name/lore.
        return MaterialIdsHolder.IDS;
    }

    private static final class MaterialIdsHolder {
        private static final List<String> IDS = loadIds();

        private static List<String> loadIds() {
            List<String> ids = new ArrayList<>();
            try (var in = TinkerTools.class.getResourceAsStream("/slimefun/tinker_materials.json")) {
                var root = com.google.gson.JsonParser.parseReader(
                        new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                        .getAsJsonObject();
                for (String id : root.getAsJsonObject("materials").keySet()) {
                    ids.add(id);
                }
                ids.sort((a, b) -> Integer.compare(b.length(), a.length()));
            } catch (java.io.IOException exception) {
                throw new ExceptionInInitializerError(exception);
            }
            return ids;
        }
    }
}

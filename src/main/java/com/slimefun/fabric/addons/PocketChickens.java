package com.slimefun.fabric.addons;

import com.slimefun.fabric.SlimefunItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Pocket Chicken capture, visible metadata, and release conversion.
 *
 * <p>The complete entity snapshot is retained so a released chicken is the
 * same vanilla chicken that was captured. Every player-relevant part of that
 * snapshot is mirrored into visible item lore (health, custom name, fire, age,
 * and — after sequencing — DNA and resource type), satisfying the port's
 * vanilla-client rule while remaining compatible with vanilla inventories.
 */
final class PocketChickens {

    static final String ITEM_ID = "GCE_POCKET_CHICKEN";
    private static final String ENTITY_KEY = "gce_entity";
    private static final String DNA_STATE_KEY = "gce_dna_state";
    private static final String LEGACY_DNA_KEY = "gce_dna";
    private static final String LEGACY_LEARNED_KEY = "gce_learned";
    private static final String LEGACY_BABY_KEY = "gce_baby";
    private static final String HEALTH_KEY = "gce_health";
    private static final String CUSTOM_NAME_KEY = "gce_stored_custom_name";
    private static final String HAS_CUSTOM_NAME_KEY = "gce_has_custom_name";
    private static final String CUSTOM_NAME_VISIBLE_KEY = "gce_custom_name_visible";
    private static final String BABY_KEY = "gce_snapshot_baby";
    private static final String FIRE_KEY = "gce_on_fire";
    private static final double MAX_CHICKEN_HEALTH = 4.0;

    private static final int GRAY = 11184810;
    private static final int YELLOW = 16777045;

    /** Normalized dynamic metadata plus the complete optional entity snapshot. */
    record Snapshot(CompoundTag entity, String dna, double health, String customName,
            boolean customNameVisible, boolean baby, boolean onFire) {}

    private PocketChickens() {}

    static boolean isPocketChicken(ItemStack stack) {
        return ITEM_ID.equals(SlimefunItems.idOf(stack)) && read(stack) != null;
    }

    static String dnaOf(ItemStack stack) {
        Snapshot snapshot = read(stack);
        return snapshot == null ? null : snapshot.dna();
    }

    static boolean isAdult(ItemStack stack) {
        Snapshot snapshot = read(stack);
        return snapshot != null && !snapshot.baby();
    }

    static boolean isLearned(ItemStack stack) {
        Snapshot snapshot = read(stack);
        return snapshot != null && ChickenGenetics.learned(snapshot.dna());
    }

    static double health(ItemStack stack) {
        Snapshot snapshot = read(stack);
        return snapshot == null ? 0.0 : snapshot.health();
    }

    /** Capture upstream metadata, stripping the display resource suffix that
     *  release appended so repeated capture/release cycles do not duplicate it. */
    static ItemStack capture(Chicken chicken) {
        String dna = entityDna(chicken);
        if (dna == null) {
            dna = ChickenGenetics.randomState();
        }

        if (GeneticChickengineering.settings().displayResourceInName()
                && ChickenGenetics.learned(dna) && chicken.hasCustomName() && chicken.isCustomNameVisible()) {
            String replacement = "(" + ChickenGenetics.displayName(ChickenGenetics.typing(dna)) + ")";
            String stripped = chicken.getCustomName().getString().replace(replacement, "");
            if (stripped.isEmpty()) {
                chicken.setCustomName(null);
                chicken.setCustomNameVisible(false);
            } else {
                chicken.setCustomName(Component.literal(stripped));
            }
        }

        TagValueOutput output = TagValueOutput.createWithContext(
                ProblemReporter.DISCARDING, chicken.registryAccess());
        chicken.saveWithoutId(output);
        CompoundTag entityTag = output.buildResult();

        Component custom = chicken.getCustomName();
        return create(dna, entityTag, chicken.getHealth(),
                custom == null ? null : custom.getString(), chicken.isCustomNameVisible(),
                chicken.isBaby(), chicken.getRemainingFireTicks() > 0);
    }

    /** Upstream ChickenUtils.fromDNA: fresh chicken metadata, health 4, and
     *  age -24000 for babies / 6000 for adults when released. */
    static ItemStack fromDna(String dna, boolean baby) {
        return create(dna, null, MAX_CHICKEN_HEALTH, null, false, baby, false);
    }

    static ItemStack breed(ItemStack first, ItemStack second) {
        String firstDna = dnaOf(first);
        String secondDna = dnaOf(second);
        String child = ChickenGenetics.breed(firstDna, secondDna);
        return child == null ? ItemStack.EMPTY : fromDna(child, true);
    }

    static ItemStack learn(ItemStack input) {
        Snapshot snapshot = read(input);
        if (snapshot == null) {
            return ItemStack.EMPTY;
        }
        ItemStack out = input.copyWithCount(1);
        write(out, snapshot.entity(), ChickenGenetics.learn(snapshot.dna()), snapshot.health(),
                snapshot.customName(), snapshot.customNameVisible(), snapshot.baby(), snapshot.onFire());
        return out;
    }

    /** Upstream GrowthChamber output: baby flag cleared (release age 6000, breedable). */
    static ItemStack grown(ItemStack input) {
        Snapshot snapshot = read(input);
        if (snapshot == null) {
            return ItemStack.EMPTY;
        }
        ItemStack out = input.copyWithCount(1);
        write(out, snapshot.entity(), snapshot.dna(), snapshot.health(),
                snapshot.customName(), snapshot.customNameVisible(), false, snapshot.onFire());
        return out;
    }

    static ItemStack withHealth(ItemStack input, double health) {
        Snapshot snapshot = read(input);
        if (snapshot == null) {
            return ItemStack.EMPTY;
        }
        ItemStack out = input.copyWithCount(1);
        write(out, snapshot.entity(), snapshot.dna(),
                Math.max(0.0, Math.min(MAX_CHICKEN_HEALTH, health)),
                snapshot.customName(), snapshot.customNameVisible(), snapshot.baby(), snapshot.onFire());
        return out;
    }

    /** Release the item as a vanilla chicken at the center of {@code pos}. */
    static Chicken spawn(ServerLevel level, ItemStack stack, BlockPos pos) {
        Snapshot snapshot = read(stack);
        if (snapshot == null) {
            return null;
        }
        Chicken chicken = EntityTypes.CHICKEN.create(level, EntitySpawnReason.LOAD);
        if (chicken == null) {
            return null;
        }

        if (snapshot.entity() != null) {
            chicken.load(TagValueInput.create(
                    ProblemReporter.DISCARDING, chicken.registryAccess(), snapshot.entity()));
        }

        // Dynamic values which machines may have changed after the original
        // entity snapshot was captured. Age is only overridden when it differs
        // (or for synthetic bred/from-DNA chickens) so captured breeding/age
        // state otherwise round-trips exactly.
        if (snapshot.entity() == null || snapshot.baby() != chicken.isBaby()) {
            chicken.setAge(snapshot.baby() ? -24000 : 6000);
        }
        chicken.setHealth((float) Math.max(0.0,
                Math.min(snapshot.health(), chicken.getMaxHealth())));
        if (snapshot.entity() == null) {
            if (snapshot.customName() != null) {
                chicken.setCustomName(Component.literal(snapshot.customName()));
            }
            chicken.setCustomNameVisible(snapshot.customNameVisible());
        }

        if (GeneticChickengineering.settings().displayResourceInName() && ChickenGenetics.learned(snapshot.dna())) {
            String base = snapshot.customName();
            if ((base == null || base.isEmpty()) && chicken.getCustomName() != null) {
                base = chicken.getCustomName().getString();
            }
            String suffix = "(" + ChickenGenetics.displayName(ChickenGenetics.typing(snapshot.dna())) + ")";
            chicken.setCustomName(Component.literal(
                    (base == null || base.isEmpty() ? "" : base + " ") + suffix));
            chicken.setCustomNameVisible(true);
        }

        // MC 26.3 entities have a persistent vanilla CUSTOM_DATA component,
        // the direct equivalent of upstream's hidden entity PDC DNA key.
        CustomData entityData = chicken.get(DataComponents.CUSTOM_DATA);
        CompoundTag entityTag = entityData == null ? new CompoundTag() : entityData.copyTag();
        entityTag.putString(DNA_STATE_KEY, snapshot.dna());
        chicken.setComponent(DataComponents.CUSTOM_DATA, CustomData.of(entityTag));

        chicken.snapTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                chicken.getYRot(), chicken.getXRot());
        return chicken;
    }

    private static ItemStack create(String dna, CompoundTag entity, double health,
            String customName, boolean customNameVisible, boolean baby, boolean onFire) {
        ItemStack stack = SlimefunItems.stack(ITEM_ID);
        write(stack, entity, dna, health, customName, customNameVisible, baby, onFire);
        return stack;
    }

    private static void write(ItemStack stack, CompoundTag entity, String dna, double health,
            String customName, boolean customNameVisible, boolean baby, boolean onFire) {
        CompoundTag root = tag(stack);
        root.putString(DNA_STATE_KEY, dna);
        root.remove(LEGACY_DNA_KEY);
        root.remove(LEGACY_LEARNED_KEY);
        root.remove(LEGACY_BABY_KEY);
        if (entity == null) {
            root.remove(ENTITY_KEY);
        } else {
            root.put(ENTITY_KEY, entity);
        }
        root.putDouble(HEALTH_KEY, health);
        root.putBoolean(HAS_CUSTOM_NAME_KEY, customName != null);
        if (customName != null) {
            root.putString(CUSTOM_NAME_KEY, customName);
        } else {
            root.remove(CUSTOM_NAME_KEY);
        }
        root.putBoolean(CUSTOM_NAME_VISIBLE_KEY, customNameVisible);
        root.putBoolean(BABY_KEY, baby);
        root.putBoolean(FIRE_KEY, onFire);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(root));
        refreshLore(stack, dna, health, customName, baby, onFire);
    }

    private static Snapshot read(ItemStack stack) {
        if (stack.isEmpty() || !ITEM_ID.equals(SlimefunItems.idOf(stack))) {
            return null;
        }
        CompoundTag root = tag(stack);
        String dna = root.getStringOr(DNA_STATE_KEY, "");
        boolean legacy = false;
        if (!ChickenGenetics.validState(dna)) {
            String legacyNotation = root.getStringOr(LEGACY_DNA_KEY, "");
            dna = ChickenGenetics.stateFromNotation(
                    legacyNotation, root.getBooleanOr(LEGACY_LEARNED_KEY, false));
            legacy = ChickenGenetics.validState(dna);
        }
        if (!ChickenGenetics.validState(dna)) {
            return null;
        }
        CompoundTag entity = root.getCompound(ENTITY_KEY).orElse(null);
        double health = root.getDoubleOr(HEALTH_KEY, MAX_CHICKEN_HEALTH);
        String customName = root.getBooleanOr(HAS_CUSTOM_NAME_KEY, false)
                ? root.getStringOr(CUSTOM_NAME_KEY, "") : null;
        boolean customVisible = root.getBooleanOr(CUSTOM_NAME_VISIBLE_KEY, false);
        boolean baby = root.contains(BABY_KEY)
                ? root.getBooleanOr(BABY_KEY, false)
                : legacy && root.getBooleanOr(LEGACY_BABY_KEY, false);
        boolean onFire = root.getBooleanOr(FIRE_KEY, false);
        return new Snapshot(entity, dna, health, customName, customVisible, baby, onFire);
    }

    private static CompoundTag tag(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }

    private static String entityDna(Chicken chicken) {
        CustomData data = chicken.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        String state = data.copyTag().getStringOr(DNA_STATE_KEY, "");
        return ChickenGenetics.validState(state) ? state : null;
    }

    /** Rebuild dynamic lore from the item definition every time so stale
     *  metadata lines can never survive machine processing. */
    private static void refreshLore(ItemStack stack, String dna, double health,
            String customName, boolean baby, boolean onFire) {
        List<Component> lines = new ArrayList<>();
        var definition = SlimefunItems.get(ITEM_ID);
        if (definition != null) {
            lines.addAll(definition.lore());
        }
        lines.add(Component.empty());
        lines.add(loreLine("Health: ", Double.toString(health)));
        if (customName != null && !customName.isEmpty()) {
            lines.add(loreLine("Name: ", customName));
        }
        if (onFire) {
            lines.add(loreLine("On Fire: ", "✓"));
        }
        if (baby) {
            lines.add(loreLine("Baby: ", "✓"));
        }
        if (ChickenGenetics.learned(dna)) {
            lines.add(loreLine("DNA: ", ChickenGenetics.notation(dna)));
            lines.add(loreLine("Type: ",
                    ChickenGenetics.displayName(ChickenGenetics.typing(dna)) + " Chicken"));
        }
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    private static Component loreLine(String label, String value) {
        return Component.empty()
                .append(Component.literal(label).setStyle(visibleStyle(GRAY)))
                .append(Component.literal(value).setStyle(visibleStyle(YELLOW)));
    }

    private static Style visibleStyle(int rgb) {
        return Style.EMPTY.withItalic(false).withColor(TextColor.fromRgb(rgb));
    }
}

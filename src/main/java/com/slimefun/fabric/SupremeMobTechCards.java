package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.item.Gadgets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.golem.AbstractGolem;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * Supreme MobTech capture and resource-card generation.
 *
 * <p>Upstream references: {@code MobCollectorTools}, {@code MobTechCollector},
 * {@code TechGenerator}, {@code SetupSimpleCard}, and {@code SetupAdvancedCard}.
 * The machine methods operate on the standard electric-machine {@code in/out}
 * state so they can be called from the shared electric tick when wired by the
 * integrator. Card inputs are catalysts and are never consumed.
 *
 * <p>Required integrator wiring: dispatch these ids to {@link #tickMachine}
 * before the generic electric class handlers; use {@link #generatorEnergyUse}
 * for TechGenerator power draw; route right-clicks to {@link SupremeMobTechMenu};
 * and treat {@link SupremeGearAbilities#protectsAgainstRadiation} as full
 * radiation protection in the shared radiation task.
 */
public final class SupremeMobTechCards implements ModInitializer {

    public static final String COLLECTOR_I = "MOB_TECH_COLLECTOR_MACHINE";
    public static final String COLLECTOR_II = "SUPREME_MOB_TECH_COLLECTOR_MACHINE_II";
    public static final String COLLECTOR_III = "SUPREME_MOB_TECH_COLLECTOR_MACHINE_III";
    public static final String TECH_GENERATOR = "SUPREME_TECH_GENERATOR";
    public static final String TECH_ROBOTIC_I = "SUPREME_TECH_ROBOTIC";
    public static final String TECH_ROBOTIC_II = "SUPREME_TECH_ROBOTIC_II";
    public static final String TECH_ROBOTIC_III = "SUPREME_TECH_ROBOTIC_III";

    private static final String EMPTY_MOBTECH = "SUPREME_EMPTY_MOBTECH";
    private static final float TOOL_USE_CHARGE = 50.0f;
    /** MachineRecipe(15) is doubled by upstream to half-second machine ticks. */
    private static final int COLLECTOR_TICKS = 15 * 2;
    private static final int COLLECTOR_MAX_CONSUME_ATTEMPTS = 30;
    /** supreme.yml base-time-tech-generator: 1800 seconds. */
    private static final int GENERATOR_TICKS = 1800 * 2;
    private static final int GENERATOR_OUTPUT_AMOUNT = 64;

    private static final Map<String, String> CARD_OUTPUTS = new HashMap<>();

    static {
        // Simple cards (vanilla outputs).
        card("SUPREME_CARD_STONE", "cobblestone");
        card("SUPREME_CARD_GRANITE", "granite");
        card("SUPREME_CARD_DIORITE", "diorite");
        card("SUPREME_CARD_ANDESITE", "andesite");
        card("SUPREME_CARD_GRAVEL", "gravel");
        card("SUPREME_CARD_SAND", "sand");
        card("SUPREME_CARD_ENDSTONE", "end_stone");
        card("SUPREME_CARD_CLAY", "clay");
        card("SUPREME_CARD_SNOW", "snow_block");
        card("SUPREME_CARD_APPLE", "apple");
        card("SUPREME_CARD_NETHER_STAR", "nether_star");
        card("SUPREME_CARD_WITHER_ROSE", "wither_rose");
        card("SUPREME_CARD_SLIME_BALL", "slime_ball");
        card("SUPREME_CARD_INK_SAC", "ink_sac");
        card("SUPREME_CARD_GLOW_INK_SAC", "glow_ink_sac");
        card("SUPREME_CARD_HONEY_BOTTLE", "honey_bottle");
        card("SUPREME_CARD_COAL", "coal");
        card("SUPREME_CARD_IRON", "iron_ingot");
        card("SUPREME_CARD_COPPER", "copper_ingot");
        card("SUPREME_CARD_GOLD", "gold_ingot");
        card("SUPREME_CARD_QUARTZ", "quartz");
        card("SUPREME_CARD_QUARTZ_BLOCK", "quartz_block");
        card("SUPREME_CARD_LAPIS", "lapis_lazuli");
        card("SUPREME_CARD_REDSTONE", "redstone");
        card("SUPREME_CARD_DIAMOND", "diamond");
        card("SUPREME_CARD_EMERALD", "emerald");
        card("SUPREME_CARD_BLAZE_ROD", "blaze_rod");
        card("SUPREME_CARD_NETHERITE", "netherite_ingot"); // custom-bc=false upstream default
        card("SUPREME_CARD_AMETHYST", "amethyst_shard");

        // Simple cards (Slimefun dust outputs).
        sfCard("SUPREME_CARD_IRON_DUST", "IRON_DUST");
        sfCard("SUPREME_CARD_LEAD_DUST", "LEAD_DUST");
        sfCard("SUPREME_CARD_GOLD_DUST", "GOLD_DUST");
        sfCard("SUPREME_CARD_COPPER_DUST", "COPPER_DUST");
        sfCard("SUPREME_CARD_MAGNESIUM_DUST", "MAGNESIUM_DUST");
        sfCard("SUPREME_CARD_ALUMINUM_DUST", "ALUMINUM_DUST");
        sfCard("SUPREME_CARD_SILVER_DUST", "SILVER_DUST");
        sfCard("SUPREME_CARD_TIN_DUST", "TIN_DUST");
        sfCard("SUPREME_CARD_ZINC_DUST", "ZINC_DUST");

        // Advanced cards (Slimefun alloy/component outputs).
        sfCard("SUPREME_CARD_SOLDER", "SOLDER_INGOT");
        sfCard("SUPREME_CARD_BILLON", "BILLON_INGOT");
        sfCard("SUPREME_CARD_BRONZE", "BRONZE_INGOT");
        sfCard("SUPREME_CARD_BRASS", "BRASS_INGOT");
        sfCard("SUPREME_CARD_SULFATE", "SULFATE");
        sfCard("SUPREME_CARD_CARBON", "CARBON");
        sfCard("SUPREME_CARD_SILICON", "SILICON");
        sfCard("SUPREME_CARD_STEEL", "STEEL_INGOT");
        sfCard("SUPREME_CARD_NICKEL", "NICKEL_INGOT");
        sfCard("SUPREME_CARD_FERROSILICON", "FERROSILICON");
        sfCard("SUPREME_CARD_DAMASCUS", "DAMASCUS_STEEL_INGOT");
        sfCard("SUPREME_CARD_COBALT", "COBALT_INGOT");
        sfCard("SUPREME_CARD_DURALUMIN", "DURALUMIN_INGOT");
        sfCard("SUPREME_CARD_ALUMINUM_BRONZE", "ALUMINUM_BRONZE_INGOT");
        sfCard("SUPREME_CARD_ALUMINUM_BRASS", "ALUMINUM_BRASS_INGOT");
        sfCard("SUPREME_CARD_CORINTHIAN_BRONZE", "CORINTHIAN_BRONZE_INGOT");
        sfCard("SUPREME_CARD_GOLD24K", "GOLD_24K");
        sfCard("SUPREME_CARD_CARBON_PRESS", "COMPRESSED_CARBON");
        sfCard("SUPREME_CARD_HARDENED_METAL", "HARDENED_METAL_INGOT");
        sfCard("SUPREME_CARD_REDSTONE_ALLOY", "REDSTONE_ALLOY");
        sfCard("SUPREME_CARD_PLASTIC_SHEET", "PLASTIC_SHEET");
        sfCard("SUPREME_CARD_BATTERY", "BATTERY");
        sfCard("SUPREME_CARD_MAGNET", "MAGNET");
        sfCard("SUPREME_CARD_ELECTRO_MAGNET", "ELECTRO_MAGNET");
        sfCard("SUPREME_CARD_ELECTRIC_MOTOR", "ELECTRIC_MOTOR");
        sfCard("SUPREME_CARD_HEATING_COIL", "HEATING_COIL");
        sfCard("SUPREME_CARD_SYNTHETIC_SAPPHIRE", "SYNTHETIC_SAPPHIRE");
        sfCard("SUPREME_CARD_SYNTHETIC_EMERALD", "SYNTHETIC_EMERALD");
        sfCard("SUPREME_CARD_SYNTHETIC_DIAMOND", "SYNTHETIC_DIAMOND");
        sfCard("SUPREME_CARD_CARBONADO", "CARBONADO");
        sfCard("SUPREME_CARD_REINFORCED_ALLOY", "REINFORCED_ALLOY_INGOT");
    }

    private static void card(String card, String vanillaOutput) {
        CARD_OUTPUTS.put(card, "minecraft:" + vanillaOutput);
    }

    private static void sfCard(String card, String slimefunOutput) {
        CARD_OUTPUTS.put(card, "slimefun:" + slimefunOutput);
    }

    @Override
    public void onInitialize() {
        register();
    }

    private static boolean registered;

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                captureWithTool(player, level, hand, entity));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    normalizeMobTech(player.getInventory().getItem(i));
                }
            }
        });
    }

    // ------------------------------------------------------------------
    // MobCollectorTools

    /** Handheld MobTech collector: 50 J, removes the mob, drops its simple head. */
    public static InteractionResult captureWithTool(
            net.minecraft.world.entity.player.Player player, Level level,
            net.minecraft.world.InteractionHand hand, Entity entity) {
        ItemStack tool = player.getItemInHand(hand);
        String toolId = SlimefunItems.idOf(tool);
        if (!isCollectorTool(toolId) || level.isClientSide()) {
            return InteractionResult.PASS;
        }
        if (SlimefunItems.disabledFor(level.getServer(), toolId)
                || !Researches.isUnlocked(player, toolId)) {
            return InteractionResult.FAIL;
        }
        if (Gadgets.charge(tool) < TOOL_USE_CHARGE) {
            return InteractionResult.PASS; // upstream handler simply returns
        }

        String simpleId = null;
        if (entity instanceof Bee) {
            simpleId = "SUPREME_SIMPLE_BEE";
        } else if (entity instanceof AbstractGolem) {
            // MobCollectorTools intentionally checks Bukkit Golem here, broader
            // than the machine's IronGolem-only predicate.
            simpleId = "SUPREME_SIMPLE_GOLEM";
        } else if (entity instanceof Zombie) {
            simpleId = "SUPREME_SIMPLE_ZOMBIE";
        }
        if (simpleId == null || SlimefunItems.get(simpleId) == null) {
            return InteractionResult.PASS;
        }
        if (!Gadgets.removeCharge(tool, TOOL_USE_CHARGE)) {
            return InteractionResult.PASS;
        }
        ItemStack drop = SlimefunItems.stack(simpleId);
        normalizeMobTech(drop);
        // World#dropItemNaturally only randomizes the spawn position (it does
        // not add random velocity): +/-0.25 horizontally and +/-0.25 minus
        // half the item entity height vertically, then applies the default
        // ten-tick pickup delay.
        double xs = net.minecraft.util.Mth.nextDouble(level.getRandom(), -0.25, 0.25);
        double ys = net.minecraft.util.Mth.nextDouble(level.getRandom(), -0.25, 0.25)
                - net.minecraft.world.entity.EntityTypes.ITEM.getHeight() / 2.0;
        double zs = net.minecraft.util.Mth.nextDouble(level.getRandom(), -0.25, 0.25);
        ItemEntity dropped = new ItemEntity(level, entity.getX() + xs, entity.getY() + ys,
                entity.getZ() + zs, drop);
        dropped.setDefaultPickUpDelay();
        level.addFreshEntity(dropped);
        entity.discard();
        // Upstream uses Player#playSound: only the collecting player hears it.
        player.playSound(net.minecraft.sounds.SoundEvents.ANVIL_FALL, 1.0f, 1.0f);
        return InteractionResult.CONSUME;
    }

    public static boolean isCollectorTool(String id) {
        return "SUPREME_MOB_COLLECTOR_TOOL_I".equals(id)
                || "SUPREME_MOB_COLLECTOR_TOOL_II".equals(id)
                || "SUPREME_MOB_COLLECTOR_TOOL_III".equals(id);
    }

    // ------------------------------------------------------------------
    // Machine-special entry point used by the electric-machine integration.

    /** True for every MobTech machine implemented by this slice. */
    public static boolean isSupremeMachine(String id) {
        return TECH_GENERATOR.equals(id)
                || COLLECTOR_I.equals(id) || COLLECTOR_II.equals(id) || COLLECTOR_III.equals(id)
                || TECH_ROBOTIC_I.equals(id) || TECH_ROBOTIC_II.equals(id) || TECH_ROBOTIC_III.equals(id);
    }


    /** Power draw for integration; only TechGenerator is modifier-dependent. */
    public static int energyUse(String id, CompoundTag state, int baseConsumption) {
        return TECH_GENERATOR.equals(id) ? generatorEnergyUse(state, baseConsumption) : baseConsumption;
    }

    /** Returns true while work is being done and this machine tick should draw power. */
    public static boolean tickMachine(ServerLevel level, String pos, String id, CompoundTag state) {
        if (TECH_GENERATOR.equals(id)) {
            return tickTechGenerator(state);
        }
        if (COLLECTOR_I.equals(id) || COLLECTOR_II.equals(id) || COLLECTOR_III.equals(id)) {
            return tickCollector(level, pos, id, state);
        }
        if (TECH_ROBOTIC_I.equals(id) || TECH_ROBOTIC_II.equals(id) || TECH_ROBOTIC_III.equals(id)) {
            return tickTechRobotic(id, state);
        }
        return false;
    }

    // ------------------------------------------------------------------
    // MobTechCollector machines

    /**
     * MobTechCollector: Empty MobTech + matching nearby mob, 15 seconds.
     *
     * <p>This machine inherits Supreme's final GenericMachine behavior rather
     * than the simpler custom Tickers used by TechRobotic/TechGenerator. Its
     * overridden findNextRecipe consumes one capsule while starting, then the
     * generic powered start tick tries to consume the recipe input again. If
     * that second capsule is absent, upstream consumes power while retrying for
     * up to machine-max-attempt-consumed (30 by default) and then aborts. The
     * first capsule is not reverted because it was consumed before the generic
     * consumed-items map was populated. Completion is also a powered tick and
     * is retried while the output is full. These are observable upstream
     * semantics, so they are preserved here.
     */
    public static boolean tickCollector(ServerLevel level, String pos, String id, CompoundTag state) {
        String active = state.getStringOr("supreme_collect_type", "");
        if (active.isEmpty()) {
            int inputSlot = findInput(state, EMPTY_MOBTECH);
            if (inputSlot < 0) {
                return false;
            }
            Entity victim = findCollectible(level, Electric.blockPos(pos), collectorRange(id));
            if (victim == null) {
                return false;
            }
            String outputId = simpleIdFor(victim);
            ItemStack output = SlimefunItems.stack(outputId);
            normalizeMobTech(output);
            // Upstream checks output fit before consuming the first capsule or mob.
            if (output.isEmpty() || !canPushOutput(state, output, 36)) {
                return false;
            }
            ItemStack input = input(state, inputSlot);
            input.shrink(1);
            input(state, inputSlot, input);
            removeMatchingMobs(level, Electric.blockPos(pos), collectorRange(id), victim);
            state.putString("supreme_collect_type", outputId);
            state.putInt("supreme_collect_progress", COLLECTOR_TICKS);
            state.putBoolean("supreme_collect_input_started", false);
            state.putInt("supreme_collect_attempts", 0);
            return false; // the unpowered setup tick only creates the GenericMachine operation
        }

        int remaining = state.getIntOr("supreme_collect_progress", COLLECTOR_TICKS);
        ItemStack output = SlimefunItems.stack(active);
        if (remaining <= 0) {
            // GenericMachine removes energy before endProcessTicks. A full
            // output therefore consumes powered ticks until space appears.
            if (!output.isEmpty() && canPushOutput(state, output, 36)) {
                pushOutput(state, output, 36);
                state.remove("supreme_collect_type");
                state.remove("supreme_collect_input_started");
                state.remove("supreme_collect_attempts");
                state.putInt("supreme_collect_progress", 0);
                state.putInt("progress", 0);
            }
            return true;
        }

        if (remaining == COLLECTOR_TICKS
                && !state.getBooleanOr("supreme_collect_input_started", false)) {
            int inputSlot = findInput(state, EMPTY_MOBTECH);
            if (inputSlot >= 0) {
                ItemStack input = input(state, inputSlot);
                input.shrink(1);
                input(state, inputSlot, input);
                state.putBoolean("supreme_collect_input_started", true);
                state.putInt("supreme_collect_attempts", 0);
            } else {
                int attempts = state.getIntOr("supreme_collect_attempts", 0) + 1;
                state.putInt("supreme_collect_attempts", attempts);
                if (attempts >= COLLECTOR_MAX_CONSUME_ATTEMPTS) {
                    // Upstream aborts the operation after the thirtieth powered
                    // retry. The capsule consumed by findNextRecipe is lost.
                    state.remove("supreme_collect_type");
                    state.remove("supreme_collect_input_started");
                    state.remove("supreme_collect_attempts");
                    state.putInt("supreme_collect_progress", 0);
                    state.putInt("progress", 0);
                }
                return true;
            }
        }

        remaining = Math.max(0, remaining - 1);
        state.putInt("supreme_collect_progress", remaining);
        state.putInt("progress", COLLECTOR_TICKS - remaining);
        state.putInt("progress_max", COLLECTOR_TICKS);
        return true;
    }

    public static int collectorRange(String id) {
        return COLLECTOR_III.equals(id) ? 9 : COLLECTOR_II.equals(id) ? 6 : 3;
    }

    private static Entity findCollectible(ServerLevel level, BlockPos center, int range) {
        List<Entity> entities = level.getEntities((Entity) null, collectorScanBox(center, range),
                e -> e instanceof Bee || e instanceof IronGolem || e instanceof Zombie);
        return entities.isEmpty() ? null : entities.get(0);
    }

    /**
     * Bukkit World#getNearbyEntities centers the box on Block#getLocation.
     * That location is the block's integer north-west-bottom corner rather
     * than the center of the block volume, so upstream's scan is deliberately
     * asymmetric: [pos - range, pos + range] on every axis.
     */
    private static AABB collectorScanBox(BlockPos center, int range) {
        return new AABB(center.getX() - range, center.getY() - range, center.getZ() - range,
                center.getX() + range, center.getY() + range, center.getZ() + range);
    }

    /**
     * Upstream's entity predicate removes every matching mob found by the scan,
     * not merely the first one. Preserve that observable behavior exactly.
     */
    private static void removeMatchingMobs(ServerLevel level, BlockPos center, int range, Entity first) {
        AABB box = collectorScanBox(center, range);
        java.util.function.Predicate<Entity> family;
        if (first instanceof Bee) {
            family = e -> e instanceof Bee;
        } else if (first instanceof IronGolem) {
            family = e -> e instanceof IronGolem;
        } else {
            family = e -> e instanceof Zombie;
        }
        for (Entity entity : level.getEntities((Entity) null, box, family)) {
            entity.discard();
        }
    }

    private static String simpleIdFor(Entity entity) {
        if (entity instanceof Bee) {
            return "SUPREME_SIMPLE_BEE";
        }
        if (entity instanceof IronGolem) {
            return "SUPREME_SIMPLE_GOLEM";
        }
        return "SUPREME_SIMPLE_ZOMBIE";
    }

    // ------------------------------------------------------------------
    // TechRobotic machines

    /**
     * TechRobotic consumes 64/32/16 same-tier robotic MobTech and produces one
     * item of the next tier after 60 seconds. The port stores the tier in the
     * visible custom name/lore (with metadata only as a machine convenience);
     * unsuffixed extracted-pack heads represent tier I.
     */
    public static boolean tickTechRobotic(String machineId, CompoundTag state) {
        CompoundTag encodedOutput = state.getCompoundOrEmpty("supreme_robotic_output");
        if (encodedOutput.isEmpty()) {
            ItemStack input = input(state, 0);
            MobTechInfo tech = mobTechInfo(input);
            if (tech == null || !isRobotic(tech.type()) || tech.tier() < 1 || tech.tier() >= 9) {
                return false;
            }
            int required = roboticAmount(machineId);
            if (input.getCount() < required) {
                return false;
            }
            ItemStack output = buildTieredMobTech(input, tech, tech.tier() + 1);
            input.shrink(required);
            input(state, 0, input);
            state.put("supreme_robotic_output", Electric.encodeStack(output));
            state.putInt("supreme_robotic_progress", 60 * 2);
            return false; // setup tick, matching upstream
        }

        int remaining = state.getIntOr("supreme_robotic_progress", 60 * 2);
        if (remaining <= 0) {
            // Completion is a separate unpowered tick upstream. pushItem is
            // unconditional at that point; unfitting overflow is not preserved.
            pushOutput(state, Electric.decodeStack(encodedOutput), 1);
            state.remove("supreme_robotic_output");
            state.putInt("supreme_robotic_progress", 0);
            state.putInt("progress", 0);
            return false;
        }
        remaining = Math.max(0, remaining - 1);
        state.putInt("supreme_robotic_progress", remaining);
        state.putInt("progress", 120 - remaining);
        state.putInt("progress_max", 120);
        return true;
    }

    public static int roboticAmount(String machineId) {
        return TECH_ROBOTIC_III.equals(machineId) ? 16
                : TECH_ROBOTIC_II.equals(machineId) ? 32 : 64;
    }

    private static boolean isRobotic(MobTechType type) {
        return type == MobTechType.ROBOTIC_ACCELERATION
                || type == MobTechType.ROBOTIC_CLONING
                || type == MobTechType.ROBOTIC_EFFICIENCY;
    }

    /** Item-aware MobTech inspection. Visible tier suffix wins over id defaults. */
    public static MobTechInfo mobTechInfo(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        MobTechInfo base = mobTechInfo(SlimefunItems.idOf(stack));
        if (base == null) {
            return null;
        }
        int visibleTier = visibleTier(stack);
        if (visibleTier >= 0) {
            return new MobTechInfo(base.type(), visibleTier);
        }
        return base;
    }

    private static int visibleTier(ItemStack stack) {
        String name = stack.getHoverName().getString();
        for (int tier = 9; tier >= 1; tier--) {
            if (name.endsWith(" " + roman(tier))) {
                return tier;
            }
        }
        return -1;
    }

    /** Builds an upgraded MobTech whose tier is visible in name and explanatory lore. */
    public static ItemStack buildTieredMobTech(ItemStack input, MobTechInfo info, int newTier) {
        ItemStack out = input.copy();
        out.setCount(1);
        String baseName = out.getHoverName().getString();
        for (int tier = 9; tier >= 1; tier--) {
            String suffix = " " + roman(tier);
            if (baseName.endsWith(suffix)) {
                baseName = baseName.substring(0, baseName.length() - suffix.length());
                break;
            }
        }
        out.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal(baseName + " " + roman(newTier))
                        .setStyle(net.minecraft.network.chat.Style.EMPTY
                                .withColor(tierColor(newTier)).withItalic(false)));

        out.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(upstreamLore(info.type(), newTier)));

        var data = out.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        data.putInt("mob_tech_tier", newTier);
        data.putString("mob_tech_type", info.type().name());
        out.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(data));
        return out;
    }

    private static String roman(int tier) {
        return switch (tier) {
            case 1 -> "I"; case 2 -> "II"; case 3 -> "III"; case 4 -> "IV";
            case 5 -> "V"; case 6 -> "VI"; case 7 -> "VII"; case 8 -> "VIII";
            case 9 -> "IX"; default -> "";
        };
    }

    private static net.minecraft.ChatFormatting tierColor(int tier) {
        return switch (tier) {
            case 1 -> net.minecraft.ChatFormatting.GRAY;
            case 2 -> net.minecraft.ChatFormatting.DARK_GREEN;
            case 3 -> net.minecraft.ChatFormatting.GREEN;
            case 4 -> net.minecraft.ChatFormatting.DARK_BLUE;
            case 5 -> net.minecraft.ChatFormatting.BLUE;
            case 6 -> net.minecraft.ChatFormatting.GOLD;
            case 7 -> net.minecraft.ChatFormatting.YELLOW;
            case 8 -> net.minecraft.ChatFormatting.DARK_RED;
            case 9 -> net.minecraft.ChatFormatting.DARK_PURPLE;
            default -> net.minecraft.ChatFormatting.DARK_GRAY;
        };
    }

    /**
     * Applies the intrinsic upstream MobTech display name and lore. Tiered
     * upstream ids are flattened in this pack, so the tier remains authoritative
     * in the visible custom name while these lore lines mirror
     * ItemUtil.buildItemFromMobTechDTO exactly, including blank lore rows and
     * section colors.
     */
    public static void normalizeMobTech(ItemStack stack) {
        MobTechInfo info = mobTechInfo(stack);
        if (info == null) {
            return;
        }
        int tier = info.tier();
        String baseName = stack.getHoverName().getString();
        for (int t = 9; t >= 1; t--) {
            String suffix = " " + roman(t);
            if (baseName.endsWith(suffix)) {
                baseName = baseName.substring(0, baseName.length() - suffix.length());
                break;
            }
        }
        String expectedName = info.type() == MobTechType.SIMPLE
                ? baseName : baseName + " " + roman(tier);
        net.minecraft.ChatFormatting nameColor = info.type() == MobTechType.SIMPLE
                ? net.minecraft.ChatFormatting.DARK_GRAY : tierColor(tier);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal(expectedName)
                        .setStyle(net.minecraft.network.chat.Style.EMPTY
                                .withColor(nameColor).withItalic(false)));
        stack.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(upstreamLore(info.type(), tier)));
    }

    private static java.util.List<net.minecraft.network.chat.Component> upstreamLore(
            MobTechType type, int tier) {
        java.util.List<net.minecraft.network.chat.Component> lines = new java.util.ArrayList<>();
        lines.add(lorePart("", net.minecraft.ChatFormatting.GRAY));
        lines.add(loreLine(
                lorePart("☢", net.minecraft.ChatFormatting.GREEN),
                lorePart(" Radiation level: ", net.minecraft.ChatFormatting.GRAY),
                lorePart(radioactivityName(type), radioactivityColor(type))));
        lines.add(typeLore(type, tier));
        lines.add(amountLore(type, tier));
        lines.add(lorePart("", net.minecraft.ChatFormatting.GRAY));
        lines.add(lorePart("Supreme Component", net.minecraft.ChatFormatting.DARK_AQUA));
        return lines;
    }

    private static net.minecraft.network.chat.Component lorePart(
            String text, net.minecraft.ChatFormatting color) {
        return net.minecraft.network.chat.Component.literal(text)
                .setStyle(net.minecraft.network.chat.Style.EMPTY.withColor(color).withItalic(false));
    }

    private static net.minecraft.network.chat.Component loreLine(
            net.minecraft.network.chat.Component... parts) {
        var line = net.minecraft.network.chat.Component.empty();
        for (var part : parts) {
            line.append(part);
        }
        return line;
    }

    private static String radioactivityName(MobTechType type) {
        return switch (type) {
            case MUTATION_INTELLIGENCE, MUTATION_BERSERK, MUTATION_LUCK -> "VERY DEADLY";
            case ROBOTIC_CLONING, ROBOTIC_ACCELERATION, ROBOTIC_EFFICIENCY -> "HIGH";
            default -> "LOW";
        };
    }

    private static net.minecraft.ChatFormatting radioactivityColor(MobTechType type) {
        return switch (type) {
            case MUTATION_INTELLIGENCE, MUTATION_BERSERK, MUTATION_LUCK ->
                    net.minecraft.ChatFormatting.DARK_RED;
            case ROBOTIC_CLONING, ROBOTIC_ACCELERATION, ROBOTIC_EFFICIENCY ->
                    net.minecraft.ChatFormatting.GOLD;
            default -> net.minecraft.ChatFormatting.YELLOW;
        };
    }

    private static net.minecraft.network.chat.Component typeLore(MobTechType type, int tier) {
        String tierString = String.valueOf(tier + 1);
        return switch (type) {
            case MUTATION_BERSERK, ROBOTIC_ACCELERATION -> loreLine(
                    lorePart(tierString + "x ", net.minecraft.ChatFormatting.GREEN),
                    lorePart("increase speed ", net.minecraft.ChatFormatting.GRAY),
                    lorePart(tierString + "0%", net.minecraft.ChatFormatting.RED),
                    lorePart(" increase energy", net.minecraft.ChatFormatting.GRAY));
            case MUTATION_LUCK, ROBOTIC_CLONING -> loreLine(
                    lorePart("+" + (tier >= 9 ? 4 : tier >= 6 ? 3 : tier >= 4 ? 2 : 1)
                            + " stack", net.minecraft.ChatFormatting.GREEN),
                    lorePart(" clone", net.minecraft.ChatFormatting.GRAY));
            case MUTATION_INTELLIGENCE, ROBOTIC_EFFICIENCY -> loreLine(
                    lorePart(tierString + "0% ", net.minecraft.ChatFormatting.GREEN),
                    lorePart(" decrease energy", net.minecraft.ChatFormatting.GRAY));
            default -> lorePart("Increases processing speed", net.minecraft.ChatFormatting.GRAY);
        };
    }

    private static net.minecraft.network.chat.Component amountLore(MobTechType type, int tier) {
        String value = switch (type) {
            case MUTATION_BERSERK, ROBOTIC_ACCELERATION, MUTATION_INTELLIGENCE, ROBOTIC_EFFICIENCY ->
                    "(" + (tier + 1) + " * amount stack * 0.15625)";
            case MUTATION_LUCK, ROBOTIC_CLONING -> "(64x per stack)";
            default -> "(amount stack * 0.15625)";
        };
        return loreLine(
                lorePart("Value process ", net.minecraft.ChatFormatting.GRAY),
                lorePart(value, net.minecraft.ChatFormatting.YELLOW));
    }

    // ------------------------------------------------------------------
    // TechGenerator

    /** TechGenerator tick. Catalyst cards remain in input slot zero. */
    public static boolean tickTechGenerator(CompoundTag state) {
        String active = state.getStringOr("supreme_card_output", "");
        if (active.isEmpty()) {
            String card = SlimefunItems.idOf(input(state, 0));
            String output = CARD_OUTPUTS.get(card);
            if (output == null) {
                return false;
            }
            state.putString("supreme_card_output", output);
            state.putInt("supreme_card_progress", GENERATOR_TICKS);
            return false;
        }

        int remaining = state.getIntOr("supreme_card_progress", GENERATOR_TICKS);
        if (remaining <= 0) {
            // Completion is a separate unpowered tick upstream. Notably this
            // happens before revalidating the catalyst card.
            produceGeneratorOutput(state, active);
            state.remove("supreme_card_output");
            state.putInt("supreme_card_progress", 0);
            state.putInt("progress", 0);
            return false;
        }

        String card = SlimefunItems.idOf(input(state, 0));
        if (!active.equals(CARD_OUTPUTS.get(card))) {
            // Removing/swapping the card aborts the process upstream.
            state.remove("supreme_card_output");
            state.putInt("supreme_card_progress", 0);
            state.putInt("progress", 0);
            return false;
        }

        int step = 1; // speed 1
        for (int slot = 1; slot <= 4; slot++) {
            ItemStack stack = input(state, slot);
            MobTechInfo tech = mobTechInfo(stack);
            if (tech == null) {
                continue;
            }
            int roundedAmount = Math.round(stack.getCount() * 0.015625f);
            if (tech.type() == MobTechType.ROBOTIC_ACCELERATION
                    || tech.type() == MobTechType.MUTATION_BERSERK) {
                step += (tech.tier() + 1) * roundedAmount;
            } else {
                step += roundedAmount;
            }
        }
        remaining = Math.max(0, remaining - step);
        state.putInt("supreme_card_progress", remaining);
        state.putInt("progress", GENERATOR_TICKS - remaining);
        state.putInt("progress_max", GENERATOR_TICKS);
        return true;
    }

    /** Exact upstream energy adjustment, exposed for the energy integration. */
    public static int generatorEnergyUse(CompoundTag state, int baseConsumption) {
        int consumption = baseConsumption;
        for (int slot = 1; slot <= 4; slot++) {
            ItemStack stack = input(state, slot);
            MobTechInfo tech = mobTechInfo(stack);
            if (tech == null) {
                continue;
            }
            float percent = (tech.tier() + 1) * stack.getCount() * 0.15625f;
            int adjust = Math.round(consumption / 100.0f * percent);
            if (tech.type() == MobTechType.ROBOTIC_EFFICIENCY
                    || tech.type() == MobTechType.MUTATION_INTELLIGENCE) {
                consumption -= adjust;
            } else if (tech.type() == MobTechType.ROBOTIC_ACCELERATION
                    || tech.type() == MobTechType.MUTATION_BERSERK) {
                consumption += adjust;
            }
        }
        return Math.max(consumption, 1);
    }

    private static void produceGeneratorOutput(CompoundTag state, String outputId) {
        ItemStack prototype = outputStack(outputId, GENERATOR_OUTPUT_AMOUNT);
        if (prototype.isEmpty()) {
            return;
        }
        pushOutput(state, prototype.copy());

        // Cloning/luck MobTech emits one additional variable-size stack, plus
        // further copies at tiers IV/VI/IX (upstream tier numbers 4/6/9).
        for (int slot = 1; slot <= 4; slot++) {
            ItemStack input = input(state, slot);
            MobTechInfo tech = mobTechInfo(input);
            if (tech == null || (tech.type() != MobTechType.ROBOTIC_CLONING
                    && tech.type() != MobTechType.MUTATION_LUCK)) {
                continue;
            }
            int amount = Math.min(input.getCount() * tech.tier(), GENERATOR_OUTPUT_AMOUNT);
            ItemStack bonus = outputStack(outputId, amount);
            pushOutput(state, bonus);
            if (tech.tier() >= 4) {
                pushOutput(state, bonus.copy());
            }
            if (tech.tier() >= 6) {
                pushOutput(state, bonus.copy());
            }
            if (tech.tier() >= 9) {
                pushOutput(state, bonus.copy());
            }
        }
    }

    public static ItemStack outputForCard(String cardId, int amount) {
        String output = CARD_OUTPUTS.get(cardId);
        return output == null ? ItemStack.EMPTY : outputStack(output, amount);
    }

    private static ItemStack outputStack(String encoded, int amount) {
        if (encoded.startsWith("slimefun:")) {
            String id = encoded.substring("slimefun:".length());
            return SlimefunItems.get(id) == null ? ItemStack.EMPTY : SlimefunItems.stack(id, amount);
        }
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(encoded));
        return item == null ? ItemStack.EMPTY : new ItemStack(item, amount);
    }

    // ------------------------------------------------------------------
    // MobTech id interpretation. Upstream registers tiers as _0 and _I..._IX;
    // the current extracted pack's unsuffixed heads are accepted as tier 0
    // (simple) / tier I (advanced) compatibility forms.

    public enum MobTechType {
        SIMPLE, ROBOTIC_EFFICIENCY, ROBOTIC_CLONING, ROBOTIC_ACCELERATION,
        MUTATION_INTELLIGENCE, MUTATION_LUCK, MUTATION_BERSERK
    }

    public record MobTechInfo(MobTechType type, int tier) {}

    public static MobTechInfo mobTechInfo(String id) {
        if (id == null || !id.startsWith("SUPREME_")) {
            return null;
        }
        MobTechType type = null;
        String rest = null;
        for (var entry : List.of(
                Map.entry("ACCELERATION", MobTechType.ROBOTIC_ACCELERATION),
                Map.entry("EFFICIENCY", MobTechType.ROBOTIC_EFFICIENCY),
                Map.entry("CLONING", MobTechType.ROBOTIC_CLONING),
                Map.entry("BERSERK", MobTechType.MUTATION_BERSERK),
                Map.entry("INTELLIGENCE", MobTechType.MUTATION_INTELLIGENCE),
                Map.entry("LUCK", MobTechType.MUTATION_LUCK),
                Map.entry("LOCK", MobTechType.MUTATION_LUCK), // upstream Lucky Golem typo
                Map.entry("SIMPLE", MobTechType.SIMPLE))) {
            if (id.startsWith("SUPREME_" + entry.getKey() + "_")) {
                type = entry.getValue();
                rest = id.substring(("SUPREME_" + entry.getKey() + "_").length());
                break;
            }
        }
        if (type == null || rest == null) {
            return null;
        }
        int tier = type == MobTechType.SIMPLE ? 0 : 1;
        int last = rest.lastIndexOf('_');
        if (last >= 0) {
            String suffix = rest.substring(last + 1);
            Integer parsed = parseTier(suffix);
            if (parsed != null) {
                tier = parsed;
            }
        }
        return new MobTechInfo(type, tier);
    }

    private static Integer parseTier(String suffix) {
        return switch (suffix) {
            case "0" -> 0;
            case "I" -> 1;
            case "II" -> 2;
            case "III" -> 3;
            case "IV" -> 4;
            case "V" -> 5;
            case "VI" -> 6;
            case "VII" -> 7;
            case "VIII" -> 8;
            case "IX" -> 9;
            default -> null;
        };
    }

    // ------------------------------------------------------------------
    // machineState inventory helpers (same encoding as Electric)

    private static int findInput(CompoundTag state, String sfId) {
        ListTag inv = state.getListOrEmpty("in");
        for (int i = 0; i < inv.size(); i++) {
            if (sfId.equals(SlimefunItems.idOf(Electric.decodeStack(inv.getCompoundOrEmpty(i))))) {
                return i;
            }
        }
        return -1;
    }

    public static ItemStack input(CompoundTag state, int slot) {
        ListTag inv = state.getListOrEmpty("in");
        return slot >= 0 && slot < inv.size()
                ? Electric.decodeStack(inv.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    public static void input(CompoundTag state, int slot, ItemStack stack) {
        ListTag inv = state.getListOrEmpty("in");
        while (inv.size() <= slot) {
            inv.add(new CompoundTag());
        }
        inv.set(slot, Electric.encodeStack(stack));
        state.put("in", inv);
    }

    /** TechGenerator has ten output positions upstream; callers pass the exact
     *  collector (36) or robotic (1) output count where they differ. */
    private static boolean pushOutput(CompoundTag state, ItemStack stack) {
        return pushOutput(state, stack, 10);
    }

    /**
     * DirtyChestMenu.pushItem semantics: scan output positions in order, top
     * up matching partial stacks as far as possible, and place the remaining
     * amount in the first empty position. Callers upstream ignore the returned
     * overflow, so a partially inserted remainder is lost when every position
     * fills; preserving that partial insertion is important for TechGenerator.
     */
    private static boolean pushOutput(CompoundTag state, ItemStack stack, int slots) {
        if (stack.isEmpty()) {
            return false;
        }
        ListTag out = state.getListOrEmpty("out");
        int remaining = stack.getCount();
        for (int i = 0; i < slots && remaining > 0; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            while (out.size() <= i) {
                out.add(new CompoundTag());
            }
            if (cur.isEmpty()) {
                ItemStack inserted = stack.copy();
                inserted.setCount(remaining);
                out.set(i, Electric.encodeStack(inserted));
                state.put("out", out);
                return true;
            }
            if (ItemStack.isSameItemSameComponents(cur, stack) && cur.getCount() < cur.getMaxStackSize()) {
                int moved = Math.min(remaining, cur.getMaxStackSize() - cur.getCount());
                cur.grow(moved);
                remaining -= moved;
                out.set(i, Electric.encodeStack(cur));
                state.put("out", out);
            }
        }
        return remaining <= 0;
    }

    private static boolean canPushOutput(CompoundTag state, ItemStack stack, int slots) {
        if (stack.isEmpty()) {
            return false;
        }
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < slots; i++) {
            ItemStack cur = i < out.size() ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty() || (ItemStack.isSameItemSameComponents(cur, stack)
                    && cur.getCount() + stack.getCount() <= cur.getMaxStackSize())) {
                return true;
            }
        }
        return false;
    }

    /** Test/integration helper: expose an output slot from machine state. */
    public static ItemStack output(CompoundTag state, int slot) {
        ListTag out = state.getListOrEmpty("out");
        return slot >= 0 && slot < out.size()
                ? Electric.decodeStack(out.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }
}

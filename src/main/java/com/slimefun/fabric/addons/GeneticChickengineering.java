package com.slimefun.fabric.addons;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.slimefun.fabric.Addons;
import com.slimefun.fabric.Researches;
import com.slimefun.fabric.SlimefunData;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.api.SlimefunAddon;
import com.slimefun.fabric.api.SlimefunAddonRegistry;
import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.MachineMenu;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.chicken.ChickenSoundVariants;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.slf4j.LoggerFactory;

/**
 * GeneticChickengineering mechanics, checked against SlimeTraditionalTranslation's
 * preservation of the original source at 9ae9307.
 *
 * <p>Machines use the port's vanilla-compatible machine inventory rather than
 * invented click-to-load storage: the sequencer learns unseen DNA in 30 s,
 * the private coop keeps two adult parents and produces a baby every 60 s,
 * excitation chambers keep their chicken and emit its typing's resource at the
 * upstream DNA-dependent rate divided by machine speed, and the restoration
 * chamber consumes seeds to heal 0.25 health per seed at the default 2 s rate.
 * Work is paid for by the shared EnergyNet consumer tick.
 */
public final class GeneticChickengineering implements SlimefunAddon {

    private static final String CHICKEN_NET = "GCE_CHICKEN_NET";
    private static final String SEQUENCER = "GCE_GENETIC_SEQUENCER";
    private static final String PRIVATE_COOP = "GCE_PRIVATE_COOP";
    private static final String EXCITATION_CHAMBER = "GCE_EXCITATION_CHAMBER";
    private static final String EXCITATION_CHAMBER_2 = "GCE_EXCITATION_CHAMBER_2";
    private static final String EXCITATION_CHAMBER_3 = "GCE_EXCITATION_CHAMBER_3";
    private static final String RESTORATION_CHAMBER = "GCE_RESTORATION_CHAMBER";
    private static final String GROWTH_CHAMBER = "GCE_GROWTH_CHAMBER";

    private static final Set<String> MACHINE_IDS = Set.of(
            SEQUENCER, PRIVATE_COOP, EXCITATION_CHAMBER,
            EXCITATION_CHAMBER_2, EXCITATION_CHAMBER_3, RESTORATION_CHAMBER, GROWTH_CHAMBER);

    private static final String WATER_EGG = "GCE_WATER_EGG";
    private static final String LAVA_EGG = "GCE_LAVA_EGG";

    public record Settings(int mutationRate, int maxMutation, int resourceFailRate, int resourceBaseTime,
            boolean displayResourceInName, boolean enablePain, double painChance, boolean painKills,
            int healRate, boolean allowNetherWater) {
        public Settings {
            mutationRate = Math.clamp(mutationRate, 1, 100);
            maxMutation = Math.clamp(maxMutation, 1, 6);
            resourceFailRate = Math.clamp(resourceFailRate, 0, 100);
            resourceBaseTime = Math.clamp(resourceBaseTime, 14, 100);
            painChance = Double.isNaN(painChance) ? 2.0 : Math.clamp(painChance, 0.0, 100.0);
            healRate = Math.clamp(healRate, 1, 120);
        }
    }

    private static final Settings DEFAULT_SETTINGS = new Settings(30, 2, 0, 14, true, false, 2.0, false, 2, false);
    private static Settings configuredSettings = DEFAULT_SETTINGS;
    private static volatile Settings settings = DEFAULT_SETTINGS;

    public static Settings settings() {
        return settings;
    }

    public static void setSettings(Settings override) {
        settings = Objects.requireNonNull(override);
    }

    public static void resetSettings() {
        settings = configuredSettings;
    }

    private static Settings loadSettings() {
        var path = FabricLoader.getInstance().getConfigDir().resolve("slimefun-gce.json");
        if (!Files.exists(path)) {
            return DEFAULT_SETTINGS;
        }
        try (var reader = Files.newBufferedReader(path)) {
            JsonObject values = JsonParser.parseReader(reader).getAsJsonObject();
            Settings d = DEFAULT_SETTINGS;
            return new Settings(
                    values.has("mutation-rate") ? values.get("mutation-rate").getAsInt() : d.mutationRate(),
                    values.has("max-mutation") ? values.get("max-mutation").getAsInt() : d.maxMutation(),
                    values.has("resource-fail-rate") ? values.get("resource-fail-rate").getAsInt() : d.resourceFailRate(),
                    values.has("resource-base-time") ? values.get("resource-base-time").getAsInt() : d.resourceBaseTime(),
                    values.has("display-resource-in-name") ? values.get("display-resource-in-name").getAsBoolean() : d.displayResourceInName(),
                    values.has("enable-pain") ? values.get("enable-pain").getAsBoolean() : d.enablePain(),
                    values.has("pain-chance") ? values.get("pain-chance").getAsDouble() : d.painChance(),
                    values.has("pain-kills") ? values.get("pain-kills").getAsBoolean() : d.painKills(),
                    values.has("heal-rate") ? values.get("heal-rate").getAsInt() : d.healRate(),
                    values.has("allow-nether-water") ? values.get("allow-nether-water").getAsBoolean() : d.allowNetherWater());
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger(GeneticChickengineering.class)
                    .warn("Could not load {}; using GeneticChickengineering defaults", path, e);
            return DEFAULT_SETTINGS;
        }
    }

    private static final Map<Integer, Ingredient> PRODUCTS = new HashMap<>();
    private static final Map<String, Integer> TYPE_BY_CHICKEN_ID = new HashMap<>();

    private record Operation(String kind, int totalTicks, ItemStack output,
            Map<Integer, Integer> consume, ItemStack icon) {
        Operation(String kind, int totalTicks, ItemStack output, Map<Integer, Integer> consume) {
            this(kind, totalTicks, output, consume, ItemStack.EMPTY);
        }
    }

    @Override
    public void onSlimefunRegister(SlimefunAddonRegistry registry) {
        configuredSettings = loadSettings();
        resetSettings();
        loadProducts();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) ->
                dispatcher.register(Commands.literal("gce")
                        .requires(source -> Addons.isEnabled("geneticchickengineering"))
                        .then(Commands.literal("calculatechance")
                                .then(dnaArgument("parent1").then(dnaArgument("parent2").then(dnaArgument("child")
                                        .executes(ctx -> calculateChanceCommand(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "parent1"),
                                                StringArgumentType.getString(ctx, "parent2"),
                                                StringArgumentType.getString(ctx, "child")))))))
                        .then(Commands.literal("makechicken")
                                .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                                .then(dnaArgument("dna").executes(ctx -> makeChicken(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "dna")))))));
        UseEntityCallback.EVENT.register(GeneticChickengineering::captureChicken);
        UseBlockCallback.EVENT.register(GeneticChickengineering::useOnBlock);
        // Upstream ResourceEgg cancels every right-click; the spawn egg base
        // would otherwise spawn its mob when used on a fluid.
        UseItemCallback.EVENT.register((player, level, hand) -> {
            String id = SlimefunItems.idOf(player.getItemInHand(hand));
            return !level.isClientSide() && (WATER_EGG.equals(id) || LAVA_EGG.equals(id))
                    ? InteractionResult.FAIL : InteractionResult.PASS;
        });
    }

    private static final List<String> DNA_NOTATIONS = dnaNotations();

    private static List<String> dnaNotations() {
        List<String> notations = new ArrayList<>();
        for (int n = 728; n >= 0; n--) {
            int remaining = n;
            char[] state = "0000001".toCharArray();
            for (int locus = 5; locus >= 0; locus--) {
                state[locus] = "013".charAt(remaining % 3);
                remaining /= 3;
            }
            notations.add(ChickenGenetics.notation(new String(state)));
        }
        return List.copyOf(notations);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> dnaArgument(String name) {
        return Commands.argument(name, StringArgumentType.word()).suggests((ctx, builder) -> {
            for (String notation : DNA_NOTATIONS) {
                if (notation.startsWith(builder.getRemaining())) {
                    builder.suggest(notation);
                }
            }
            return builder.buildFuture();
        });
    }

    public static double calculateChance(String parent1, String parent2, String child) {
        String first = ChickenGenetics.stateFromNotation(parent1, true);
        String second = ChickenGenetics.stateFromNotation(parent2, true);
        String target = ChickenGenetics.stateFromNotation(child, true);
        return first == null || second == null || target == null ? -1
                : ChickenGenetics.offspringChance(first, second, target);
    }

    private static int calculateChanceCommand(CommandSourceStack source, String parent1, String parent2, String child) {
        for (String notation : List.of(parent1, parent2, child)) {
            if (!ChickenGenetics.validNotation(notation)) {
                source.sendFailure(Component.literal("DNA notation invalid for " + notation));
                return 0;
            }
        }
        if (source.getPlayer() == null) {
            source.sendFailure(Component.literal("Command must be executed by a player with permission"));
            return 0;
        }
        double chance = calculateChance(parent1, parent2, child);
        String odds = chance > 0 ? "(roughly 1 in " + Math.round(1 / chance) + " odds) " : "";
        source.sendSuccess(() -> Component.literal("There is a " + Math.round(chance * 100) + "% chance " + odds
                + "that (" + canonicalNotation(parent1) + ") and (" + canonicalNotation(parent2)
                + ") will produce a (" + canonicalNotation(child) + ") child"), false);
        return 1;
    }

    private static String canonicalNotation(String notation) {
        return ChickenGenetics.notation(ChickenGenetics.stateFromNotation(notation, true));
    }

    private static int makeChicken(CommandSourceStack source, String notation) {
        String dna = ChickenGenetics.stateFromNotation(notation, true);
        if (dna == null) {
            source.sendFailure(Component.literal("DNA notation invalid for " + notation));
            return 0;
        }
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("Command must be executed by a player with permission"));
            return 0;
        }
        ItemStack stack = PocketChickens.fromDna(dna, false);
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false, Prediction.SERVER_ONLY);
        }
        return 1;
    }

    /** Product table extracted from the pack's upstream-generated chicken
     *  directory recipes. The table is data-driven so the guide and machine can
     *  never disagree. */
    private static void loadProducts() {
        PRODUCTS.clear();
        TYPE_BY_CHICKEN_ID.clear();
        for (int type = 0; type < ChickenGenetics.TYPE_KEYS.length; type++) {
            TYPE_BY_CHICKEN_ID.put("GCE_" + ChickenGenetics.TYPE_KEYS[type] + "_CHICKEN", type);
        }
        for (JsonElement element : SlimefunData.recipes) {
            JsonObject recipe = element.getAsJsonObject();
            if (!recipe.has("out") || !recipe.get("out").isJsonPrimitive()
                    || !TYPE_BY_CHICKEN_ID.containsKey(recipe.get("out").getAsString())) {
                continue;
            }
            var grid = recipe.getAsJsonArray("grid");
            if (grid.size() <= 5 || !grid.get(4).isJsonObject() || !grid.get(5).isJsonObject()) {
                continue;
            }
            JsonObject chicken = grid.get(4).getAsJsonObject();
            if (!chicken.has("sf") || !PocketChickens.ITEM_ID.equals(chicken.get("sf").getAsString())) {
                continue;
            }
            Ingredient product = Ingredient.parse(grid.get(5).getAsJsonObject());
            if (product != null) {
                PRODUCTS.put(TYPE_BY_CHICKEN_ID.get(recipe.get("out").getAsString()), product);
            }
        }
    }

    /** Upstream ChickenNet: drop one Pocket Chicken at the chicken, play the
     *  egg sound, and remove exactly the captured entity. The net is not consumed. */
    private static InteractionResult captureChicken(
            Player player, Level level, InteractionHand hand,
            net.minecraft.world.entity.Entity entity, EntityHitResult hit) {
        if (level.isClientSide() || !(entity instanceof Chicken chicken)
                || !CHICKEN_NET.equals(SlimefunItems.idOf(player.getItemInHand(hand)))) {
            return InteractionResult.PASS;
        }
        if (!Addons.isEnabled("geneticchickengineering")
                || SlimefunItems.disabledFor(level.getServer(), CHICKEN_NET)
                || !Researches.isUnlocked(player, CHICKEN_NET)) {
            return InteractionResult.FAIL;
        }
        if (!(player instanceof ServerPlayer)) {
            return InteractionResult.PASS;
        }

        ItemStack captured = PocketChickens.capture(chicken);
        if (level instanceof ServerLevel serverLevel) {
            ItemEntity drop = new ItemEntity(serverLevel,
                    chicken.getX(), chicken.getY() + chicken.getBbHeight() / 2.0, chicken.getZ(), captured);
            drop.setDefaultPickUpDelay();
            serverLevel.addFreshEntity(drop);
            serverLevel.playSound(null, chicken.blockPosition(), SoundEvents.CHICKEN_EGG,
                    SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        chicken.discard();
        return InteractionResult.SUCCESS;
    }

    /** Pocket Chickens release on the clicked face like upstream. Machine
     *  insertion is intentionally not a click shortcut: empty-handed machine
     *  use falls through to the standard electric machine GUI. */
    private static InteractionResult useOnBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(level instanceof ServerLevel serverLevel)
                || !(player instanceof ServerPlayer)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        String heldId = SlimefunItems.idOf(held);
        if (CHICKEN_NET.equals(heldId)) {
            // Upstream ChickenNet cancels ordinary right-clicks so the COBWEB
            // base is never placed as a vanilla block.
            return Addons.isEnabled("geneticchickengineering")
                    ? InteractionResult.FAIL : InteractionResult.FAIL;
        }
        boolean waterEgg = WATER_EGG.equals(heldId);
        boolean resourceEgg = waterEgg || LAVA_EGG.equals(heldId);
        if (!PocketChickens.ITEM_ID.equals(heldId) && !resourceEgg) {
            return InteractionResult.PASS;
        }
        if (!Addons.isEnabled("geneticchickengineering")
                || SlimefunItems.disabledFor(level.getServer(), heldId)
                || !Researches.isUnlocked(player, heldId)) {
            return InteractionResult.FAIL;
        }

        BlockPos spawnPos = hit.getBlockPos().relative(hit.getDirection());
        if (resourceEgg) {
            if (serverLevel.getBlockState(spawnPos).canBeReplaced()
                    && serverLevel.mayInteract(player, spawnPos)
                    && player.mayUseItemAt(spawnPos, hit.getDirection(), held)) {
                if (waterEgg && Level.NETHER.equals(level.dimension()) && !settings().allowNetherWater()) {
                    serverLevel.sendParticles(ParticleTypes.CLOUD,
                            spawnPos.getX() + 0.5, spawnPos.getY() + 0.5, spawnPos.getZ() + 0.5,
                            5, 0, 0, 0, 0);
                    serverLevel.playSound(null, spawnPos, SoundEvents.LAVA_EXTINGUISH,
                            SoundSource.BLOCKS, 1.0f, 1.0f);
                } else if (!serverLevel.setBlockAndUpdate(spawnPos,
                        (waterEgg ? Blocks.WATER : Blocks.LAVA).defaultBlockState())) {
                    return InteractionResult.FAIL;
                }
                if (!player.isCreative()) {
                    held.shrink(1);
                }
            }
            return InteractionResult.SUCCESS;
        }
        Chicken chicken = PocketChickens.spawn(serverLevel, held, spawnPos);
        if (chicken == null || !serverLevel.addFreshEntity(chicken)) {
            return InteractionResult.FAIL;
        }
        if (!player.isCreative()) {
            held.shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    public static boolean ownsMachine(String id) {
        return MACHINE_IDS.contains(id);
    }

    public static boolean tickMachine(SlimefunStorage storage, ServerLevel level, BlockPos pos,
            String id, Electric.MachineCfg cfg, CompoundTag state) {
        int outputSlots = MachineMenu.outputSlotsFor(id);
        String active = state.getStringOr("gce_op", "");
        if (active.isEmpty()) {
            Operation next = findOperation(id, state, cfg, outputSlots, level, pos);
            if (next == null) {
                return false;
            }
            for (Map.Entry<Integer, Integer> consumption : next.consume().entrySet()) {
                consumeInput(state, consumption.getKey(), consumption.getValue());
            }
            state.putString("gce_op", next.kind());
            state.put("gce_output", Electric.encodeStack(next.output()));
            if (!next.icon().isEmpty()) {
                state.put("gce_icon", Electric.encodeStack(next.icon()));
            }
            state.putInt("progress", 0);
            state.putInt("progress_max", next.totalTicks());
            storage.touchMachines();
            return false;
        }

        if ("coop".equals(active) && level.getRandom().nextDouble() < 0.25) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART,
                    pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5,
                    2, 0.2, 0.0, 0.2, 0.0);
        }
        if (!activeInputValid(active, state)) {
            clearOperation(state);
            storage.touchMachines();
            return false;
        }
        int total = state.getIntOr("progress_max", 0);
        int progress = state.getIntOr("progress", 0);
        if (progress < total) {
            // AContainer's CraftingOperation adds one per machine tick. The
            // excitation speed tier was already applied to the recipe length.
            state.putInt("progress", progress + 1);
            if ("excitation".equals(active) && !applyInputPain(state, 0, input(state, 0), level, pos)) {
                clearOperation(state);
            }
            storage.touchMachines();
            return true;
        }

        ItemStack output = Electric.decodeStack(state.getCompoundOrEmpty("gce_output"));
        if (!fitsOutput(state, output, outputSlots)) {
            return false;
        }
        if (!output.isEmpty()) {
            pushOutput(state, output, outputSlots);
        }
        clearOperation(state);
        storage.touchMachines();
        return true;
    }

    private static Operation findOperation(String id, CompoundTag state, Electric.MachineCfg cfg,
            int outputSlots, ServerLevel level, BlockPos pos) {
        Operation next = switch (id) {
            case SEQUENCER -> findSequencerOperation(state, outputSlots, level, pos);
            case PRIVATE_COOP -> findCoopOperation(state, outputSlots, level, pos);
            case EXCITATION_CHAMBER, EXCITATION_CHAMBER_2, EXCITATION_CHAMBER_3 ->
                    findExcitationOperation(state, cfg, outputSlots, level, pos);
            case RESTORATION_CHAMBER -> findRestorationOperation(state);
            case GROWTH_CHAMBER -> findGrowthOperation(state);
            default -> null;
        };
        return next != null && fitsOutput(state, next.output(), outputSlots) ? next : null;
    }

    /** Upstream GeneticSequencer: one unlearned Pocket Chicken, 30 seconds,
     *  input consumed at operation start, learned copy as output. */
    private static Operation findSequencerOperation(CompoundTag state, int outputSlots,
            ServerLevel level, BlockPos pos) {
        for (int slot = 0; slot < 2; slot++) {
            ItemStack input = input(state, slot);
            if (!PocketChickens.isPocketChicken(input) || PocketChickens.isLearned(input)) {
                continue;
            }
            ItemStack output = applyPain(PocketChickens.learn(input));
            if (output.isEmpty() || !fitsOutput(state, output, outputSlots)) {
                continue;
            }
            if (settings().enablePain() && PocketChickens.health(output) == 0.0) {
                chickenDeath(state, slot, level, pos);
                continue;
            }
            return new Operation("sequencer", 30 * 2, output, Map.of(slot, 1));
        }
        return null;
    }

    /** Upstream PrivateCoop: both input slots must contain adult Pocket
     *  Chickens; parents stay in the machine and a freshly generated baby is
     *  produced every 60 seconds. */
    private static Operation findCoopOperation(CompoundTag state, int outputSlots,
            ServerLevel level, BlockPos pos) {
        ItemStack first = input(state, 0);
        ItemStack second = input(state, 1);
        if (!PocketChickens.isAdult(first) || !PocketChickens.isAdult(second)) {
            return null;
        }
        ItemStack baby = PocketChickens.breed(first, second);
        if (baby.isEmpty() || !fitsOutput(state, baby, outputSlots)) {
            return null;
        }
        if (settings().enablePain() && !settings().painKills()
                && (PocketChickens.health(first) <= 0.25 || PocketChickens.health(second) <= 0.25)) {
            return null;
        }
        if (!applyInputPain(state, 0, first, level, pos)
                || !applyInputPain(state, 1, second, level, pos)) {
            return null;
        }
        return new Operation("coop", 60 * 2, baby, Map.of());
    }

    /** Upstream ExcitationChamber: an adult chicken remains inserted and its
     *  resource is produced after (base + tier - 2*strength) / machine speed
     *  seconds. DNA strength is the number of homozygous dominant pairs. */
    private static Operation findExcitationOperation(CompoundTag state, Electric.MachineCfg cfg,
            int outputSlots, ServerLevel level, BlockPos pos) {
        ItemStack chicken = input(state, 0);
        if (!PocketChickens.isAdult(chicken)) {
            return null;
        }
        String dna = PocketChickens.dnaOf(chicken);
        ItemStack icon = productForTyping(ChickenGenetics.typing(dna));
        if (icon.isEmpty() || icon.is(Items.BARRIER)) {
            return null;
        }
        ItemStack output = ThreadLocalRandom.current().nextInt(100) < settings().resourceFailRate()
                ? new ItemStack(Items.EGG) : icon;
        if (!fitsOutput(state, output, outputSlots) || !applyInputPain(state, 0, chicken, level, pos)) {
            return null;
        }
        int seconds = (settings().resourceBaseTime() + ChickenGenetics.tier(dna)
                - 2 * ChickenGenetics.strength(dna)) / Math.max(1, cfg.speed());
        return new Operation("excitation", seconds * 2, output, Map.of(), icon);
    }

    private static ItemStack applyPain(ItemStack chicken) {
        Settings configured = settings();
        if (!configured.enablePain() || chicken.isEmpty()) {
            return chicken;
        }
        double health = PocketChickens.health(chicken);
        if (health <= 0.25 && !configured.painKills()) {
            return ItemStack.EMPTY;
        }
        return ThreadLocalRandom.current().nextDouble(100) < configured.painChance()
                ? PocketChickens.withHealth(chicken, health - 0.25) : chicken;
    }

    private static boolean applyInputPain(CompoundTag state, int slot, ItemStack chicken,
            ServerLevel level, BlockPos pos) {
        if (!settings().enablePain()) {
            return true;
        }
        ItemStack hurt = applyPain(chicken);
        if (hurt.isEmpty()) {
            return false;
        }
        if (PocketChickens.health(hurt) == 0.0) {
            chickenDeath(state, slot, level, pos);
            return false;
        }
        if (hurt != chicken) {
            ListTag in = state.getListOrEmpty("in");
            writeSlot(in, slot, hurt.copyWithCount(chicken.getCount()));
            state.put("in", in);
            SlimefunStorage.get(level.getServer()).touchMachines();
        }
        return true;
    }

    private static void chickenDeath(CompoundTag state, int slot, ServerLevel level, BlockPos pos) {
        consumeInput(state, slot, 1);
        SlimefunStorage.get(level.getServer()).touchMachines();
        var sound = SoundEvents.CHICKEN_SOUNDS.get(ChickenSoundVariants.SoundSet.CLASSIC).adultSounds().deathSound();
        level.playSound(null, pos, sound.value(), SoundSource.BLOCKS, 1.0f, 1.0f);
    }

    /** Upstream GrowthChamber: a baby Pocket Chicken plus a FULL stack of seeds
     *  (both consumed at start) grows the chicken to an adult in growth-chamber-time
     *  seconds (upstream default 60). */
    private static Operation findGrowthOperation(CompoundTag state) {
        int chickenSlot = -1;
        int seedSlot = -1;
        ItemStack chicken = ItemStack.EMPTY;
        ItemStack seed = ItemStack.EMPTY;
        for (int slot = 0; slot < 2; slot++) {
            ItemStack input = input(state, slot);
            if (PocketChickens.isPocketChicken(input) && !PocketChickens.isAdult(input) && chickenSlot < 0) {
                chickenSlot = slot;
                chicken = input;
            } else if (isChickenFood(input) && seedSlot < 0) {
                seedSlot = slot;
                seed = input;
            }
        }
        if (chickenSlot < 0 || seedSlot < 0) {
            return null;
        }
        if (seed.getCount() < seed.getMaxStackSize()) {
            return null;
        }
        ItemStack output = PocketChickens.grown(chicken);
        if (output.isEmpty()) {
            return null;
        }
        return new Operation("growth", 60 * 2, output,
                Map.of(chickenSlot, 1, seedSlot, seed.getMaxStackSize()));
    }

    /** Upstream RestorationChamber: one seed heals 0.25 health, consuming only
     *  the number of seeds needed to reach 4.0; duration is heal-rate per seed. */
    private static Operation findRestorationOperation(CompoundTag state) {
        int chickenSlot = -1;
        int seedSlot = -1;
        ItemStack chicken = ItemStack.EMPTY;
        ItemStack seed = ItemStack.EMPTY;
        for (int slot = 0; slot < 2; slot++) {
            ItemStack input = input(state, slot);
            if (PocketChickens.isPocketChicken(input) && chickenSlot < 0) {
                chickenSlot = slot;
                chicken = input;
            } else if (isChickenFood(input) && seedSlot < 0) {
                seedSlot = slot;
                seed = input;
            }
        }
        if (chickenSlot < 0 || seedSlot < 0) {
            return null;
        }

        double health = PocketChickens.health(chicken);
        int available = seed.getCount();
        int consume = 0;
        while (available > 0 && health < 4.0) {
            available--;
            consume++;
            health += 0.25;
        }
        if (consume == 0) {
            return null;
        }
        ItemStack output = PocketChickens.withHealth(chicken, health);
        if (output.isEmpty()) {
            return null;
        }
        Map<Integer, Integer> inputs = new HashMap<>();
        inputs.put(chickenSlot, 1);
        inputs.put(seedSlot, consume);
        return new Operation("restoration", settings().healRate() * consume * 2,
                output, inputs);
    }

    /** While a non-consuming operation is active, upstream aborts it when the
     *  required parent/production chicken is no longer present. */
    private static boolean activeInputValid(String active, CompoundTag state) {
        return switch (active) {
            case "coop" -> PocketChickens.isAdult(input(state, 0))
                    && PocketChickens.isAdult(input(state, 1));
            case "excitation" -> PocketChickens.isAdult(input(state, 0));
            default -> true;
        };
    }

    private static void clearOperation(CompoundTag state) {
        state.remove("gce_op");
        state.remove("gce_output");
        state.remove("gce_icon");
        state.putInt("progress", 0);
        state.putInt("progress_max", 0);
    }

    private static boolean isChickenFood(ItemStack stack) {
        if (stack.isEmpty() || SlimefunItems.idOf(stack) != null) {
            return false;
        }
        return stack.is(Items.WHEAT_SEEDS) || stack.is(Items.BEETROOT_SEEDS)
                || stack.is(Items.MELON_SEEDS) || stack.is(Items.PUMPKIN_SEEDS)
                || stack.is(Items.TORCHFLOWER_SEEDS) || stack.is(Items.PITCHER_POD);
    }

    // ---------------- machine inventory ----------------

    private static ItemStack input(CompoundTag state, int slot) {
        ListTag inv = state.getListOrEmpty("in");
        return slot < inv.size() ? Electric.decodeStack(inv.getCompoundOrEmpty(slot)) : ItemStack.EMPTY;
    }

    private static void consumeInput(CompoundTag state, int slot, int count) {
        ListTag inv = state.getListOrEmpty("in");
        if (slot >= inv.size()) {
            return;
        }
        ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(slot));
        stack.shrink(count);
        writeSlot(inv, slot, stack);
        state.put("in", inv);
    }

    private static boolean fitsOutput(CompoundTag state, ItemStack stack, int outputSlots) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < outputSlots; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (current.isEmpty()) {
                return true;
            }
            if (ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() + stack.getCount() <= current.getMaxStackSize()) {
                return true;
            }
        }
        return false;
    }

    private static void pushOutput(CompoundTag state, ItemStack stack, int outputSlots) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < outputSlots; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (!current.isEmpty() && ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() + stack.getCount() <= current.getMaxStackSize()) {
                current.grow(stack.getCount());
                writeSlot(out, i, current);
                state.put("out", out);
                return;
            }
        }
        for (int i = 0; i < outputSlots; i++) {
            ItemStack current = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (current.isEmpty()) {
                writeSlot(out, i, stack.copy());
                state.put("out", out);
                return;
            }
        }
    }

    private static void writeSlot(ListTag inv, int slot, ItemStack stack) {
        while (inv.size() <= slot) {
            inv.add(new CompoundTag());
        }
        inv.set(slot, Electric.encodeStack(stack));
    }

    // ---------------- test/introspection helpers ----------------

    /** Number of typing entries resolved from the pack data (64 upstream). */
    public static int productTableSize() {
        return PRODUCTS.size();
    }

    /** Fresh product stack for a typing, used by tests to verify the data table. */
    public static ItemStack productForTyping(int typing) {
        Ingredient ingredient = PRODUCTS.get(typing);
        return ingredient == null ? ItemStack.EMPTY : ingredient.stack();
    }

    /** Exposes the upstream deterministic typing DNA for focused GameTests. */
    public static ItemStack testChickenForTyping(int typing, boolean learned, boolean baby) {
        String state = ChickenGenetics.stateForTyping(typing);
        if (!learned) {
            state = state.substring(0, 6) + '0';
        }
        return PocketChickens.fromDna(state, baby);
    }
}

package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.slimefun.fabric.crafting.Ingredient;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Generic addon mechanics, data-driven by optional item fields and INTERACT
 * recipes. Item fields (in the item's JSON entry):
 *   "plant":    {"on": ["dirt","farmland",...], "grow_seconds": N,
 *                "harvest": "SF_ID", "harvest_count": N}
 *               A placed sf block that grows; right-click when ripe harvests
 *               the produce and restarts the timer (bush stays planted).
 *   "lucky":    [{"item":"SF_ID","count":N,"weight":W} |
 *                {"mob":"entity_id","weight":W} |
 *                {"explosion":true,"weight":W} |
 *                {"effect":"id","duration":T,"level":L,"weight":W} |
 *                {"xp":N,"weight":W}]
 *               Breaking the sf block rolls the weighted table once.
 *   "capture":  {"into": "SF_ID"} — right-click a living entity to capture it
 *               (entity is removed; the produced item stores the entity type
 *               and re-spawns it when used on a block).
 *   "soul_jar": {"mob": "entity_id", "filled": "SF_ID"} — killing that mob
 *               converts one jar in the killer's inventory into the filled id.
 *   "pet":      [{"effect": "id", "level": L}] — passive buffs while the item
 *               is anywhere in the player's inventory (HotbarPets).
 *
 * INTERACT recipes whose center slot is a plain vanilla block become
 * block-break drops: breaking that block has a chance (recipe "chance",
 * default 0.10) to pop ONE of the recipe outputs at the position.
 */
public final class Mechanics {

    /** Parsed "plant" field. */
    public record Plant(List<Block> on, int growSeconds, String harvest, int harvestCount,
            java.util.List<com.slimefun.fabric.crafting.Ingredient> harvestPool) {}
    /** Parsed "capture" field. {@code into} may contain {@code {mob}} which is
     * replaced by the captured entity's lowercase id (e.g. MOB_EGG_{mob}). */
    public record Capture(String into, java.util.Set<String> entities,
            String usesItem, boolean protectNamed) {}
    /** Parsed "soul_jar" field: the jar item that fills on killing {@code mob}. */
    public record SoulJar(String jarItemId, String filled) {}

    private record LuckyEntry(String item, int count, String mob, boolean explosion,
            String effect, int duration, int level, int xp, int weight) {}

    private record BreakDrop(Ingredient out, double chance) {}
    private record PendingPlant(Level level, BlockPos pos, String id, long dueTick) {}

    /** Right-click-on-block recipe: held ingredient + extra inventory
     * ingredients are consumed, the output is given. */
    private record UseRecipe(Ingredient held, List<Ingredient> extras, Ingredient out) {}
    private record PetUse(Ingredient food, String action, String effect,
            int duration, int level) {}
    private record PetProduce(Ingredient food, Ingredient output) {}

    private static final Map<String, Plant> PLANTS = new HashMap<>();
    private static final Map<String, List<LuckyEntry>> LUCKY = new HashMap<>();
    private static final Map<String, Capture> CAPTURES = new HashMap<>();
    /** Names that can never be captured (upstream config "options.ignored-mobs").
        Populated from pack-level "ignored_mobs" arrays in addon json. */
    static final java.util.List<String> IGNORED_MOB_NAMES = new java.util.ArrayList<>();
    private static final Map<EntityType<?>, List<SoulJar>> SOUL_JARS = new HashMap<>();
    private static final Map<String, String> RELEASES = new HashMap<>();
    private static final Map<String, List<LuckyEntry>> PETS = new HashMap<>();
    private static final Map<String, PetUse> PET_USES = new HashMap<>();
    private static final Map<String, PetProduce> PET_PRODUCE = new HashMap<>();
    private static final Map<Block, List<BreakDrop>> BREAK_DROPS = new HashMap<>();
    /** Placed sf block id -> use-recipes (GCE excitation chambers etc.). */
    private static final Map<String, List<UseRecipe>> USE_CRAFTS = new HashMap<>();
    /** Held ingredient match -> combines fired on any right-click. */
    private static final List<UseRecipe> COMBINES = new ArrayList<>();
    private static final List<PendingPlant> PENDING_PLANTS = new ArrayList<>();
    private static final String CAPTURED_KEY = "captured_entity";

    private Mechanics() {}

    public static void init() {
        PLANTS.clear();
        LUCKY.clear();
        CAPTURES.clear();
        IGNORED_MOB_NAMES.clear();
        SOUL_JARS.clear();
        PETS.clear();
        PET_USES.clear();
        PET_PRODUCE.clear();
        BREAK_DROPS.clear();
        USE_CRAFTS.clear();
        COMBINES.clear();
        RELEASES.clear();
        PENDING_PLANTS.clear();
        for (Map.Entry<String, JsonElement> e : SlimefunData.items.entrySet()) {
            JsonObject d = e.getValue().getAsJsonObject();
            String id = e.getKey();
            if (d.has("plant")) {
                JsonObject p = d.getAsJsonObject("plant");
                List<Block> on = new ArrayList<>();
                for (JsonElement b : p.getAsJsonArray("on")) {
                    Block blk = BuiltInRegistries.BLOCK.getValue(
                            Identifier.withDefaultNamespace(b.getAsString().toLowerCase()));
                    if (blk != null && blk != Blocks.AIR) {
                        on.add(blk);
                    }
                }
                String harvest = p.has("harvest") ? p.get("harvest").getAsString() : null;
                int grow = p.has("grow_seconds") ? p.get("grow_seconds").getAsInt() : 300;
                int cnt = p.has("harvest_count") ? p.get("harvest_count").getAsInt() : 1;
                java.util.List<com.slimefun.fabric.crafting.Ingredient> pool = new ArrayList<>();
                if (p.has("harvest_pool")) {
                    for (JsonElement he : p.getAsJsonArray("harvest_pool")) {
                        JsonObject ho = he.getAsJsonObject();
                        com.slimefun.fabric.crafting.Ingredient ing = harvestIngredient(
                                ho.get("id").getAsString(), 1);
                        if (ing != null) {
                            int weight = ho.has("weight") ? ho.get("weight").getAsInt() : 1;
                            for (int w = 0; w < weight; w++) {
                                pool.add(ing);
                            }
                        }
                    }
                }
                if (!on.isEmpty() && (harvest != null || !pool.isEmpty() || p.has("grow_seconds"))) {
                    // harvest may be absent: cultivation breed-only flora still plant+grow
                    PLANTS.put(id, new Plant(on, grow, harvest, cnt, pool));
                }
            }
            if (d.has("lucky")) {
                List<LuckyEntry> table = new ArrayList<>();
                for (JsonElement le : d.getAsJsonArray("lucky")) {
                    JsonObject o = le.getAsJsonObject();
                    table.add(new LuckyEntry(
                            o.has("item") ? o.get("item").getAsString() : null,
                            o.has("count") ? o.get("count").getAsInt() : 1,
                            o.has("mob") ? o.get("mob").getAsString().toLowerCase() : null,
                            o.has("explosion") && o.get("explosion").getAsBoolean(),
                            o.has("effect") ? o.get("effect").getAsString() : null,
                            o.has("duration") ? o.get("duration").getAsInt() : 200,
                            o.has("level") ? o.get("level").getAsInt() : 1,
                            o.has("xp") ? o.get("xp").getAsInt() : 0,
                            o.has("weight") ? o.get("weight").getAsInt() : 1));
                }
                if (!table.isEmpty()) {
                    LUCKY.put(id, table);
                }
            }
            if (d.has("capture")) {
                JsonObject c = d.getAsJsonObject("capture");
                java.util.Set<String> allowed = new java.util.HashSet<>();
                if (c.has("entities")) {
                    for (JsonElement en : c.getAsJsonArray("entities")) {
                        allowed.add(en.getAsString().toLowerCase());
                    }
                }
                CAPTURES.put(id, new Capture(c.get("into").getAsString(), allowed,
                        c.has("uses_item") ? c.get("uses_item").getAsString() : null,
                        c.has("protect_named") && c.get("protect_named").getAsBoolean()));
                if (c.has("ignored_mobs")) {
                    for (JsonElement im : c.getAsJsonArray("ignored_mobs")) {
                        String nm = im.getAsString();
                        if (!IGNORED_MOB_NAMES.contains(nm)) {
                            IGNORED_MOB_NAMES.add(nm);
                        }
                    }
                }
            }
            if (d.has("release")) {
                RELEASES.put(id, d.get("release").getAsString().toLowerCase());
            }
            if (d.has("soul_jar")) {
                JsonObject sj = d.getAsJsonObject("soul_jar");
                EntityType<?> mob = EntityLookup.byId(sj.get("mob").getAsString());
                if (mob != null && sj.has("filled")) {
                    SOUL_JARS.computeIfAbsent(mob, k -> new ArrayList<>())
                            .add(new SoulJar(id, sj.get("filled").getAsString()));
                }
            }
            if (d.has("pet")) {
                List<LuckyEntry> fx = new ArrayList<>();
                for (JsonElement le : d.getAsJsonArray("pet")) {
                    JsonObject o = le.getAsJsonObject();
                    if (o.has("effect")) {
                        fx.add(new LuckyEntry(null, 0, null, false,
                                o.get("effect").getAsString(), 120,
                                o.has("level") ? o.get("level").getAsInt() : 1, 0, 1));
                    }
                }
                if (!fx.isEmpty()) {
                    PETS.put(id, fx);
                }
            }
            if (d.has("pet_use")) {
                JsonObject p = d.getAsJsonObject("pet_use");
                Ingredient food = p.has("food")
                        ? Ingredient.parse(p.getAsJsonObject("food")) : null;
                PET_USES.put(id, new PetUse(food,
                        p.get("action").getAsString(),
                        p.has("effect") ? p.get("effect").getAsString() : null,
                        p.has("duration") ? p.get("duration").getAsInt() : 200,
                        p.has("level") ? p.get("level").getAsInt() : 1));
            }
            if (d.has("pet_produce")) {
                JsonObject p = d.getAsJsonObject("pet_produce");
                PET_PRODUCE.put(id, new PetProduce(
                        Ingredient.parse(p.getAsJsonObject("food")),
                        Ingredient.parse(p.getAsJsonObject("output"))));
            }
        }
        // INTERACT recipes split three ways by grid shape:
        //  - exactly one non-null slot at index 4 with a vanilla "item" that
        //    resolves to a block -> break-drop (recipe "chance", default 0.10)
        //  - a slot holding a placeable sf block -> use-craft on that placed
        //    block (next non-null slot = held item, others = consumed extras)
        //  - otherwise (2+ non-null slots, no placeable sf) -> inventory
        //    combine: hold the first sf slot, other non-null
        //    slots are consumed extras; fires on any right-click.
        Map<Block, List<Ingredient>> outs = new HashMap<>();
        Map<Block, Double> chances = new HashMap<>();
        for (JsonElement el : SlimefunData.recipes) {
            JsonObject r = el.getAsJsonObject();
            if (!"INTERACT".equals(r.get("type").getAsString()) || !r.has("out")) {
                continue;
            }
            var grid = r.getAsJsonArray("grid");
            List<Ingredient> filled = new ArrayList<>();
            List<Integer> idx = new ArrayList<>();
            for (int i = 0; i < grid.size(); i++) {
                JsonElement s = grid.get(i);
                if (s == null || !s.isJsonObject()) {
                    continue;
                }
                Ingredient ing = Ingredient.parse(s.getAsJsonObject());
                if (ing != null) {
                    filled.add(ing);
                    idx.add(i);
                }
            }
            if (filled.isEmpty()) {
                continue;
            }
            Ingredient out = Ingredient.sf(r.get("out").getAsString(),
                    r.has("outCount") ? r.get("outCount").getAsInt() : 1);
            // Electric machine recipes are already loaded by Electric; their
            // INTERACT entries are guide/display recipes, not extra clicks.
            if (filled.stream().anyMatch(ing -> ing.sfId() != null
                    && com.slimefun.fabric.electric.Electric.isElectric(ing.sfId()))) {
                continue;
            }
            if (filled.size() == 1 && idx.get(0) == 4
                    && filled.get(0).sfId() == null && filled.get(0).item() != null) {
                String vanillaId = grid.get(idx.get(0)).getAsJsonObject()
                        .get("item").getAsString().toLowerCase(java.util.Locale.ROOT);
                Block src = "grass".equals(vanillaId)
                        ? Blocks.GRASS_BLOCK
                        : BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(vanillaId));
                if (src == null || src == Blocks.AIR) {
                    continue;
                }
                outs.computeIfAbsent(src, k -> new ArrayList<>()).add(out);
                chances.put(src, Math.max(chances.getOrDefault(src, 0.0),
                        r.has("chance") ? r.get("chance").getAsDouble() : 0.10));
                continue;
            }
            int blockSlot = -1;
            for (int i = 0; i < filled.size(); i++) {
                if (filled.get(i).sfId() != null && isPlaceable(filled.get(i).sfId())) {
                    blockSlot = i;
                    break;
                }
            }
            if (blockSlot >= 0) {
                String blockId = filled.get(blockSlot).sfId();
                Ingredient held = filled.get((blockSlot + 1) % filled.size());
                List<Ingredient> extras = new ArrayList<>();
                for (int i = 0; i < filled.size(); i++) {
                    if (i != blockSlot && filled.get(i) != held) {
                        extras.add(filled.get(i));
                    }
                }
                USE_CRAFTS.computeIfAbsent(blockId, k -> new ArrayList<>())
                        .add(new UseRecipe(held, extras, out));
                continue;
            }
            if (filled.size() >= 2) {
                Ingredient held = null;
                for (Ingredient ing : filled) {
                    if (ing.sfId() != null) {
                        held = ing;
                        break;
                    }
                }
                if (held == null) {
                    continue;
                }
                List<Ingredient> extras = new ArrayList<>();
                boolean skipped = false;
                for (Ingredient ing : filled) {
                    if (!skipped && ing == held) {
                        skipped = true;
                        continue;
                    }
                    extras.add(ing);
                }
                COMBINES.add(new UseRecipe(held, extras, out));
            }
        }
        for (Map.Entry<Block, List<Ingredient>> e : outs.entrySet()) {
            BREAK_DROPS.put(e.getKey(), e.getValue().stream()
                    .map(i -> new BreakDrop(i, chances.get(e.getKey()))).toList());
        }
        SlimefunMod.LOGGER.info(
                "Mechanics: {} plantables, {} lucky blocks, {} capture items, "
                        + "{} soul-jar mobs, {} pets, {} break-drop blocks, "
                        + "{} use-craft blocks, {} combines",
                PLANTS.size(), LUCKY.size(), CAPTURES.size(), SOUL_JARS.size(),
                PETS.size(), BREAK_DROPS.size(), USE_CRAFTS.size(), COMBINES.size());
    }

    /** True when breaking this placed block should not drop the sf item —
     *  lucky blocks consume themselves and roll their table instead. */
    public static boolean suppressSelfDrop(String sfId) {
        return sfId != null && LUCKY.containsKey(sfId);
    }

    public static void register() {
        UseBlockCallback.EVENT.register(Mechanics::onUseBlock);
        net.fabricmc.fabric.api.event.player.UseItemCallback.EVENT
                .register(Mechanics::onUseItem);
        UseEntityCallback.EVENT.register(Mechanics::onUseEntity);
        ServerLivingEntityEvents.AFTER_DEATH.register(Mechanics::onDeath);
        // Capture the sf id at a position BEFORE vanilla break completes; the
        // block map is cleared by SlimefunBlocks' AFTER handler.
        Map<UUID, String> brokenSf = new HashMap<>();
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (!level.isClientSide()) {
                String id = SlimefunBlocks.idAt(level, pos);
                if (id != null) {
                    brokenSf.put(player.getUUID(), id);
                }
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (level.isClientSide()) {
                return;
            }
            String sfId = brokenSf.remove(player.getUUID());
            if (sfId != null) {
                if (com.slimefun.fabric.addons.LuckySurprises.isLuckyBlock(sfId)
                        && level instanceof net.minecraft.server.level.ServerLevel sl
                        && player instanceof ServerPlayer sp) {
                    // upstream LuckyBlocks addon: 52 bespoke surprises, uniform per tier
                    com.slimefun.fabric.addons.LuckySurprises.roll(sfId, sl, sp, pos);
                } else {
                    List<LuckyEntry> table = LUCKY.get(sfId);
                    if (table != null) {
                        rollLucky(level, player, pos, table);
                    }
                }
            }
            List<BreakDrop> drops = BREAK_DROPS.get(state.getBlock());
            if (drops != null && !drops.isEmpty()) {
                double chance = drops.get(0).chance();
                if (level.getRandom().nextDouble() < chance) {
                    Ingredient out = drops.get(level.getRandom().nextInt(drops.size())).out();
                    ItemStack stack = out.stack();
                    if (!stack.isEmpty()) {
                        Block.popResource(level, pos, stack);
                    }
                }
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            processPendingPlants(server);
            if (server.getTickCount() % 2000 == 0) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    tickPetProduction(p);
                }
            }
            if (server.getTickCount() % 40 != 0) {
                return;
            }
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                tickPetEffects(p);
            }
        });
    }

    // ---------------- plant & harvest ----------------

    private static InteractionResult onUseBlock(Player player, Level level,
            net.minecraft.world.InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)
                || hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        BlockPos pos = hit.getBlockPos();
        ItemStack held = player.getItemInHand(hand);
        String heldId = held.isEmpty() ? null : SlimefunItems.idOf(held);
        // HotbarPets act from BlockItemPlaceMixin, after the clicked block had its turn.
        if (!HotbarPetMechanics.isPet(held) && tryPetUse(player, level, hand)) {
            return InteractionResult.SUCCESS;
        }
        // A captured-entity item used on a block releases the entity.
        var heldData = held.get(DataComponents.CUSTOM_DATA);
        if (heldData != null && heldData.copyTag().contains(CAPTURED_KEY)) {
            ItemStack rem = releaseIfCaptured(held, level, pos);
            if (!rem.isEmpty()) {
                player.setItemInHand(hand, rem);
            }
            return InteractionResult.SUCCESS;
        }
        // "release" items (mob eggs) spawn their entity on right-click.
        String releaseMob = heldId != null ? RELEASES.get(heldId) : null;
        if (releaseMob != null && !held.isEmpty()) {
            EntityType<?> t = EntityLookup.byId(releaseMob);
            if (t == null) {
                return InteractionResult.PASS;
            }
            var en = t.create(level,
                    net.minecraft.world.entity.EntitySpawnReason.NATURAL);
            if (en == null) {
                return InteractionResult.FAIL;
            }
            en.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            if (!level.addFreshEntity(en)) {
                return InteractionResult.FAIL;
            }
            held.shrink(1);
            return InteractionResult.SUCCESS;
        }
        // Plantables may only be placed on valid soil.
        Plant heldPlant = heldId != null ? PLANTS.get(heldId) : null;
        if (heldPlant != null
                && !heldPlant.on().contains(level.getBlockState(pos).getBlock())) {
            sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "This needs to be planted on soil."));
            return InteractionResult.FAIL;
        }
        if (heldPlant != null) {
            // Explicit placement: vanilla BlockItem placement refuses sf-valid
            // soils (e.g. sapling-base flora on farmland — farmland is not in
            // vanilla's dirt tag), silently swallowing the plant. Place the base
            // block ourselves, register it and start the grow timer directly.
            SlimefunItems.SfItem plantDef = SlimefunItems.get(heldId);
            BlockPos candidate = level.getBlockState(pos).canBeReplaced()
                    ? pos : pos.relative(hit.getDirection());
            if (plantDef != null && plantDef.base() instanceof net.minecraft.world.item.BlockItem bi
                    && level.getBlockState(candidate).canBeReplaced()
                    && level instanceof ServerLevel) {
                level.setBlock(candidate, bi.getBlock().defaultBlockState(), 3);
                SlimefunBlocks.recordPlacement(level, candidate, heldId, player.getUUID());
                String key = dimKey(level) + ";" + candidate.getX() + ";"
                        + candidate.getY() + ";" + candidate.getZ();
                SlimefunStorage st = SlimefunStorage.get(level.getServer());
                CompoundTag timer = st.machineState("plant:" + key);
                timer.remove("ripe");
                timer.putLong("t", level.getGameTime());
                st.touchMachines();
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                }
                sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "Planted. It will be ready to harvest in "
                                + (heldPlant.growSeconds() / 60) + " min."));
                return InteractionResult.SUCCESS;
            }
        }
        String sfId = SlimefunBlocks.idAt(level, pos);
        // Use-crafts: right-click a placed machine block (GCE chambers etc.)
        // holding the recipe's input; extra ingredients are consumed from the
        // inventory; produces the output item.
        List<UseRecipe> uses = sfId != null ? USE_CRAFTS.get(sfId) : null;
        if (uses != null) {
            for (UseRecipe ur : uses) {
                if (!ur.held().matches(held)) {
                    continue;
                }
                List<Integer> extraSlots = findExtras(player, ur.extras(), -1);
                if (extraSlots == null) {
                    continue;
                }
                held.shrink(ur.held().count());
                for (int i = 0; i < extraSlots.size(); i++) {
                    player.getInventory().getItem(extraSlots.get(i))
                            .shrink(ur.extras().get(i).count());
                }
                ItemStack out = ur.out().stack();
                if (!player.getInventory().add(out)) {
                    player.drop(out, false, net.minecraft.util.Prediction.SERVER_ONLY);
                }
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        }
        // Inventory combines (CLT plant breeding, DynaTech fluid bottling):
        // hold the trigger item, other ingredients are consumed from the
        // inventory.
        if (tryCombine(player, level, hand)) {
            return InteractionResult.SUCCESS;
        }
        Plant plant = sfId != null ? PLANTS.get(sfId) : null;
        if (plant == null || ExoticGardenPlants.isCrop(sfId)) {
            return InteractionResult.PASS;
        }
        if (!plant.on().contains(level.getBlockState(pos.below()).getBlock())) {
            return InteractionResult.PASS;
        }
        String key = dimKey(level) + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        CompoundTag state = st.machineState("plant:" + key);
        long now = level.getGameTime();
        if (!state.contains("t")) {
            state.putLong("t", now);
            st.touchMachines();
            sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Planted. It will be ready to harvest in "
                            + (plant.growSeconds() / 60) + " min."));
            return InteractionResult.SUCCESS;
        }
        long ready = state.getLongOr("t", now) + plant.growSeconds() * 20L;
        if (now < ready) {
            sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Still growing... (" + (ready - now) / 20 + "s left)"));
            return InteractionResult.SUCCESS;
        }
        // upstream cultivation: harvestless flora are breed-only parents
        if (plant.harvest() == null && plant.harvestPool().isEmpty()) {
            sp.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    "Fully grown. This flora is for breeding, not harvesting."));
            return InteractionResult.SUCCESS;
        }
        com.slimefun.fabric.crafting.Ingredient drop;
        if (!plant.harvestPool().isEmpty()) {
            // upstream RandomizedSet: weighted random harvest result
            drop = plant.harvestPool().get(level.getRandom().nextInt(plant.harvestPool().size()));
        } else {
            drop = harvestIngredient(plant.harvest(), plant.harvestCount());
        }
        if (drop != null) {
            ItemStack harvestStack = drop.stack();
            harvestStack.grow(com.slimefun.fabric.still.StillSiddhi.handHarvestBonus(sp, pos));
            Block.popResource(level, pos.above(), harvestStack);
        }
        // upstream HarvestablePlant.harvest: resets to growth stage 1 (not 0), so
        // regrowth takes only a fraction of the initial grow time. plants have 2
        // stages (half time), bushes 3 (two-thirds of the time already credited).
        long credit = sfId != null && sfId.startsWith("CLT_BUSH_")
                ? plant.growSeconds() * 20L * 2 / 3
                : plant.growSeconds() * 20L / 2;
        state.putLong("t", now - credit);
        st.touchMachines();
        return InteractionResult.SUCCESS;
    }

    /** Build an ingredient from a harvest id: "mc:xxx" for vanilla, otherwise an sf id. */
    private static com.slimefun.fabric.crafting.Ingredient harvestIngredient(String id, int count) {
        if (id != null && id.startsWith("mc:")) {
            net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getValue(net.minecraft.resources.Identifier.withDefaultNamespace(id.substring(3)));
            if (item != null && item != net.minecraft.world.item.Items.AIR) {
                return com.slimefun.fabric.crafting.Ingredient.of(item, count);
            }
            return null;
        }
        return com.slimefun.fabric.crafting.Ingredient.sf(id, count);
    }

    private static void processPendingPlants(net.minecraft.server.MinecraftServer server) {
        if (PENDING_PLANTS.isEmpty()) {
            return;
        }
        long tick = server.getTickCount();
        var iterator = PENDING_PLANTS.iterator();
        while (iterator.hasNext()) {
            PendingPlant pending = iterator.next();
            if (pending.dueTick() > tick) {
                continue;
            }
            iterator.remove();
            if (SlimefunBlocks.idAt(pending.level(), pending.pos()) == null
                    || !pending.id().equals(SlimefunBlocks.idAt(pending.level(), pending.pos()))) {
                continue;
            }
            String key = dimKey(pending.level()) + ";" + pending.pos().getX() + ";"
                    + pending.pos().getY() + ";" + pending.pos().getZ();
            SlimefunStorage st = SlimefunStorage.get(server);
            st.machineState("plant:" + key).putLong("t", pending.level().getGameTime());
            st.touchMachines();
        }
    }

    // ---------------- capture ----------------

    private static InteractionResult onUseEntity(Player player, Level level,
            net.minecraft.world.InteractionHand hand,
            net.minecraft.world.entity.Entity entity,
            net.minecraft.world.phys.EntityHitResult hit) {
        if (level.isClientSide() || !(entity instanceof LivingEntity living)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(stack);
        Capture cap = id != null ? CAPTURES.get(id) : null;
        if (cap == null) {
            return InteractionResult.PASS;
        }
        if (!Researches.isUnlocked(player, id)) {
            return InteractionResult.FAIL;
        }
        EntityType<?> type = entity.getType();
        String mobId = BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
        if (!cap.entities().isEmpty() && !cap.entities().contains(mobId)) {
            return InteractionResult.FAIL;
        }
        // upstream MobCapturer parity (annotation-driven via "protect_named"):
        // named mobs are protected from capture (upstream config
        // "options.capture-named-mobs" defaults false), and names on the
        // ignored-mobs list can never be captured.
        if (cap.protectNamed() && entity.hasCustomName() && entity.getCustomName() != null) {
            String plainName = entity.getCustomName().getString();
            for (String ignored : IGNORED_MOB_NAMES) {
                if (ignored.equalsIgnoreCase(plainName)) {
                    return InteractionResult.FAIL;
                }
            }
            return InteractionResult.FAIL;
        }
        String intoId = cap.into().replace("{mob}", mobId.toUpperCase());
        ItemStack captured = SlimefunItems.stack(intoId);
        if (captured.isEmpty()) {
            return InteractionResult.FAIL;
        }
        if (cap.usesItem() != null) {
            int slot = findSfItem(player, cap.usesItem());
            if (slot < 0) {
                return InteractionResult.FAIL;
            }
            player.getInventory().getItem(slot).shrink(1);
        } else {
            stack.shrink(1);
        }
        CompoundTag tag = new CompoundTag();
        tag.putString(CAPTURED_KEY, BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
        if (entity.hasCustomName() && entity.getCustomName() != null) {
            tag.putString("captured_name", entity.getCustomName().getString());
        }
        captured.set(DataComponents.CUSTOM_DATA, CustomData.of(
                mergeId(tag, intoId)));
        entity.discard();
        if (!player.getInventory().add(captured)) {
            player.drop(captured, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult onUseItem(Player player, Level level,
            net.minecraft.world.InteractionHand hand) {
        if (level.isClientSide()) {
            return InteractionResult.PASS;
        }
        if (tryPetUse(player, level, hand)) {
            return InteractionResult.SUCCESS;
        }
        return tryCombine(player, level, hand)
                ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    private static boolean tryPetUse(Player player, Level level,
            net.minecraft.world.InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        String id = held.isEmpty() ? null : SlimefunItems.idOf(held);
        PetUse use = id != null ? PET_USES.get(id) : null;
        if (use == null) {
            return false;
        }
        int heldSlot = hand == net.minecraft.world.InteractionHand.MAIN_HAND
                ? player.getInventory().getSelectedSlot() : 40;
        if (use.food() != null) {
            List<Integer> foods = findExtras(player, List.of(use.food()), heldSlot);
            if (foods == null) {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "Feed this pet its favourite food first."));
                return true;
            }
            player.getInventory().getItem(foods.get(0)).shrink(use.food().count());
        }
        switch (use.action()) {
            case "clear_negative" -> {
                for (String effect : List.of("blindness", "nausea", "hunger", "poison",
                        "slowness", "mining_fatigue", "weakness", "wither")) {
                    BuiltInRegistries.MOB_EFFECT
                            .get(Identifier.withDefaultNamespace(effect))
                            .ifPresent(player::removeEffect);
                }
            }
            case "effect" -> {
                BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace(use.effect()))
                        .ifPresent(type -> player.addEffect(new MobEffectInstance(type,
                                use.duration(), Math.max(0, use.level() - 1))));
            }
            default -> {
                return false;
            }
        }
        HotbarPetMechanics.playPetSound(player, id);
        return true;
    }

    private static void tickPetProduction(ServerPlayer player) {
        for (int slot = 0; slot < 9; slot++) {
            ItemStack pet = player.getInventory().getItem(slot);
            String id = SlimefunItems.idOf(pet);
            PetProduce produce = id != null ? PET_PRODUCE.get(id) : null;
            if (produce == null) {
                continue;
            }
            List<Integer> food = findExtras(player, List.of(produce.food()), slot);
            if (food == null) {
                continue;
            }
            player.getInventory().getItem(food.get(0)).shrink(produce.food().count());
            ItemStack out = produce.output().stack();
            if (!player.getInventory().add(out)) {
                player.drop(out, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            HotbarPetMechanics.playPetSound(player, id);
        }
    }

    private static boolean tryCombine(Player player, Level level,
            net.minecraft.world.InteractionHand hand) {
        if (COMBINES.isEmpty()) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (held.isEmpty()) {
            return false;
        }
        int heldSlot = hand == net.minecraft.world.InteractionHand.MAIN_HAND
                ? player.getInventory().getSelectedSlot() : 40;
        for (UseRecipe ur : COMBINES) {
            if (!ur.held().matches(held)) {
                continue;
            }
            List<Integer> extraSlots = findExtras(player, ur.extras(), heldSlot);
            if (extraSlots == null) {
                continue;
            }
            held.shrink(1);
            for (int i = 0; i < extraSlots.size(); i++) {
                player.getInventory().getItem(extraSlots.get(i))
                        .shrink(ur.extras().get(i).count());
            }
            ItemStack out = ur.out().stack();
            if (!player.getInventory().add(out)) {
                player.drop(out, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
            return true;
        }
        return false;
    }

    /** True when the sf item registers as a placeable block (mirrors
     * SlimefunBlocks.onUse's gating). */
    private static boolean isPlaceable(String id) {
        SlimefunItems.SfItem def = SlimefunItems.get(id);
        return def != null
                && def.base() instanceof net.minecraft.world.item.BlockItem
                && !PLANTS.containsKey(id)
                && !CAPTURES.containsKey(id)
                && !RELEASES.containsKey(id)
                && (def.itemClass() == null
                        || !SlimefunBlocks.NOT_PLACEABLE.contains(def.itemClass()));
    }

    /** Finds a distinct inventory slot for each extra ingredient (excluding
     * {@code exclude}), or null when any extra is missing. */
    private static List<Integer> findExtras(Player player, List<Ingredient> extras,
            int exclude) {
        List<Integer> slots = new ArrayList<>();
        Map<Integer, Integer> reserved = new HashMap<>();
        for (Ingredient ing : extras) {
            int found = -1;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                if (i == exclude) {
                    continue;
                }
                ItemStack candidate = player.getInventory().getItem(i);
                int available = candidate.getCount() - reserved.getOrDefault(i, 0);
                if (available >= ing.count() && ing.matchesIgnoreCount(candidate)) {
                    found = i;
                    reserved.put(i, reserved.getOrDefault(i, 0) + ing.count());
                    break;
                }
            }
            if (found < 0) {
                return null;
            }
            slots.add(found);
        }
        return slots;
    }

    private static int findSfItem(Player player, String sfId) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (sfId.equals(SlimefunItems.idOf(player.getInventory().getItem(i)))) {
                return i;
            }
        }
        return -1;
    }

    /** CustomData with slimefun_id plus extra keys. */
    private static CompoundTag mergeId(CompoundTag tag, String id) {
        tag.putString("slimefun_id", id);
        return tag;
    }

    /** Releases a captured entity when a captured-item is used on a block. */
    public static ItemStack releaseIfCaptured(ItemStack stack, Level level,
            BlockPos pos) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.copyTag().contains(CAPTURED_KEY)) {
            return ItemStack.EMPTY;
        }
        String mob = data.copyTag().getStringOr(CAPTURED_KEY, "");
        EntityType<?> type = EntityLookup.byId(mob);
        if (type == null || level.isClientSide()) {
            return stack;
        }
        var spawned = type.create(level,
                net.minecraft.world.entity.EntitySpawnReason.NATURAL);
        if (spawned == null) {
            return stack;
        }
        spawned.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        String name = data.copyTag().getStringOr("captured_name", "");
        if (!name.isEmpty()) {
            spawned.setCustomName(net.minecraft.network.chat.Component.literal(name));
        }
        if (!level.addFreshEntity(spawned)) {
            return stack;
        }
        ItemStack result = stack.copy();
        result.shrink(1);
        return result;
    }

    // ---------------- soul jars ----------------

    private static void onDeath(LivingEntity entity,
            net.minecraft.world.damagesource.DamageSource source) {
        List<SoulJar> jars = SOUL_JARS.get(entity.getType());
        if (jars == null || !(source.getEntity() instanceof ServerPlayer p)) {
            return;
        }
        for (SoulJar jar : jars) {
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (!jar.jarItemId().equals(SlimefunItems.idOf(s))) {
                    continue;
                }
                s.shrink(1);
                ItemStack filled = SlimefunItems.stack(jar.filled());
                if (!p.getInventory().add(filled)) {
                    p.drop(filled, false, net.minecraft.util.Prediction.SERVER_ONLY);
                }
                return;
            }
        }
    }

    // ---------------- lucky blocks ----------------

    private static void rollLucky(Level level, Player player, BlockPos pos,
            List<LuckyEntry> table) {
        int total = table.stream().mapToInt(LuckyEntry::weight).sum();
        int roll = level.getRandom().nextInt(total);
        for (LuckyEntry e : table) {
            roll -= e.weight();
            if (roll > 0) {
                continue;
            }
            if (e.item() != null) {
                var def = SlimefunItems.get(e.item());
                if (def != null) {
                    Block.popResource(level, pos.above(),
                            SlimefunItems.stack(e.item(), e.count()));
                }
            } else if (e.mob() != null) {
                EntityType<?> t = EntityLookup.byId(e.mob());
                if (t != null) {
                    var en = t.create(level,
                            net.minecraft.world.entity.EntitySpawnReason.NATURAL);
                    if (en != null) {
                        en.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                        level.addFreshEntity(en);
                    }
                }
            } else if (e.explosion()) {
                level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        2.0f, Level.ExplosionInteraction.BLOCK);
            } else if (e.effect() != null) {
                BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace(e.effect()))
                        .ifPresent(t -> player.addEffect(new MobEffectInstance(
                                t, e.duration(), e.level() - 1)));
            } else if (e.xp() != 0) {
                player.giveExperiencePoints(e.xp());
            }
            return;
        }
    }

    // ---------------- pets ----------------

    private static void tickPetEffects(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            String id = SlimefunItems.idOf(p.getInventory().getItem(i));
            List<LuckyEntry> fx = id != null ? PETS.get(id) : null;
            if (fx == null) {
                continue;
            }
            for (LuckyEntry e : fx) {
                BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace(e.effect()))
                        .ifPresent(t -> {
                            if (!p.hasEffect(t)) {
                                p.addEffect(new MobEffectInstance(
                                        t, e.duration(), e.level() - 1, true, false));
                            }
                        });
            }
        }
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }
}

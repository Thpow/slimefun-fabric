package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.MachineMenu;
import com.slimefun.fabric.item.Backpacks;
import com.slimefun.fabric.item.Gadgets;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.WeatherData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Source-backed DynaTech mechanics.
 *
 * <p>Implemented upstream behaviors (github.com/ProfElements/DynaTech):
 * <ul>
 *   <li>Liquid Tank — portable fluid storage in visible lore (pre-existing).</li>
 *   <li>Picnic Basket (+ Soulbound) — 27-slot backpack that auto-feeds the
 *       whitelisted upstream food table (and any item with a vanilla FOOD
 *       component) when the player is hungry.</li>
 *   <li>Angel Gem — right-click grants/cycles creative flight speed
 *       (0.1 → 1.0, wraps); sneak-click resets to 0.1. Visible lore state.</li>
 *   <li>Dimensional Home — binds a home position in visible lore; right-click
 *       teleports there, right-click again while at home returns to the
 *       respawn point. (Upstream uses a private dimension + chunk id; the port
 *       stores the bound position instead.)</li>
 *   <li>Item Bands — the Bandaid Manager machine applies/removes
 *       "Bandaid: &lt;effect&gt;" lore; banded armor/hand items grant
 *       Haste II / Health Boost II like the upstream ItemBandTask.</li>
 *   <li>Weather Controller — consumes SUNFLOWER (clear), LILAC (rain) or
 *       CREEPER_HEAD (thunder) key items from its input.</li>
 *   <li>Antigravity Bubble — creative flight within a 16-block box while powered.</li>
 *   <li>Potion Sprinkler — applies the contained potion's first effect to
 *       living entities within 10 blocks; one potion item per ~8 applications.</li>
 *   <li>Barbed Wire — yanks whitelisted hostile entities toward the wire.</li>
 *   <li>Wireless Charger — charges gadget items of players within 16 blocks.</li>
 *   <li>Wireless Energy Point — pulls charge from its bound Wireless Energy
 *       Bank; bind by clicking the bank while holding the point.</li>
 *   <li>Wireless Item Output — pulls item stacks from its bound Wireless Item
 *       Input's buffer into its own output; bound the same way, 8 J/stack.</li>
 * </ul>
 *
 * <p>Per-item state is kept in visible lore; per-block state lives in
 * {@link SlimefunStorage#machineState}. Energy is drawn from the machine's
 * own EnergyNet capacitor pool (bounded BFS, regulator required) exactly like
 * ExtraToolsMechanics.
 */
public final class DynaTechMechanics implements ModInitializer {

    private static final String ITEM_ID = "DYNATECH_LIQUID_TANK";
    private static final String FLUID_LORE_PREFIX = "Fluid Held: ";
    private static final String AMOUNT_LORE_PREFIX = "Fluid Amount: ";
    private static final int DEFAULT_CAPACITY = 16_000;
    private static final int DEFAULT_UNIT = 1_000;

    private record TankContents(String fluid, int amount) {}

    private static int capacity = DEFAULT_CAPACITY;
    private static int unit = DEFAULT_UNIT;

    // ---------------- item ids ----------------

    private static final String PICNIC_BASKET = "DYNATECH_PICNIC_BASKET";
    private static final String SOULBOUND_PICNIC = "DYNATECH_SOUL_BOUND_PICNIC_BASKET";
    private static final String ANGEL_GEM = "DYNATECH_ANGEL_GEM";
    private static final String DIMENSIONAL_HOME = "DYNATECH_DIMENSIONAL_HOME";
    private static final String ITEM_BAND_HASTE = "DYNATECH_ITEM_BAND_HASTE";
    private static final String ITEM_BAND_HEALTH = "DYNATECH_ITEM_BAND_HEALTH";
    private static final String BANDAID_MANAGER = "DYNATECH_BANDAID_MANAGER";
    private static final String WEATHER_CONTROLLER = "DYNATECH_WEATHER_CONTROLLER";
    private static final String COAL_COKE_OVEN = "DYNATECH_COAL_COKE_OVEN";
    private static final String ANTIGRAVITY_BUBBLE = "DYNATECH_ANTIGRAVITY_BUBBLE";
    private static final String POTION_SPRINKLER = "DYNATECH_POTION_SPRINKLER";
    private static final String BARBED_WIRE = "DYNATECH_BARBED_WIRE";
    private static final String WIRELESS_CHARGER = "DYNATECH_WIRELESS_CHARGER";
    private static final String WIRELESS_ENERGY_BANK = "DYNATECH_WIRELESS_ENERGY_BANK";
    private static final String WIRELESS_ENERGY_POINT = "DYNATECH_WIRELESS_ENERGY_POINT";
    private static final String WIRELESS_ITEM_INPUT = "DYNATECH_WIRELESS_ITEM_INPUT";
    private static final String WIRELESS_ITEM_OUTPUT = "DYNATECH_WIRELESS_ITEM_OUTPUT";
    private static final String TESSERACT = "DYNATECH_TESSERACT";
    private static final String BINDER = "DYNATECH_TESSERACT_BINDER";
    private static final String PAIR = "tesseract-pair-location";

    /** DynaTech handhelds that must never be placed as their vanilla blocks. */
    private static final Set<String> UNPLACEABLE = Set.of(
            PICNIC_BASKET, SOULBOUND_PICNIC, ANGEL_GEM, DIMENSIONAL_HOME,
            ITEM_BAND_HASTE, ITEM_BAND_HEALTH);

    /** Machines this file ticks itself (not driven by MachineSpecials). */
    private static final Set<String> TICKED = Set.of(
            WEATHER_CONTROLLER, ANTIGRAVITY_BUBBLE, POTION_SPRINKLER, BARBED_WIRE,
            WIRELESS_CHARGER, BANDAID_MANAGER, WIRELESS_ENERGY_POINT, WIRELESS_ITEM_OUTPUT, TESSERACT,
            COAL_COKE_OVEN);

    // ---------------- lore keys ----------------

    private static final String FLIGHT_LORE = "Flight: ";
    private static final String SPEED_LORE = "Flight Speed: ";
    private static final String HOME_LORE_PREFIX = "Home: ";
    private static final String BAND_LORE_PREFIX = "Bandaid: ";
    private static final String LOCATION_LORE_PREFIX = "Location: ";

    // ---------------- runtime state ----------------

    /** Players whose flight came from an Angel Gem (revoked when the gem leaves). */
    private static final Set<UUID> GEM_FLIGHT = new HashSet<>();

    /** Antigravity bubble position -> players it granted flight to. */
    private static final Map<String, Set<UUID>> BUBBLES = new HashMap<>();

    /** Potion sprinkler position -> entities already treated (upstream map). */
    private static final Map<String, Set<UUID>> SPRINKLERS = new HashMap<>();
    private static int sprinklerApplications;

    /** A wireless item with bound Location lore that was just placed. */
    private record PendingBind(String dim, BlockPos a, BlockPos b, String sfId,
            String location, long expiresTick) {}

    private static final List<PendingBind> PENDING_BINDS = new ArrayList<>();
    private static final int MAX_NETWORK_SIZE = 200;

    private record PicnicFood(int nutrition, float saturation) {}

    /** Upstream PicnicBasket.registerDefaultFoods (hunger, saturation) pairs. */
    private static final Map<Item, PicnicFood> PICNIC_FOODS = Map.ofEntries(
            Map.entry(Items.APPLE, new PicnicFood(4, 3)),
            Map.entry(Items.MELON_SLICE, new PicnicFood(2, 1)),
            Map.entry(Items.SWEET_BERRIES, new PicnicFood(2, 1)),
            Map.entry(Items.GLOW_BERRIES, new PicnicFood(2, 1)),
            Map.entry(Items.CARROT, new PicnicFood(3, 3)),
            Map.entry(Items.GOLDEN_CARROT, new PicnicFood(6, 15)),
            Map.entry(Items.POTATO, new PicnicFood(1, 1)),
            Map.entry(Items.BAKED_POTATO, new PicnicFood(5, 6)),
            Map.entry(Items.BEETROOT, new PicnicFood(1, 1)),
            Map.entry(Items.DRIED_KELP, new PicnicFood(1, 1)),
            Map.entry(Items.BEEF, new PicnicFood(3, 1)),
            Map.entry(Items.COOKED_BEEF, new PicnicFood(8, 13)),
            Map.entry(Items.PORKCHOP, new PicnicFood(3, 1)),
            Map.entry(Items.COOKED_PORKCHOP, new PicnicFood(8, 13)),
            Map.entry(Items.MUTTON, new PicnicFood(2, 1)),
            Map.entry(Items.COOKED_MUTTON, new PicnicFood(6, 9)),
            Map.entry(Items.CHICKEN, new PicnicFood(1, 1)),
            Map.entry(Items.COOKED_CHICKEN, new PicnicFood(6, 7)),
            Map.entry(Items.RABBIT, new PicnicFood(3, 1)),
            Map.entry(Items.COOKED_RABBIT, new PicnicFood(5, 6)),
            Map.entry(Items.COD, new PicnicFood(2, 1)),
            Map.entry(Items.COOKED_COD, new PicnicFood(5, 6)),
            Map.entry(Items.SALMON, new PicnicFood(2, 1)),
            Map.entry(Items.COOKED_SALMON, new PicnicFood(6, 9)),
            Map.entry(Items.TROPICAL_FISH, new PicnicFood(1, 1)),
            Map.entry(Items.BREAD, new PicnicFood(5, 6)),
            Map.entry(Items.COOKIE, new PicnicFood(2, 1)),
            Map.entry(Items.CAKE, new PicnicFood(14, 14)),
            Map.entry(Items.PUMPKIN_PIE, new PicnicFood(8, 5)));

    /** BarbedWire's upstream entity whitelist. */
    private static final Set<EntityType<?>> WIRE_ENTITIES = Set.of(
            EntityTypes.ARROW, EntityTypes.BLAZE, EntityTypes.CAVE_SPIDER,
            EntityTypes.CREEPER, EntityTypes.DRAGON_FIREBALL, EntityTypes.DROWNED,
            EntityTypes.ELDER_GUARDIAN, EntityTypes.ENDER_DRAGON, EntityTypes.ENDERMAN,
            EntityTypes.ENDERMITE, EntityTypes.EVOKER, EntityTypes.FIREBALL,
            EntityTypes.GHAST, EntityTypes.GIANT, EntityTypes.GUARDIAN,
            EntityTypes.HOGLIN, EntityTypes.HUSK, EntityTypes.ILLUSIONER,
            EntityTypes.MAGMA_CUBE, EntityTypes.PHANTOM, EntityTypes.PIGLIN,
            EntityTypes.PIGLIN_BRUTE, EntityTypes.PILLAGER, EntityTypes.RAVAGER,
            EntityTypes.SHULKER, EntityTypes.SHULKER_BULLET, EntityTypes.SILVERFISH,
            EntityTypes.SKELETON, EntityTypes.SLIME, EntityTypes.SMALL_FIREBALL,
            EntityTypes.SPIDER, EntityTypes.STRAY, EntityTypes.VEX,
            EntityTypes.VINDICATOR, EntityTypes.WARDEN, EntityTypes.WITCH,
            EntityTypes.WITHER, EntityTypes.WITHER_SKELETON, EntityTypes.WITHER_SKULL,
            EntityTypes.ZOGLIN, EntityTypes.ZOMBIE, EntityTypes.ZOMBIFIED_PIGLIN);

    /** Item band id -> vanilla effect id written into "Bandaid: " lore. */
    private static final Map<String, String> BAND_EFFECTS = Map.of(
            ITEM_BAND_HASTE, "haste",
            ITEM_BAND_HEALTH, "health_boost");

    private static final int BAND_EFFECT_DURATION = 300; // 15s, amplifier 1
    private static final int BAND_APPLY_TICKS = 30;   // upstream MachineRecipe(30)
    private static final int BAND_REMOVE_TICKS = 60;  // upstream MachineRecipe(60)
    private static final int WIRELESS_POINT_RATE = 1024;
    private static final int WIRELESS_POINT_CAPACITY = 5120;
    private static final int WIRELESS_ITEM_COST = 8;

    @Override
    public void onInitialize() {
        register();
    }

    /** Registers this addon-only mechanic when wired as a Fabric entrypoint. */
    public static void register() {
        loadConfiguration();
        // Handle tools before Electric opens the machine menu.
        var phase = Identifier.fromNamespaceAndPath("slimefun", "dynatech_tools");
        UseBlockCallback.EVENT.addPhaseOrdering(phase, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(phase, DynaTechMechanics::useTool);
        DynaTechAutomation.register();
        UseBlockCallback.EVENT.register(DynaTechMechanics::onUseBlock);
        UseItemCallback.EVENT.register(DynaTechMechanics::onUseItem);
        AttackBlockCallback.EVENT.register(DynaTechMechanics::onAttackBlock);
        ServerTickEvents.END_SERVER_TICK.register(DynaTechMechanics::tick);
    }

    private static void loadConfiguration() {
        if (SlimefunData.items == null || !SlimefunData.items.has(ITEM_ID)) {
            return;
        }
        JsonObject item = SlimefunData.items.getAsJsonObject(ITEM_ID);
        if (!item.has("dyna_liquid_tank")) {
            return;
        }
        JsonObject tank = item.getAsJsonObject("dyna_liquid_tank");
        capacity = tank.has("capacity") ? tank.get("capacity").getAsInt() : DEFAULT_CAPACITY;
        unit = tank.has("unit") ? tank.get("unit").getAsInt() : DEFAULT_UNIT;
        if (capacity < DEFAULT_UNIT || unit < 1 || unit > capacity) {
            capacity = DEFAULT_CAPACITY;
            unit = DEFAULT_UNIT;
            SlimefunMod.LOGGER.warn("DynaTech Liquid Tank has invalid capacity/unit; using defaults");
        }
    }

    // ================= interactions =================

    private static InteractionResult useTool(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!(player instanceof ServerPlayer sp) || player.isSpectator()) return InteractionResult.PASS;
        ItemStack held = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(held);
        BlockPos pos = hit.getBlockPos();
        if (WIRELESS_ENERGY_POINT.equals(id) || WIRELESS_ITEM_OUTPUT.equals(id)) {
            return onAttackBlock(player, level, hand, pos, hit.getDirection());
        }
        if (!BINDER.equals(id) && !DynaTechAutomation.isUpgrade(id)) return InteractionResult.PASS;
        String target = SlimefunBlocks.idAt(level, pos);
        if (target == null || !usable(player, level, id) || !usable(player, level, target)) return InteractionResult.FAIL;
        String key = Electric.posKey(dimKey(level), pos);
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        if (!BINDER.equals(id)) return DynaTechAutomation.install(storage, key, target, id, held, hit.getDirection());
        if (!TESSERACT.equals(target)) return InteractionResult.FAIL;
        if (!player.isShiftKeyDown()) {
            upsertLoreLine(held, LOCATION_LORE_PREFIX, LOCATION_LORE_PREFIX + key);
        } else {
            String source = locationLore(held);
            if (source.equals(key) || !TESSERACT.equals(storage.blockMap().get(source))) return InteractionResult.FAIL;
            storage.machineState(key).putString(PAIR, source);
            storage.touchMachines();
            sp.sendSystemMessage(Component.literal("Tesseract Connected!"));
        }
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }

        ItemStack held = player.getItemInHand(hand);
        String heldId = SlimefunItems.idOf(held);

        // Bound wireless blocks remember their link through placement.
        if ((WIRELESS_ENERGY_POINT.equals(heldId) || WIRELESS_ITEM_OUTPUT.equals(heldId))
                && !locationLore(held).isEmpty() && usable(player, level, heldId)) {
            PENDING_BINDS.add(new PendingBind(
                    level.dimension().identifier().toString(),
                    hit.getBlockPos().immutable(),
                    hit.getBlockPos().relative(hit.getDirection()),
                    heldId, locationLore(held), level.getServer().getTickCount() + 1));
            return InteractionResult.PASS;
        }

        if (heldId != null && UNPLACEABLE.contains(heldId)) {
            if (!usable(player, level, heldId)) {
                return InteractionResult.FAIL;
            }
            // Handled use actions on block faces too; never place these heads/blocks.
            if (ANGEL_GEM.equals(heldId)) {
                useAngelGem(serverPlayer, hand);
            } else if (DIMENSIONAL_HOME.equals(heldId)) {
                useDimensionalHome(serverPlayer, hand);
            } else if (PICNIC_BASKET.equals(heldId) || SOULBOUND_PICNIC.equals(heldId)) {
                // Picnic baskets open on any right-click upstream.
                Backpacks.open(serverPlayer, held);
            }
            return InteractionResult.FAIL;
        }

        if (!ITEM_ID.equals(heldId)) {
            return InteractionResult.PASS;
        }
        if (!usable(player, level, ITEM_ID)) {
            return InteractionResult.FAIL;
        }

        TankContents contents = contents(held);
        String fluid = contents.fluid();
        int amount = contents.amount();
        BlockPos clicked = hit.getBlockPos();

        if (player.isShiftKeyDown()) {
            BlockPos destination = clicked.relative(hit.getDirection());
            if (amount < unit || !isSupportedFluid(fluid)
                    || !level.getFluidState(clicked).isEmpty()
                    || !level.getBlockState(destination).isAir()
                    || (fluid.equals("water") && level.dimension() == Level.NETHER)) {
                return InteractionResult.FAIL;
            }
            if (!(level instanceof ServerLevel serverLevel)) {
                return InteractionResult.FAIL;
            }

            if (!serverLevel.setBlockAndUpdate(destination, fluidBlock(fluid))) {
                return InteractionResult.FAIL;
            }
            amount -= unit;
            if (amount == 0) {
                fluid = "";
            }
            writeSingleTank(serverPlayer, hand, held, fluid, amount);
            return InteractionResult.SUCCESS;
        }

        if (amount + unit > capacity || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.FAIL;
        }
        var state = level.getBlockState(clicked);
        String foundFluid = state.is(Blocks.WATER) ? "water"
                : state.is(Blocks.LAVA) ? "lava" : "";
        if (foundFluid.isEmpty()
                || !state.getFluidState().isSource()
                || (!fluid.isEmpty() && !fluid.equals(foundFluid))) {
            // Do not fall through to vanilla bucket behavior: that would
            // replace the BUCKET base item and lose the Slimefun marker.
            return InteractionResult.FAIL;
        }

        if (!serverLevel.setBlockAndUpdate(clicked, Blocks.AIR.defaultBlockState())) {
            return InteractionResult.FAIL;
        }
        writeSingleTank(serverPlayer, hand, held, foundFluid, amount + unit);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        String id = SlimefunItems.idOf(player.getItemInHand(hand));
        if (id == null || !usable(player, level, id)) {
            return InteractionResult.PASS;
        }
        if (ANGEL_GEM.equals(id)) {
            useAngelGem(serverPlayer, hand);
            return InteractionResult.CONSUME;
        }
        if (DIMENSIONAL_HOME.equals(id)) {
            useDimensionalHome(serverPlayer, hand);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    /**
     * Wireless binding: accept both upstream right-click and legacy punch.
     * The bound location is stored in visible item lore and
     * copied into machineState when the block is placed.
     */
    private static InteractionResult onAttackBlock(
            Player player, Level level, InteractionHand hand, BlockPos pos,
            net.minecraft.core.Direction direction) {
        if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        String heldId = SlimefunItems.idOf(player.getItemInHand(hand));
        String targetId = SlimefunBlocks.idAt(level, pos);
        boolean energyLink = WIRELESS_ENERGY_POINT.equals(heldId)
                && WIRELESS_ENERGY_BANK.equals(targetId);
        boolean itemLink = WIRELESS_ITEM_OUTPUT.equals(heldId)
                && WIRELESS_ITEM_INPUT.equals(targetId);
        if (!energyLink && !itemLink) {
            return InteractionResult.PASS;
        }
        if (player.isSpectator() || !usable(player, level, heldId) || !usable(player, level, targetId)) {
            return InteractionResult.FAIL;
        }
        String key = dimKey(level) + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
        ItemStack held = player.getItemInHand(hand);
        upsertLoreLine(held, LOCATION_LORE_PREFIX, LOCATION_LORE_PREFIX + key);
        serverPlayer.sendSystemMessage(Component.literal("Bound to "
                + (energyLink ? "Wireless Energy Bank" : "Wireless Item Input")
                + " at " + key));
        return InteractionResult.SUCCESS;
    }

    private static boolean usable(Player player, Level level, String id) {
        return Addons.isEnabled("dynatech")
                && Researches.isUnlocked(player, id)
                && !SlimefunItems.disabledFor(level.getServer(), id);
    }

    // ================= Angel Gem =================

    /** Upstream AngelGem.onRightClick: sneak resets to 0.1, else cycle +0.1→1.0. */
    private static void useAngelGem(ServerPlayer p, InteractionHand hand) {
        ItemStack gem = p.getItemInHand(hand);
        var abilities = p.getAbilities();
        if (p.isShiftKeyDown()) {
            abilities.flying = false;
            abilities.mayfly = false;
            p.fallDistance = 0f;
        }
        float speed;
        if (!abilities.mayfly) {
            abilities.mayfly = true;
            speed = 0.1f;
        } else {
            speed = gemFlySpeed(gem);
            // has-max-flight-speed defaults false upstream: cycle up to 1.0 then wrap.
            speed = speed < 1.0f ? speed + 0.1f : 0.1f;
        }
        // Upstream setFlySpeed rounds to one decimal place.
        speed = new BigDecimal(Float.toString(speed))
                .setScale(1, RoundingMode.DOWN).floatValue();
        abilities.setFlyingSpeed(speed);
        p.onUpdateAbilities();
        upsertLoreLine(gem, FLIGHT_LORE, FLIGHT_LORE + (abilities.mayfly ? "Enabled" : "Disabled"));
        upsertLoreLine(gem, SPEED_LORE, SPEED_LORE + speed);
        GEM_FLIGHT.add(p.getUUID());
    }

    private static float gemFlySpeed(ItemStack gem) {
        String value = loreValue(gem, SPEED_LORE);
        if (!value.isEmpty()) {
            try {
                return Float.parseFloat(value);
            } catch (NumberFormatException ignored) {
            }
        }
        return 0.1f;
    }

    /** AngelGem drop/inventory-click equivalents: no gem left -> flight revoked. */
    private static void sweepGemFlight(MinecraftServer server) {
        if (GEM_FLIGHT.isEmpty()) {
            return;
        }
        for (UUID uuid : new ArrayList<>(GEM_FLIGHT)) {
            ServerPlayer p = server.getPlayerList().getPlayer(uuid);
            if (p == null || p.isCreative() || p.isSpectator()) {
                GEM_FLIGHT.remove(uuid);
                continue;
            }
            if (inventoryContains(p, ANGEL_GEM) && usable(p, p.level(), ANGEL_GEM)) {
                continue;
            }
            var abilities = p.getAbilities();
            abilities.flying = false;
            abilities.mayfly = false;
            abilities.setFlyingSpeed(0.1f);
            p.fallDistance = 0f;
            p.onUpdateAbilities();
            GEM_FLIGHT.remove(uuid);
        }
    }

    private static boolean inventoryContains(ServerPlayer p, String sfId) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (sfId.equals(SlimefunItems.idOf(p.getInventory().getItem(i)))) {
                return true;
            }
        }
        return false;
    }

    // ================= Dimensional Home =================

    /**
     * Upstream DimensionalHome teleports to a private dimension cell keyed by a
     * chunk id stored on the item. The port binds the home position directly
     * (visible lore): sneak or first click binds; click teleports there;
     * clicking again while at home returns to the respawn point.
     */
    /**
     * Upstream DimensionalHome (DynaTech items/tools/DimensionalHome.java): the item
     * carries a visible "CHUNK ID: <id>" lore line; first use assigns the next
     * incrementing id (persisted in config/slimefun/dimhome.json, upstream uses
     * plugins/DynaTech/current-chunk-highest.yml). Right-click outside the
     * dimensionalhome world teleports to the private chunk at (16*id+8, 65, 8);
     * right-click inside teleports back to the respawn point or overworld spawn.
     * The dimension is a void world; each chunk is a private room — bedrock floor
     * at y=59, barrier walls on chunk edges up to the barrier ceiling at y=180 —
     * generated lazily on first visit (upstream bakes it into the chunk generator;
     * same visible result, documented deviation).
     */
    private static void useDimensionalHome(ServerPlayer p, InteractionHand hand) {
        ItemStack home = p.getItemInHand(hand);
        int chunkKey = chunkIdOf(home);
        if (chunkKey <= 0) {
            int id = nextChunkId(p.level().getServer());
            upsertLoreLine(home, CHUNK_ID_PREFIX, CHUNK_ID_PREFIX + id);
            p.sendSystemMessage(Component.literal("Dimensional Home assigned chunk " + id));
            return;
        }
        MinecraftServer server = p.level().getServer();
        ServerLevel dimHome = null;
        if (server != null) {
            for (ServerLevel lvl : server.getAllLevels()) {
                if (lvl.dimension().identifier().getPath().equals("dimensionalhome")) {
                    dimHome = lvl;
                    break;
                }
            }
        }
        boolean inside = p.level() == dimHome;
        if (!inside) {
            if (dimHome == null) {
                p.sendSystemMessage(Component.literal("The dimensional home world is not available."));
                return;
            }
            int x = 16 * chunkKey + 8;
            generateHomeChunk(dimHome, chunkKey);
            p.teleportTo(dimHome, x + 0.0, 65, 8, Set.of(), p.getYRot(), p.getXRot(), true);
        } else {
            // upstream: respawn location if set, otherwise overworld spawn
            if (p.getRespawnConfig() != null) {
                p.teleport(p.findRespawnPositionAndUseSpawnBlock(true, TeleportTransition.DO_NOTHING));
            } else {
                ServerLevel overworld = server.overworld();
                BlockPos spawn = overworld.getRespawnData().pos();
                p.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                        Set.of(), p.getYRot(), p.getXRot(), true);
            }
        }
    }

    private static final String CHUNK_ID_PREFIX = "CHUNK ID: ";

    static int chunkIdOf(ItemStack home) {
        for (Component line : home.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(CHUNK_ID_PREFIX)) {
                try {
                    return Integer.parseInt(text.substring(CHUNK_ID_PREFIX.length()).trim());
                } catch (NumberFormatException ignored) {
                    // template line "<id>" or other non-numeric: keep scanning
                }
            }
        }
        return 0;
    }

    /** Upstream DimensionalHomeDimension chunk layout: bedrock floor y=59,
     *  barrier walls on chunk edges y=60-179, barrier ceiling y=180. Idempotent. */
    static void generateHomeChunk(ServerLevel level, int chunkKey) {
        int baseX = 16 * chunkKey;
        // floor across the whole chunk at y=59 (upstream setRegion 59..60)
        boolean floorDone = level.getBlockState(new BlockPos(baseX + 8, 59, 8)).is(Blocks.BEDROCK);
        if (floorDone) {
            return;
        }
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                level.setBlockAndUpdate(new BlockPos(baseX + x, 59, z), Blocks.BEDROCK.defaultBlockState());
            }
        }
        // walls on the x=0 / z=0 edges of this chunk and the far edges shared with
        // the next chunk (upstream writes edge columns per chunk; the net effect is
        // a fully enclosed room per chunk because neighbours share edges)
        for (int y = 60; y < 180; y++) {
            for (int z = 0; z < 16; z++) {
                level.setBlockAndUpdate(new BlockPos(baseX, y, z), Blocks.BARRIER.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(baseX + 15, y, z), Blocks.BARRIER.defaultBlockState());
            }
            for (int x = 0; x < 16; x++) {
                level.setBlockAndUpdate(new BlockPos(baseX + x, y, 0), Blocks.BARRIER.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(baseX + x, y, 15), Blocks.BARRIER.defaultBlockState());
            }
        }
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                level.setBlockAndUpdate(new BlockPos(baseX + x, 180, z), Blocks.BARRIER.defaultBlockState());
            }
        }
    }

    private static int nextChunkId(MinecraftServer server) {
        java.io.File dir = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("config/slimefun").toFile();
        java.io.File file = new java.io.File(dir, "dimhome.json");
        int current = 0;
        try {
            if (file.isFile()) {
                com.google.gson.JsonObject obj = com.google.gson.JsonParser.parseString(
                        java.nio.file.Files.readString(file.toPath())).getAsJsonObject();
                current = obj.has("highest") ? obj.get("highest").getAsInt() : 0;
            }
        } catch (Exception ignored) {
        }
        int next = current + 1;
        try {
            dir.mkdirs();
            com.google.gson.JsonObject obj = new com.google.gson.JsonObject();
            obj.addProperty("highest", next);
            java.nio.file.Files.writeString(file.toPath(), obj.toString());
        } catch (Exception ignored) {
        }
        return next;
    }

    // ================= ticking =================

    private static void tick(MinecraftServer server) {
        long tick = server.getTickCount();
        resolvePendingBinds(server, tick);
        if (tick % Electric.TICK_INTERVAL == 0) {
            DynaTechAutomation.tick(server);
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                feedFromPicnicBaskets(server, p);
                applyItemBands(p);
            }
        }
        if (tick % 20 == 0) {
            sweepGemFlight(server);
        }
    }

    private static void resolvePendingBinds(MinecraftServer server, long tick) {
        if (PENDING_BINDS.isEmpty()) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        for (PendingBind pending : new ArrayList<>(PENDING_BINDS)) {
            if (pending.expiresTick() < tick) {
                PENDING_BINDS.remove(pending);
                continue;
            }
            for (BlockPos pos : List.of(pending.a(), pending.b())) {
                String key = pending.dim() + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
                if (pending.sfId().equals(blocks.get(key))) {
                    String field = WIRELESS_ENERGY_POINT.equals(pending.sfId())
                            ? "wireless-location" : "wireless-input-location";
                    storage.machineState(key).putString(field, pending.location());
                    storage.touchMachines();
                    PENDING_BINDS.remove(pending);
                    break;
                }
            }
        }
    }

    static void tickMachines(MinecraftServer server) {
        SlimefunStorage storage = SlimefunStorage.get(server);
        Map<String, String> blocks = storage.blockMap();
        Set<String> bubbleKeys = new HashSet<>();
        Map<UUID, String> poweredBubbleCoverage = new HashMap<>();
        Set<UUID> lostBubbleFlight = new HashSet<>();
        java.util.List<Map.Entry<String, String>> tickedBlocks = new java.util.ArrayList<>();
        for (String tid : TICKED) {
            for (String key : storage.keysWithId(tid)) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                tickedBlocks.add(Map.entry(key, tid));
            }
        }
        for (Map.Entry<String, String> entry : tickedBlocks) {
            String id = entry.getValue();
            if (!Addons.isEnabled("dynatech")
                    || SlimefunItems.disabledFor(server, id)
                    || SlimefunCommands.tickSkipped(entry.getKey())) {
                continue;
            }
            ServerLevel level = levelFor(server, entry.getKey());
            if (level == null) {
                continue;
            }
            BlockPos pos = Electric.blockPos(entry.getKey());
            if (!level.hasChunkAt(pos) || !id.equals(SlimefunBlocks.idAt(level, pos))) {
                continue;
            }
            String key = entry.getKey();
            CompoundTag state = storage.machineState(key);
            switch (id) {
                case WEATHER_CONTROLLER -> tickWeather(storage, key, level, state);
                case COAL_COKE_OVEN -> tickCokeOven(level, pos, state);
                case ANTIGRAVITY_BUBBLE -> {
                    tickBubble(server, storage, key, level, pos, state, poweredBubbleCoverage, lostBubbleFlight);
                    bubbleKeys.add(key);
                }
                case POTION_SPRINKLER -> tickSprinkler(storage, key, level, pos, state);
                case BARBED_WIRE -> tickBarbedWire(storage, key, level, pos, state);
                case WIRELESS_CHARGER -> tickWirelessCharger(storage, key, level, pos, state);
                case BANDAID_MANAGER -> tickBandaidManager(storage, blocks, key, state);
                case WIRELESS_ENERGY_POINT, TESSERACT -> tickWirelessPoint(storage, blocks, key, level, state, TESSERACT.equals(id));
                case WIRELESS_ITEM_OUTPUT -> tickWirelessItemOutput(storage, blocks, key, state);
                default -> { }
            }
            storage.touchMachines();
        }
        // Bubble/flight cleanup when a machine is broken or the addon toggled off.
        for (Map.Entry<String, Set<UUID>> e : new HashMap<>(BUBBLES).entrySet()) {
            if (!bubbleKeys.contains(e.getKey())) {
                lostBubbleFlight.addAll(e.getValue());
                BUBBLES.remove(e.getKey());
            }
        }
        for (UUID uuid : lostBubbleFlight) {
            String coveringBubble = poweredBubbleCoverage.get(uuid);
            if (coveringBubble == null) {
                revokeFlight(server, uuid);
            } else {
                BUBBLES.get(coveringBubble).add(uuid);
            }
        }
        for (String key : new HashSet<>(SPRINKLERS.keySet())) {
            if (!POTION_SPRINKLER.equals(blocks.get(key))) {
                SPRINKLERS.remove(key);
            }
        }
    }

    // ---------------- Coal Coke Oven ----------------

    /**
     * Upstream CokeOvenController: a 3x3x3 mud-brick multiblock with the controller
     * embedded, an input barrel and an output barrel in the middle ring. One coal
     * becomes one coal coke after 160 machine ticks (80 s). Deviation: the port has
     * no facing data, so any horizontal orientation of the barrel pair is accepted
     * and the shell check counts mud bricks in the 3x3x3 instead of validating the
     * exact rotated pattern.
     */
    private static void tickCokeOven(ServerLevel level, BlockPos pos, CompoundTag state) {
        int bricks = 0;
        net.minecraft.world.level.block.entity.BarrelBlockEntity input = null;
        net.minecraft.world.level.block.entity.BarrelBlockEntity output = null;
        java.util.List<net.minecraft.world.level.block.entity.BarrelBlockEntity> barrels = new java.util.ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) {
                        continue;
                    }
                    var bs = level.getBlockState(pos.offset(dx, dy, dz));
                    if (bs.is(net.minecraft.world.level.block.Blocks.MUD_BRICKS)) {
                        bricks++;
                    }
                    if (dy == 1 && bs.is(net.minecraft.world.level.block.Blocks.BARREL)
                            && level.getBlockEntity(pos.offset(dx, dy, dz)) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity barrel) {
                        barrels.add(barrel);
                    }
                }
            }
        }
        if (bricks < 20 || barrels.size() < 2) {
            state.remove("cokeProgress");
            return;
        }
        input = barrels.get(0);
        output = barrels.get(1);
        int progress = state.getIntOr("cokeProgress", -1);
        if (progress < 0) {
            // find coal in the input barrel; upstream consumes at recipe start
            for (int slot = 0; slot < input.getContainerSize(); slot++) {
                net.minecraft.world.item.ItemStack stack = input.getItem(slot);
                if (stack.is(net.minecraft.world.item.Items.COAL)) {
                    stack.shrink(1);
                    input.setChanged();
                    state.putInt("cokeProgress", 160);
                    return;
                }
            }
            return;
        }
        progress--;
        if (progress <= 0) {
            state.remove("cokeProgress");
            net.minecraft.world.item.ItemStack coke = SlimefunItems.stack("DYNATECH_COAL_COKE");
            if (coke.isEmpty()) {
                return;
            }
            for (int slot = 0; slot < output.getContainerSize(); slot++) {
                net.minecraft.world.item.ItemStack existing = output.getItem(slot);
                if (existing.isEmpty()) {
                    output.setItem(slot, coke.copy());
                    output.setChanged();
                    return;
                }
                if (net.minecraft.world.item.ItemStack.isSameItemSameComponents(existing, coke)
                        && existing.getCount() < existing.getMaxStackSize()) {
                    existing.grow(1);
                    output.setChanged();
                    return;
                }
            }
            // no room: drop at the controller, upstream drops overflow naturally
            var drop = new net.minecraft.world.entity.item.ItemEntity(level,
                    pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5, coke.copy());
            level.addFreshEntity(drop);
        } else {
            state.putInt("cokeProgress", progress);
        }
    }

    // ---------------- Weather Controller ----------------

    /**
     * Upstream WeatherController: slot item picks the weather — SUNFLOWER clear,
     * LILAC rain, CREEPER_HEAD thunder (1200 ticks). Draws its consumption each
     * tick while powered; the key item is not consumed.
     */
    private static void tickWeather(SlimefunStorage storage, String key, ServerLevel level, CompoundTag state) {
        int cost = Electric.machine(WEATHER_CONTROLLER).energy();
        if (!takeTickerCharge(storage, key, state, cost) || storage.charge(key) < cost) return;
        ListTag inv = state.getListOrEmpty("in");
        ItemStack catalyst = ItemStack.EMPTY;
        for (int slot = 0; slot < MachineMenu.inputSlotsFor(WEATHER_CONTROLLER); slot++) {
            ItemStack stack = Electric.decodeStack(inv.getCompoundOrEmpty(slot));
            if (stack.is(Items.SUNFLOWER) || stack.is(Items.LILAC) || stack.is(Items.CREEPER_HEAD)) {
                catalyst = stack;
                break;
            }
        }
        WeatherData weather = level.getWeatherData();
        if (catalyst.is(Items.SUNFLOWER) && (weather.isRaining() || weather.isThundering())) {
            weather.setClearWeatherTime(1200);
            weather.setRainTime(0);
            weather.setThunderTime(0);
            weather.setRaining(false);
            weather.setThundering(false);
        } else if (catalyst.is(Items.LILAC) && !weather.isRaining()) {
            weather.setClearWeatherTime(0);
            weather.setRaining(true);
            weather.setRainTime(1200);
        } else if (catalyst.is(Items.CREEPER_HEAD) && (!weather.isRaining() || !weather.isThundering())) {
            weather.setClearWeatherTime(0);
            weather.setRainTime(weather.isRaining() ? Math.max(1200, weather.getRainTime()) : 1200);
            weather.setRaining(true);
            weather.setThundering(true);
            weather.setThunderTime(1200);
        } else {
            return;
        }
        weather.setDirty();
        storage.setCharge(key, storage.charge(key) - cost);
    }

    // ---------------- Antigravity Bubble ----------------

    /** Upstream AntigravityBubble.tick: 16-box creative flight while powered. */
    private static void tickBubble(MinecraftServer server, SlimefunStorage storage, String key,
            ServerLevel level, BlockPos pos, CompoundTag state,
            Map<UUID, String> poweredBubbleCoverage, Set<UUID> lostBubbleFlight) {
        boolean powered = takeTickerCharge(storage, key, state, Electric.machine(ANTIGRAVITY_BUBBLE).energy());
        if (!powered && !BUBBLES.containsKey(key)) return;
        Set<UUID> granted = BUBBLES.computeIfAbsent(key, k -> new HashSet<>());
        List<Player> nearby = level.getEntitiesOfClass(Player.class, new AABB(pos).inflate(16));
        for (Player entity : nearby) {
            if (!powered || !(entity instanceof ServerPlayer p) || p.isCreative() || p.isSpectator()) {
                continue;
            }
            poweredBubbleCoverage.putIfAbsent(p.getUUID(), key);
            if (p.getAbilities().mayfly) continue;
            granted.add(p.getUUID());
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
        }
        for (UUID uuid : new HashSet<>(granted)) {
            ServerPlayer p = server.getPlayerList().getPlayer(uuid);
            if (p == null || !nearby.contains(p)) {
                granted.remove(uuid);
                lostBubbleFlight.add(uuid);
            }
        }
    }

    private static void revokeFlight(MinecraftServer server, UUID uuid) {
        ServerPlayer p = server.getPlayerList().getPlayer(uuid);
        if (p == null || p.isCreative() || p.isSpectator()) {
            return;
        }
        p.getAbilities().flying = false;
        p.getAbilities().mayfly = false;
        p.fallDistance = 0f;
        p.onUpdateAbilities();
    }

    // ---------------- Potion Sprinkler ----------------

    /**
     * Upstream PotionSprinkler: entities within 10 blocks get the potion's
     * first effect; entities already treated are skipped until their effects
     * expire; one potion item is consumed every >8 applications.
     */
    private static void tickSprinkler(SlimefunStorage storage, String key, ServerLevel level,
            BlockPos pos, CompoundTag state) {
        int cost = Electric.machine(POTION_SPRINKLER).energy();
        if (!takeTickerCharge(storage, key, state, cost) || storage.charge(key) < cost) return;
        Set<UUID> applied = SPRINKLERS.computeIfAbsent(key, k -> new HashSet<>());

        ListTag inv = state.getListOrEmpty("in");
        for (int slot = 0; slot < MachineMenu.inputSlotsFor(POTION_SPRINKLER); slot++) {
            ItemStack potion = Electric.decodeStack(inv.getCompoundOrEmpty(slot));
            MobEffectInstance effect = sprinklerEffect(potion);
            if (effect == null) continue;
            for (LivingEntity entity : level.getEntitiesOfClass(
                    LivingEntity.class, new AABB(pos).inflate(10))) {
                if (applied.add(entity.getUUID())) {
                    entity.addEffect(new MobEffectInstance(effect));
                    sprinklerApplications++;
                }
            }
            if (sprinklerApplications > 8) {
                potion.shrink(1);
                writeSlot(inv, slot, potion);
                state.put("in", inv);
                sprinklerApplications = 0;
            }
            break;
        }
        // Upstream drops entities from the set once their effects wear off.
        for (UUID uuid : new HashSet<>(applied)) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof LivingEntity living && living.getActiveEffects().isEmpty()) {
                applied.remove(uuid);
            }
        }
    }

    private static MobEffectInstance sprinklerEffect(ItemStack potion) {
        if (!potion.is(Items.POTION)) return null;
        var contents = potion.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        var base = contents.potion();
        if (base.isPresent() && !base.get().value().getEffects().isEmpty()) {
            var type = base.get();
            var effect = type.value().getEffects().getFirst().getEffect();
            int duration = hasPotionVariant(type, "long_") ? 3600 : 9600;
            int amplifier = hasPotionVariant(type, "strong_") ? 0 : 1;
            return new MobEffectInstance(effect, duration, amplifier);
        }
        return contents.customEffects().isEmpty() ? null : contents.customEffects().getFirst();
    }

    private static boolean hasPotionVariant(net.minecraft.core.Holder<net.minecraft.world.item.alchemy.Potion> potion,
            String prefix) {
        return potion.unwrapKey().map(key -> key.identifier())
                .map(id -> BuiltInRegistries.POTION.containsKey(
                        Identifier.fromNamespaceAndPath(id.getNamespace(), prefix + id.getPath())))
                .orElse(false);
    }

    // ---------------- Barbed Wire ----------------

    /**
     * Upstream BarbedWire.tick: whitelisted hostile entities inside a 9-block
     * box get their velocity set to (wire - entity) normalized * 10, yanking
     * them onto the wire.
     */
    private static void tickBarbedWire(SlimefunStorage storage, String key, ServerLevel level,
            BlockPos pos, CompoundTag state) {
        if (!takeTickerCharge(storage, key, state, Electric.machine(BARBED_WIRE).energy())) return;
        Vec3 center = Vec3.atLowerCornerOf(pos);
        for (Entity entity : level.getEntitiesOfClass(Entity.class, new AABB(pos).inflate(9))) {
            if (!WIRE_ENTITIES.contains(entity.getType())) {
                continue;
            }
            Vec3 launch = center.subtract(entity.position()).normalize().scale(10);
            if (Double.isFinite(launch.x) && Double.isFinite(launch.y) && Double.isFinite(launch.z)) {
                entity.setDeltaMovement(launch);
            } else {
                entity.setDeltaMovement(Vec3.ZERO);
            }
            entity.needsSync = true;
        }
    }

    // ---------------- Wireless Charger ----------------

    /**
     * Upstream WirelessCharger: every chargeable item in the inventories of
     * players within 16 blocks gains 16 J per tick, paid from the machine's
     * local buffer.
     */
    private static void tickWirelessCharger(SlimefunStorage storage, String key, ServerLevel level,
            BlockPos pos, CompoundTag state) {
        int cost = Electric.machine(WIRELESS_CHARGER).energy();
        Vec3 center = Vec3.atLowerCornerOf(pos);
        int charge = storage.charge(key);
        if (charge < cost) {
            state.putBoolean("powered", false);
            return;
        }
        boolean worked = false;
        for (Player entity : level.players()) {
            if (!(entity instanceof ServerPlayer p)
                    || p.distanceToSqr(center) > 16.0 * 16.0) {
                continue;
            }
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack item = p.getInventory().getItem(i);
                float capacity = ItemCharge.capacityOf(item);
                if (capacity <= 0) capacity = Gadgets.capacity(item);
                float current = Gadgets.charge(item);
                if (current < capacity) {
                    ItemCharge.setCharge(item, Math.min(current + cost, capacity), capacity);
                    charge = Math.max(0, charge - cost);
                    worked = true;
                }
            }
        }
        if (worked) storage.setCharge(key, charge);
        state.putBoolean("powered", worked);
    }

    // ---------------- Bandaid Manager / Item Bands ----------------

    /**
     * Upstream BandaidManager: input[0]=target item, input[1]=item band ->
     * banded output (30 recipe ticks); banded item alone -> cleaned item plus
     * the band back (60 ticks). The band's effect is stored as visible lore.
     */
    private static void tickBandaidManager(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state) {
        ListTag inv = state.getListOrEmpty("in");
        ItemStack target = inv.size() > 0 ? Electric.decodeStack(inv.getCompoundOrEmpty(0))
                : ItemStack.EMPTY;
        ItemStack band = inv.size() > 1 ? Electric.decodeStack(inv.getCompoundOrEmpty(1))
                : ItemStack.EMPTY;
        String bandId = band.isEmpty() ? null : SlimefunItems.idOf(band);
        String bandEffect = bandId != null ? BAND_EFFECTS.get(bandId) : null;

        int mode = state.getIntOr("band_mode", 0);
        if (mode == 0) {
            if (!target.isEmpty() && bandEffect != null && bandEffectOf(target).isEmpty()) {
                mode = 1;
            } else if (!target.isEmpty() && !bandEffectOf(target).isEmpty() && band.isEmpty()) {
                mode = 2;
            }
            if (mode == 0) {
                state.putBoolean("powered", false);
                return;
            }
            state.putInt("band_mode", mode);
            state.putInt("progress", 0);
        }

        if (!drain(storage, blocks, key, energy(BANDAID_MANAGER, 48))) {
            state.putBoolean("powered", false);
            return;
        }
        state.putBoolean("powered", true);
        int needed = mode == 1 ? BAND_APPLY_TICKS : BAND_REMOVE_TICKS;
        int progress = state.getIntOr("progress", 0) + 1;
        state.putInt("progress_max", needed);
        if (progress < needed) {
            state.putInt("progress", progress);
            return;
        }
        state.putInt("progress", 0);
        state.putInt("band_mode", 0);

        if (mode == 1) {
            // Re-validate: inputs must still be present.
            if (target.isEmpty() || bandEffect == null) {
                return;
            }
            ItemStack result = target.copyWithCount(1);
            upsertLoreLine(result, BAND_LORE_PREFIX, BAND_LORE_PREFIX + bandEffect);
            target.shrink(1);
            band.shrink(1);
            writeSlot(inv, 0, target);
            writeSlot(inv, 1, band);
            state.put("in", inv);
            pushOutput(state, result);
        } else {
            String effect = bandEffectOf(target);
            String resultBand = bandOfEffect(effect);
            if (target.isEmpty() || resultBand == null) {
                return;
            }
            ItemStack result = target.copyWithCount(1);
            upsertLoreLine(result, BAND_LORE_PREFIX, null);
            target.shrink(1);
            writeSlot(inv, 0, target);
            state.put("in", inv);
            pushOutput(state, result);
            ItemStack bandOut = SlimefunItems.get(resultBand) != null
                    ? SlimefunItems.stack(resultBand) : ItemStack.EMPTY;
            if (!bandOut.isEmpty()) {
                pushOutput(state, bandOut);
            }
        }
    }

    /** Upstream ItemBandTask: banded armor + main-hand item grant the effect. */
    private static void applyItemBands(ServerPlayer p) {
        if (!Addons.isEnabled("dynatech")) {
            return;
        }
        for (EquipmentSlot slot : new EquipmentSlot[] {
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.MAINHAND}) {
            String effect = bandEffectOf(p.getItemBySlot(slot));
            if (effect.isEmpty()) {
                continue;
            }
            BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace(effect))
                    .ifPresent(holder -> {
                        p.addEffect(new MobEffectInstance(holder, BAND_EFFECT_DURATION, 1, true, true));
                        // Upstream clamps health after Health Boost so the
                        // boosted max doesn't fake-heal the player.
                        if (effect.equals("health_boost")) {
                            float health = p.getHealth();
                            float max = (float) p.getAttributeValue(
                                    net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                            p.setHealth(Math.min(health, max));
                        }
                    });
        }
    }

    private static String bandEffectOf(ItemStack stack) {
        return loreValue(stack, BAND_LORE_PREFIX);
    }

    private static String bandOfEffect(String effect) {
        for (Map.Entry<String, String> e : BAND_EFFECTS.entrySet()) {
            if (e.getValue().equals(effect)) {
                return e.getKey();
            }
        }
        return null;
    }

    // ---------------- Wireless Energy Point ----------------

    /**
     * Upstream WirelessEnergyPoint.getGeneratedOutput: each tick it pulls up
     * to 1024 J from its bound Wireless Energy Bank into its own buffer. The
     * point is itself a capacitor in the port's net, so its stored charge
     * pools into its local network.
     */
    private static void tickWirelessPoint(SlimefunStorage storage, Map<String, String> blocks,
            String key, ServerLevel level, CompoundTag state, boolean tesseract) {
        String link = state.getStringOr(tesseract ? PAIR : "wireless-location", "");
        String source = tesseract ? TESSERACT : WIRELESS_ENERGY_BANK;
        if (link.equals(key) || !source.equals(blocks.get(link)) || SlimefunItems.disabledFor(level.getServer(), source)) {
            return;
        }
        ServerLevel bankLevel = levelFor(level.getServer(), link);
        if (bankLevel == null || !bankLevel.isLoaded(Electric.blockPos(link))) {
            return;
        }
        if (tesseract) {
            // Upstream EnergyUtils.moveInventoryFromTo moves each occupied input slot
            // on the linked tesseract into a vacant output slot here. Its menus have
            // sixteen input and sixteen output slots.
            ListTag in = storage.machineState(link).getListOrEmpty("in");
            ListTag out = state.getListOrEmpty("out");
            int slot = 0;
            for (int i = 0; i < Math.min(16, in.size()); i++) {
                CompoundTag item = in.getCompoundOrEmpty(i);
                if (item.isEmpty()) continue;
                while (slot < 16 && !out.getCompoundOrEmpty(slot).isEmpty()) slot++;
                if (slot == 16) break;
                if (slot == out.size()) out.add(item);
                else out.set(slot, item);
                in.set(i, new CompoundTag());
                state.put("out", out);
                slot++;
            }
        }
        int bankCharge = storage.charge(link);
        int pointCharge = storage.charge(key);
        int moved = Math.min(WIRELESS_POINT_RATE,
                Math.min(bankCharge, (tesseract ? 65535 : WIRELESS_POINT_CAPACITY) - pointCharge));
        if (moved > 0) {
            storage.setCharge(link, bankCharge - moved);
            storage.setCharge(key, pointCharge + moved);
        }
    }

    // ---------------- Wireless Item Output ----------------

    /**
     * Upstream WirelessItemOutput.sendItemsFromInput: pulls stacks out of the
     * bound input's buffer into its own output for 8 J charged on both ends.
     */
    private static void tickWirelessItemOutput(SlimefunStorage storage, Map<String, String> blocks,
            String key, CompoundTag state) {
        String link = state.getStringOr("wireless-input-location", "");
        if (link.isEmpty() || !WIRELESS_ITEM_INPUT.equals(blocks.get(link))) {
            state.putBoolean("powered", false);
            return;
        }
        CompoundTag input = storage.machineState(link);
        ListTag inInv = input.getListOrEmpty("in");
        boolean moved = false;
        for (int i = 0; i < inInv.size(); i++) {
            ItemStack stack = Electric.decodeStack(inInv.getCompoundOrEmpty(i));
            if (stack.isEmpty()) {
                continue;
            }
            int sourceCharge = storage.charge(link);
            int destinationCharge = storage.charge(key);
            if (sourceCharge < WIRELESS_ITEM_COST || destinationCharge < WIRELESS_ITEM_COST) {
                break;
            }
            ListTag out = state.getListOrEmpty("out").copy();
            if (Electric.insertOutput(out, stack, 6) > 0) {
                continue;
            }
            storage.setCharge(link, sourceCharge - WIRELESS_ITEM_COST);
            storage.setCharge(key, destinationCharge - WIRELESS_ITEM_COST);
            inInv.set(i, new CompoundTag());
            state.put("out", out);
            moved = true;
        }
        input.put("in", inInv);
        state.putBoolean("powered", moved);
    }

    // ---------------- Picnic Basket ----------------

    /**
     * Upstream PicnicBasketListener: on hunger loss or starvation the last
     * non-empty slot of a carried basket feeds the player if the food fits
     * ({@code foodLevel + nutrition <= 20}), restoring the registered
     * hunger/saturation pair.
     */
    private static void feedFromPicnicBaskets(MinecraftServer server, ServerPlayer p) {
        if (!Addons.isEnabled("dynatech") || p.getFoodData().getFoodLevel() >= 20) {
            return;
        }
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack basket = p.getInventory().getItem(i);
            String id = SlimefunItems.idOf(basket);
            if (!PICNIC_BASKET.equals(id) && !SOULBOUND_PICNIC.equals(id)) {
                continue;
            }
            if (!Researches.isUnlocked(p, id) || SlimefunItems.disabledFor(server, id)) {
                continue;
            }
            if (consumeFood(server, p, basket)) {
                return;
            }
        }
    }

    private static boolean consumeFood(MinecraftServer server, ServerPlayer p, ItemStack basket) {
        SimpleContainer inv = Backpacks.storage(p, basket);
        if (inv == null) {
            return false;
        }
        // Upstream only reads the LAST non-empty slot of the basket; if it is
        // not a usable food (or would overflow 20 hunger) nothing happens.
        int slot = -1;
        for (int i = inv.getContainerSize() - 1; i >= 0; i--) {
            if (!inv.getItem(i).isEmpty()) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            return false;
        }
        ItemStack item = inv.getItem(slot);
        var foodData = p.getFoodData();
        PicnicFood food = PICNIC_FOODS.get(item.getItem());
        if (food != null) {
            if (foodData.getFoodLevel() + food.nutrition() > 20) {
                return false;
            }
            foodData.setFoodLevel(foodData.getFoodLevel() + food.nutrition());
            foodData.setSaturation(Math.min(foodData.getFoodLevel(),
                    foodData.getSaturationLevel() + food.saturation()));
        } else {
            // Upstream registerFood extensibility: any edible item works
            // with its own vanilla nutrition/saturation.
            FoodProperties props = item.get(DataComponents.FOOD);
            if (props == null || foodData.getFoodLevel() + props.nutrition() > 20) {
                return false;
            }
            foodData.eat(props);
        }
        item.shrink(1);
        inv.setItem(slot, item.isEmpty() ? ItemStack.EMPTY : item);
        Backpacks.saveBackpack(p, basket, inv);
        p.playSound(SoundEvents.PLAYER_BURP, 1F, 1F);
        return true;
    }

    // ================= energy network =================

    private static boolean takeTickerCharge(SlimefunStorage storage, String key, CompoundTag state, int cost) {
        int charge = storage.charge(key);
        boolean powered = charge >= cost;
        state.putBoolean("powered", powered);
        if (powered) storage.setCharge(key, charge - cost);
        return powered;
    }

    private static int energy(String id, int fallback) {
        Electric.MachineCfg cfg = Electric.machine(id);
        return cfg != null ? cfg.energy() : fallback;
    }

    /** Drains {@code amount} from the capacitor pool of pos's net. */
    private static boolean drain(SlimefunStorage storage, Map<String, String> blocks,
            String pos, int amount) {
        if (amount <= 0) {
            return true;
        }
        List<String> capacitors = networkCapacitors(blocks, pos);
        int available = 0;
        for (String cap : capacitors) {
            available += storage.charge(cap);
            if (available >= amount) {
                break;
            }
        }
        if (available < amount) {
            return false;
        }
        int remaining = amount;
        for (String cap : capacitors) {
            int charge = storage.charge(cap);
            int used = Math.min(charge, remaining);
            if (used > 0) {
                storage.setCharge(cap, charge - used);
                remaining -= used;
            }
            if (remaining == 0) {
                break;
            }
        }
        return true;
    }

    /** Same bounded six-directional net walk as ExtraToolsMechanics. */
    private static List<String> networkCapacitors(Map<String, String> blocks, String start) {
        // lazy electrical classification during BFS — never prescan the full map
        Set<String> capacitorIds = SlimefunData.electric.getAsJsonObject("capacitors").keySet();
        Set<String> seen = new HashSet<>();
        List<String> result = new ArrayList<>();
        Deque<String> queue = new ArrayDeque<>(List.of(start));
        seen.add(start);
        boolean hasRegulator = false;
        while (!queue.isEmpty() && seen.size() <= MAX_NETWORK_SIZE) {
            String current = queue.removeFirst();
            String id = blocks.get(current);
            if ("ENERGY_REGULATOR".equals(id)) {
                hasRegulator = true;
            }
            if (capacitorIds.contains(id)) {
                result.add(current);
            }
            for (String neighbor : neighbors(current)) {
                if (Electric.isElectric(blocks.get(neighbor)) && seen.add(neighbor)) {
                    queue.addLast(neighbor);
                }
            }
        }
        return hasRegulator && seen.size() <= MAX_NETWORK_SIZE ? result : List.of();
    }

    private static String[] neighbors(String key) {
        int s = key.indexOf(';');
        String dim = key.substring(0, s);
        String[] p = key.substring(s + 1).split(";");
        int x = Integer.parseInt(p[0]), y = Integer.parseInt(p[1]), z = Integer.parseInt(p[2]);
        String[] out = new String[6];
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int i = 0; i < 6; i++) {
            out[i] = Electric.posKey(dim, new BlockPos(x + d[i][0], y + d[i][1], z + d[i][2]));
        }
        return out;
    }

    private static ServerLevel levelFor(MinecraftServer server, String key) {
        String dim = key.contains(";") ? key.substring(0, key.indexOf(';')) : key;
        try {
            var dimension = net.minecraft.resources.ResourceKey.create(
                    net.minecraft.core.registries.Registries.DIMENSION,
                    Identifier.parse(dim));
            return server.getLevel(dimension);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static String dimKey(Level level) {
        return level.dimension().identifier().toString();
    }

    // ================= inventory helpers =================

    private static void writeSlot(ListTag inv, int i, ItemStack stack) {
        while (inv.size() <= i) {
            inv.add(new CompoundTag());
        }
        inv.set(i, Electric.encodeStack(stack));
    }

    /** Six-slot output merge, mirroring Electric.pushOutput. */
    private static void pushOutput(CompoundTag state, ItemStack stack) {
        ListTag out = state.getListOrEmpty("out");
        for (int i = 0; i < 6; i++) {
            ItemStack cur = i < out.size()
                    ? Electric.decodeStack(out.getCompoundOrEmpty(i)) : ItemStack.EMPTY;
            if (cur.isEmpty()
                    || (ItemStack.isSameItemSameComponents(cur, stack)
                            && cur.getCount() + stack.getCount() <= 64)) {
                ItemStack merged = cur.isEmpty() ? stack : cur.copy();
                if (!cur.isEmpty()) {
                    merged.grow(stack.getCount());
                }
                writeSlot(out, i, merged);
                state.put("out", out);
                return;
            }
        }
    }

    // ================= lore helpers =================

    private static String loreValue(ItemStack stack, String prefix) {
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(prefix)) {
                return text.substring(prefix.length()).trim();
            }
        }
        return "";
    }

    private static String locationLore(ItemStack stack) {
        return loreValue(stack, LOCATION_LORE_PREFIX);
    }

    private static void upsertLoreLine(ItemStack stack, String prefix, String line) {
        List<Component> lore = new ArrayList<>(
                stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.removeIf(l -> l.getString().startsWith(prefix));
        if (line != null) {
            lore.add(Component.literal(line));
        }
        stack.set(DataComponents.LORE, new ItemLore(lore));
    }

    // ================= liquid tank (pre-existing) =================

    private static TankContents contents(ItemStack stack) {
        String fluid = "";
        int amount = 0;
        for (Component line : stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(FLUID_LORE_PREFIX)) {
                String value = text.substring(FLUID_LORE_PREFIX.length()).trim();
                fluid = value.equalsIgnoreCase("NO_FLUID") ? "" : value.toLowerCase(Locale.ROOT);
            } else if (text.startsWith(AMOUNT_LORE_PREFIX)) {
                String value = text.substring(AMOUNT_LORE_PREFIX.length()).split("/", 2)[0].trim();
                try {
                    amount = Integer.parseInt(value);
                } catch (NumberFormatException ignored) {
                    amount = 0;
                }
            }
        }
        return new TankContents(fluid, Math.max(0, amount));
    }

    private static void writeSingleTank(
            ServerPlayer player,
            InteractionHand hand,
            ItemStack stack,
            String fluid,
            int amount) {
        ItemStack remaining = ItemStack.EMPTY;
        ItemStack tank = stack;
        if (stack.getCount() > 1) {
            remaining = stack.copyWithCount(stack.getCount() - 1);
            tank = stack.copyWithCount(1);
            player.setItemInHand(hand, tank);
        }
        List<Component> lore = new ArrayList<>(
                tank.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.removeIf(line -> line.getString().startsWith(FLUID_LORE_PREFIX)
                || line.getString().startsWith(AMOUNT_LORE_PREFIX));
        lore.add(Component.literal(FLUID_LORE_PREFIX
                + (fluid.isEmpty() ? "NO_FLUID" : fluid.toUpperCase(Locale.ROOT))));
        lore.add(Component.literal(AMOUNT_LORE_PREFIX + amount + " / " + capacity + " mB"));
        tank.set(DataComponents.LORE, new ItemLore(lore));
        if (!remaining.isEmpty() && !player.getInventory().add(remaining)) {
            player.drop(remaining, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    private static boolean isSupportedFluid(String fluid) {
        return fluid.equals("water") || fluid.equals("lava");
    }

    private static net.minecraft.world.level.block.state.BlockState fluidBlock(String fluid) {
        return fluid.equals("water") ? Blocks.WATER.defaultBlockState() : Blocks.LAVA.defaultBlockState();
    }
}

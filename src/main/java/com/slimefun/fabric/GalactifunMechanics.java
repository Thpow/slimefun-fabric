package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * A bounded, source-verified portion of Galactifun's space-suit mechanics.
 *
 * <p>Upstream references:
 * <ul>
 *   <li>{@code SpaceSuit}: suit identity, oxygen bounds and oxygen lore:
 *       https://github.com/Slimefun-Addon-Community/Galactifun/blob/master/src/main/java/io/github/addoncommunity/galactifun/api/items/spacesuit/SpaceSuit.java</li>
 *   <li>{@code SpaceSuitHelmet}: right-click helmet equip behavior:
 *       https://github.com/Slimefun-Addon-Community/Galactifun/blob/master/src/main/java/io/github/addoncommunity/galactifun/api/items/spacesuit/SpaceSuitHelmet.java</li>
 *   <li>{@code SpaceSuitUpgrade} and {@code SpaceSuitUpgrader}: upgrade ids,
 *       stats and bounded upgrade slots:
 *       https://github.com/Slimefun-Addon-Community/Galactifun/blob/master/src/main/java/io/github/addoncommunity/galactifun/api/items/spacesuit/SpaceSuitUpgrade.java
 *       https://github.com/Slimefun-Addon-Community/Galactifun/blob/master/src/main/java/io/github/addoncommunity/galactifun/base/items/SpaceSuitUpgrader.java</li>
 *   <li>{@code BaseItems}: helmet/chest/pants/boots capacities and upgrade maxima:
 *       https://github.com/Slimefun-Addon-Community/Galactifun/blob/master/src/main/java/io/github/addoncommunity/galactifun/base/BaseItems.java</li>
 * </ul>
 *
 * <p>Only visible lore is used for per-stack oxygen and installed-upgrade state;
 * the existing {@code slimefun_id} marker remains owned by {@link SlimefunItems}.
 * The source addon requires a planetary-world registry for travel and atmosphere
 * checks. This port intentionally does not infer planets from vanilla dimensions.
 *
 * <p>This class is an opt-in Fabric entrypoint. Per the requested scope it is not
 * added to the shared {@code fabric.mod.json} or startup code, so the current
 * data-only Galactifun pack does not automatically activate these callbacks.
 */
public final class GalactifunMechanics implements ModInitializer {

    private static final String SUIT_DATA = "suit_mechanics";
    private static final String UPGRADE_DATA = "suit_upgrade";
    private static final String OXYGEN_PREFIX = "Oxygen: ";
    private static final String UPGRADE_PREFIX = "Installed suit upgrade: ";
    private static final Map<String, SuitSpec> SUITS = new HashMap<>();
    private static final Map<String, UpgradeSpec> UPGRADES = new HashMap<>();

    private record SuitSpec(EquipmentSlot slot, int maxUpgrades, int oxygenCapacity) {}

    private record UpgradeSpec(String stat, int value) {}

    @Override
    public void onInitialize() {
        registerForcefield();

        loadDefinitions();

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getItemInHand(hand);
            if (!"GF_SPACE_SUIT_HELMET".equals(SlimefunItems.idOf(held))) {
                return InteractionResult.PASS;
            }
            return equipHelmet(serverPlayer, held);
        });

        // Install with the suit piece in the offhand and an upgrade in the main hand.
        // This is an alternate interaction for the upstream powered upgrader machine.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND
                    || !(player instanceof ServerPlayer)) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getMainHandItem();
            if ("GF_SPACE_SUIT_HELMET".equals(SlimefunItems.idOf(held))) {
                return equipHelmet((ServerPlayer) player, held);
            }
            ItemStack suit = player.getOffhandItem();
            ItemStack upgrade = player.getMainHandItem();
            String suitId = SlimefunItems.idOf(suit);
            String upgradeId = SlimefunItems.idOf(upgrade);
            if (suitId == null || upgradeId == null
                    || !SUITS.containsKey(suitId) || !UPGRADES.containsKey(upgradeId)) {
                return InteractionResult.PASS;
            }
            if (SlimefunItems.disabledFor(level.getServer(), suitId)
                    || SlimefunItems.disabledFor(level.getServer(), upgradeId)
                    || !Researches.isUnlocked(player, suitId)
                    || !Researches.isUnlocked(player, upgradeId)) {
                return InteractionResult.FAIL;
            }
            if (!installUpgrade(suit, upgrade)) {
                player.sendSystemMessage(Component.literal(
                        "This space-suit piece has no remaining upgrade slots."));
                return InteractionResult.FAIL;
            }
            // explicit write-back: mutating the fetched reference alone is not
            // guaranteed to persist through the 26.3 inventory sync — the upgrade
            // was consumed while the lore write vanished
            player.setItemSlot(EquipmentSlot.OFFHAND, suit);
            upgrade.shrink(1);
            // same write-back class: fetched-stack mutations do not persist
            // through the 26.3 inventory sync on either hand
            player.setItemSlot(EquipmentSlot.MAINHAND, upgrade);
            player.sendSystemMessage(Component.literal(
                    "Installed " + upgradeId + " on " + suitId + "."));
            return InteractionResult.SUCCESS;
        });
    }

    private static InteractionResult equipHelmet(ServerPlayer player, ItemStack held) {
        if (SlimefunItems.disabledFor(player.level().getServer(), "GF_SPACE_SUIT_HELMET")
                || !Researches.isUnlocked(player, "GF_SPACE_SUIT_HELMET")) {
            return InteractionResult.FAIL;
        }
        ItemStack oldHelmet = player.getItemBySlot(EquipmentSlot.HEAD);
        player.setItemSlot(EquipmentSlot.HEAD, held.copyWithCount(1));
        held.shrink(1);
        if (!oldHelmet.isEmpty() && !player.getInventory().add(oldHelmet)) {
            player.drop(oldHelmet, false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
        player.sendSystemMessage(Component.literal("Equipped the Space Suit Helmet."));
        return InteractionResult.CONSUME;
    }

    /** Load the per-item capacities and stat values added to galactifun.json. */
    private static void loadDefinitions() {
        SUITS.clear();
        UPGRADES.clear();
        try (InputStream in = GalactifunMechanics.class
                .getResourceAsStream("/slimefun/addons/galactifun.json")) {
            if (in == null) {
                SlimefunMod.LOGGER.warn("Galactifun mechanics metadata was not found.");
                return;
            }
            JsonObject items = JsonParser.parseReader(
                            new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject()
                    .getAsJsonObject("items");
            for (Map.Entry<String, JsonElement> entry : items.entrySet()) {
                JsonObject definition = entry.getValue().getAsJsonObject();
                String id = entry.getKey();
                if (definition.has(SUIT_DATA)) {
                    JsonObject suit = definition.getAsJsonObject(SUIT_DATA);
                    SUITS.put(id, new SuitSpec(
                            EquipmentSlot.valueOf(suit.get("slot").getAsString()),
                            suit.get("max_upgrades").getAsInt(),
                            suit.get("oxygen_capacity").getAsInt()));
                }
                if (definition.has(UPGRADE_DATA)) {
                    JsonObject upgrade = definition.getAsJsonObject(UPGRADE_DATA);
                    UPGRADES.put(id, new UpgradeSpec(
                            upgrade.get("stat").getAsString(),
                            upgrade.get("value").getAsInt()));
                }
            }
        } catch (Exception exception) {
            SUITS.clear();
            UPGRADES.clear();
            SlimefunMod.LOGGER.warn("Failed to read Galactifun suit mechanics metadata.", exception);
        }
    }

    /**
     * Add an upgrade to a suit stack using visible lore as its persistent list.
     * Duplicate upgrade types remain allowed, matching upstream's slot-based
     * behavior (including pants' two upgrade slots).
     */
    public static boolean installUpgrade(ItemStack suit, ItemStack upgrade) {
        String suitId = SlimefunItems.idOf(suit);
        String upgradeId = SlimefunItems.idOf(upgrade);
        SuitSpec suitSpec = suitId == null ? null : SUITS.get(suitId);
        if (suitSpec == null || upgradeId == null || !UPGRADES.containsKey(upgradeId)
                || suit.isEmpty() || suit.getCount() != 1 || upgrade.isEmpty()) {
            return false;
        }

        List<Component> lore = new ArrayList<>(suit.getOrDefault(
                DataComponents.LORE, ItemLore.EMPTY).lines());
        int installed = 0;
        for (Component line : lore) {
            if (line.getString().startsWith(UPGRADE_PREFIX)) {
                installed++;
            }
        }
        if (installed >= suitSpec.maxUpgrades()) {
            return false;
        }

        lore.add(Component.literal(UPGRADE_PREFIX + upgradeId));
        suit.set(DataComponents.LORE, new ItemLore(lore));
        return true;
    }

    /** Sum a stat's installed upgrade values; planetary effects are not simulated. */
    public static int stat(ItemStack suit, String stat) {
        String suitId = SlimefunItems.idOf(suit);
        if (suitId == null || !SUITS.containsKey(suitId)) {
            return 0;
        }
        int value = 0;
        for (Component line : suit.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(UPGRADE_PREFIX)) {
                UpgradeSpec upgrade = UPGRADES.get(text.substring(UPGRADE_PREFIX.length()));
                if (upgrade != null && upgrade.stat().equals(stat)) {
                    value += upgrade.value();
                }
            }
        }
        return value;
    }

    /** Current stored oxygen, read from the chest piece's client-visible lore. */
    public static int oxygen(ItemStack suit) {
        SuitSpec spec = suitSpec(suit);
        if (spec == null || spec.oxygenCapacity() <= 0) {
            return 0;
        }
        for (Component line : suit.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(OXYGEN_PREFIX)) {
                String[] amountAndCapacity = text.substring(OXYGEN_PREFIX.length()).split("/", 2);
                try {
                    return Math.max(0, Math.min(spec.oxygenCapacity(),
                            Integer.parseInt(amountAndCapacity[0].trim())));
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    /**
     * Consume oxygen units from a suit. As upstream's profile does, any
     * remaining oxygen is consumed even when it is insufficient for the full
     * requested amount; the return value reports whether the full amount was met.
     */
    public static boolean consumeOxygen(ItemStack suit, int amount) {
        if (amount <= 0) {
            return true;
        }
        int available = oxygen(suit);
        setOxygen(suit, Math.max(0, available - amount));
        return available >= amount;
    }

    /**
     * Update chest-piece oxygen within its upstream capacity.
     */
    public static int setOxygen(ItemStack suit, int oxygen) {
        SuitSpec spec = suitSpec(suit);
        if (spec == null || spec.oxygenCapacity() <= 0) {
            return 0;
        }
        int bounded = Math.max(0, Math.min(spec.oxygenCapacity(), oxygen));
        List<Component> lore = new ArrayList<>(suit.getOrDefault(
                DataComponents.LORE, ItemLore.EMPTY).lines());
        String replacement = OXYGEN_PREFIX + bounded + "/" + spec.oxygenCapacity();
        boolean replaced = false;
        for (int i = 0; i < lore.size(); i++) {
            if (lore.get(i).getString().startsWith(OXYGEN_PREFIX)) {
                lore.set(i, Component.literal(replacement).setStyle(
                        Style.EMPTY.withColor(TextColor.fromRgb(0xAAAAAA)).withItalic(false)));
                replaced = true;
                break;
            }
        }
        if (!replaced) {
            return 0;
        }
        suit.set(DataComponents.LORE, new ItemLore(lore));
        return bounded;
    }

    public static int oxygenCapacity(ItemStack suit) {
        SuitSpec spec = suitSpec(suit);
        return spec == null ? 0 : spec.oxygenCapacity();
    }

    private static SuitSpec suitSpec(ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id == null ? null : SUITS.get(id);
    }

    /** Upstream ForcefieldGenerator: right-click toggles; activation fills up to 64 non-solid
     *  blocks in the facing direction with invisible light blocks; active drains 64 energy
     *  per slimefun tick and auto-deactivates when charge runs out. Deviation: light blocks
     *  orphaned if the generator is broken while active (upstream cleans up on break). */
    private static void registerForcefield() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || hand != net.minecraft.world.InteractionHand.MAIN_HAND) {
                return InteractionResult.PASS;
            }
            String id = com.slimefun.fabric.SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (!"GF_ENVIRONMENTAL_FORCEFIELD_GENERATOR".equals(id)) {
                return InteractionResult.PASS;
            }
            var storage = com.slimefun.fabric.SlimefunStorage.get(level.getServer());
            String key = level.dimension().identifier().toString() + ";" + hit.getBlockPos().getX()
                    + ";" + hit.getBlockPos().getY() + ";" + hit.getBlockPos().getZ();
            var state = storage.machineState(key);
            boolean active = state.getBooleanOr("ff_active", false);
            if (active) {
                forcefield(level, hit.getBlockPos(), state, false);
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Deactivated"));
            } else {
                forcefield(level, hit.getBlockPos(), state, true);
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Activated"));
            }
            return InteractionResult.SUCCESS;
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 != 0) return;
            var storage = com.slimefun.fabric.SlimefunStorage.get(server);
            for (String key : storage.keysWithId("GF_ENVIRONMENTAL_FORCEFIELD_GENERATOR")) {
                    if (!com.slimefun.fabric.ChunkGate.isLoaded(server, key)) continue;
                var state = storage.machineState(key);
                if (!state.getBooleanOr("ff_active", false)) continue;
                long charge = storage.charge(key);
                if (charge < 64) {
                    String[] p = key.split(";");
                    var lvl = server.getLevel(net.minecraft.resources.ResourceKey.create(
                            net.minecraft.core.registries.Registries.DIMENSION,
                            net.minecraft.resources.Identifier.parse(p[0])));
                    if (lvl != null) {
                        forcefield(lvl, new net.minecraft.core.BlockPos(
                                Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])), state, false);
                    }
                } else {
                    storage.setCharge(key, charge - 64);
                }
            }
        });
    }

    static void forcefield(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.nbt.CompoundTag state, boolean activate) {
        var blockState = level.getBlockState(pos);
        if (!(blockState.getBlock() instanceof net.minecraft.world.level.block.DispenserBlock)) {
            // facing unknown for non-directional replacements; use stored direction or north
        }
        net.minecraft.core.Direction dir = blockState.hasProperty(
                net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)
                ? blockState.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING)
                : net.minecraft.core.Direction.NORTH;
        net.minecraft.core.BlockPos.MutableBlockPos cur = pos.mutable();
        for (int i = 0; i < 64; i++) {
            cur.move(dir);
            var bs = level.getBlockState(cur);
            if (activate) {
                if (bs.isSolidRender()) break;
                if (bs.isAir() || !bs.isSolidRender()) {
                    var light = net.minecraft.world.level.block.Blocks.LIGHT.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.LightBlock.LEVEL, 6);
                    level.setBlock(cur, light, 3);
                }
            } else {
                if (bs.is(net.minecraft.world.level.block.Blocks.LIGHT)) {
                    level.setBlock(cur, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                } else if (bs.isSolidRender()) {
                    break;
                }
            }
        }
        state.putBoolean("ff_active", activate);
    }

}

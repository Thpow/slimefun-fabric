package com.slimefun.fabric.horizons;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunStorage;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Genesis prestige planets. The reward is deliberately prestige rather than a
 * new power multiplier: the owner chooses one fixed GEO table, receives a small
 * planetoid in the existing dimensional-home void, and gets a GPS waypoint back.
 */
public final class GenesisPrestige {

    private static final String RESOURCE = "/slimefun/horizons/genesis_planets.json";
    private static final int PLANET_RADIUS = 24;

    public record Profile(String key, String name, String icon, Block surface, Block filler,
            Block core, Block accent, Map<String, Integer> resources) {}

    private static Map<String, Profile> profiles;
    private static List<String> order;

    private GenesisPrestige() {}

    private static void load() {
        profiles = new LinkedHashMap<>();
        order = new ArrayList<>();
        try (var reader = new InputStreamReader(
                GenesisPrestige.class.getResourceAsStream(RESOURCE), StandardCharsets.UTF_8)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var e : root.getAsJsonObject("profiles").entrySet()) {
                JsonObject d = e.getValue().getAsJsonObject();
                Map<String, Integer> resources = new LinkedHashMap<>();
                for (var r : d.getAsJsonObject("resources").entrySet()) {
                    resources.put(r.getKey(), r.getValue().getAsInt());
                }
                profiles.put(e.getKey(), new Profile(e.getKey(), d.get("name").getAsString(),
                        d.get("icon").getAsString(),
                        block(d.get("surface").getAsString()), block(d.get("filler").getAsString()),
                        block(d.get("core").getAsString()), block(d.get("accent").getAsString()),
                        resources));
                order.add(e.getKey());
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Could not read " + RESOURCE, ex);
        }
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    public static Map<String, Profile> profiles() {
        if (profiles == null) {
            load();
        }
        return profiles;
    }

    public static int resourceSupply(String profileKey, String resourceKey) {
        Profile profile = profiles().get(profileKey);
        return profile == null ? 0 : profile.resources().getOrDefault(resourceKey, 0);
    }

    /** DataLint hook for the profile table. */
    public static List<String> validateData() {
        List<String> errors = new ArrayList<>();
        for (Profile profile : profiles().values()) {
            if (profile.surface() == null || profile.filler() == null || profile.core() == null
                    || profile.accent() == null) {
                errors.add(profile.key() + ": unknown planet block");
            }
            if (BuiltInRegistries.ITEM.getValue(Identifier.parse(profile.icon())) == null) {
                errors.add(profile.key() + ": unknown icon item '" + profile.icon() + "'");
            }
            for (String resource : profile.resources().keySet()) {
                if (!com.slimefun.fabric.gps.GeoResources.all().containsKey(resource)) {
                    errors.add(profile.key() + ": unknown GEO resource '" + resource + "'");
                }
            }
        }
        return errors;
    }

    /** Real use-item path for HZ_GENESIS_SEED. */
    public static InteractionResult useSeed(Player player, Level level, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!"HZ_GENESIS_SEED".equals(SlimefunItems.idOf(held))) {
            return InteractionResult.PASS;
        }
        ServerLevel home = dimensionalHome(level);
        if (home == null) {
            sp.sendSystemMessage(Component.literal("The dimensional home void is not available on this server."));
            return InteractionResult.SUCCESS_SERVER;
        }
        if (!level.dimension().identifier().toString().equals("slimefun:dimensionalhome")) {
            sp.sendSystemMessage(Component.literal(
                    "Genesis Seeds answer only inside the dimensional home void."));
            return InteractionResult.SUCCESS_SERVER;
        }
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        CompoundTag existing = st.genesisPlanet(sp.getUUID());
        if (existing != null) {
            teleportToPlanet(sp, existing);
            return InteractionResult.SUCCESS_SERVER;
        }
        openProfileMenu(sp, hand);
        return InteractionResult.SUCCESS_SERVER;
    }

    private static ServerLevel dimensionalHome(Level level) {
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION,
                Identifier.fromNamespaceAndPath("slimefun", "dimensionalhome"));
        return level.getServer().getLevel(key);
    }

    private static void openProfileMenu(ServerPlayer player, InteractionHand hand) {
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (syncId, inv, p) -> new ProfileMenu(syncId, inv, hand),
                Component.literal("Choose your Genesis planet")));
    }

    /** Planet creation is split from the menu so GameTests can exercise the real
     *  generation/profile path even though datapack dimensions are unavailable
     *  in the harness. */
    public static int generatePlanet(ServerLevel level, BlockPos center, int radius,
            String profileKey) {
        Profile profile = profiles().get(profileKey);
        if (profile == null) {
            throw new IllegalArgumentException("unknown Genesis profile " + profileKey);
        }
        long seed = center.asLong() ^ profileKey.hashCode() * 0x9E3779B97F4A7C15L;
        double r2 = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    double dist2 = dx * dx + dy * dy + dz * dz;
                    if (dist2 > r2) {
                        continue;
                    }
                    long h = hash(seed, dx, dy, dz);
                    double noise = ((h >>> 11) & 1023) / 1023.0 - 0.5;
                    double shell = radius + noise * radius * 0.12;
                    double dist = Math.sqrt(dist2);
                    if (dist > shell) {
                        continue;
                    }
                    Block block;
                    if ((h & 127) < 5 && dist < shell - 2.5) {
                        block = profile.accent();
                    } else if (dist > shell - 2.2) {
                        block = profile.surface();
                    } else if (dist > shell - 6.0) {
                        block = profile.filler();
                    } else {
                        block = profile.core();
                    }
                    BlockPos pos = center.offset(dx, dy, dz);
                    if (pos.getY() >= level.getMinY() && pos.getY() < level.getMaxY()) {
                        level.setBlock(pos, block.defaultBlockState(), 3);
                    }
                }
            }
        }
        int padY = center.getY() + radius + 1;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                level.setBlock(center.offset(dx, padY - center.getY(), dz),
                        profile.surface().defaultBlockState(), 3);
            }
        }
        level.setBlock(center.offset(1, padY + 1 - center.getY(), 0),
                profile.accent().defaultBlockState(), 3);
        return padY + 1;
    }

    private static long hash(long seed, int x, int y, int z) {
        long h = seed;
        h ^= x * 0x9E3779B97F4A7C15L;
        h = Long.rotateLeft(h, 21) ^ y * 0xC2B2AE3D27D4EB4FL;
        h = Long.rotateLeft(h, 21) ^ z * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        return h ^ (h >>> 33);
    }

    private static void chooseProfile(ServerPlayer player, InteractionHand hand, String profileKey) {
        Profile profile = profiles().get(profileKey);
        if (profile == null) {
            return;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!"HZ_GENESIS_SEED".equals(SlimefunItems.idOf(held))) {
            player.sendSystemMessage(Component.literal("The Genesis Seed is no longer in your hand."));
            return;
        }
        ServerLevel home = dimensionalHome(player.level());
        if (home == null) {
            player.sendSystemMessage(Component.literal("The dimensional home void is not available."));
            return;
        }
        chooseProfileInLevel(player, hand, profileKey, home, PLANET_RADIUS);
    }

    /** Creation body split from dimensional-home resolution so GameTests can
     *  exercise it in an available dimension with a small radius. */
    public static void chooseProfileInLevel(ServerPlayer player, InteractionHand hand,
            String profileKey, ServerLevel home, int radius) {
        Profile profile = profiles().get(profileKey);
        if (profile == null) {
            return;
        }
        ItemStack held = player.getItemInHand(hand);
        if (!"HZ_GENESIS_SEED".equals(SlimefunItems.idOf(held))) {
            player.sendSystemMessage(Component.literal("The Genesis Seed is no longer in your hand."));
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(player.level().getServer());
        if (st.genesisPlanet(player.getUUID()) != null) {
            player.sendSystemMessage(Component.literal("Your Genesis planet already exists."));
            return;
        }
        long bits = player.getUUID().getMostSignificantBits() ^ player.getUUID().getLeastSignificantBits();
        int cellX = Math.floorMod((int) bits, 2048);
        int cellZ = Math.floorMod((int) (bits >>> 32), 2048);
        int x = 1_000_000 + cellX * 256;
        int z = -1_000_000 + cellZ * 256;
        BlockPos center = new BlockPos(x, 80, z);
        home.getChunkAt(center);
        int spawnY = generatePlanet(home, center, radius, profileKey);
        String dim = home.dimension().identifier().toString();
        st.setGenesisPlanet(player.getUUID(), dim, profileKey, x, center.getY(), z, radius);
        st.addWaypoint(player.getUUID(), "Genesis Planet", dim, x + 0.5, spawnY, z + 0.5);
        if (!player.isCreative()) {
            held.shrink(1);
        }
        player.teleportTo(home, x + 0.5, spawnY, z + 0.5, java.util.Set.of(),
                player.getYRot(), player.getXRot(), true);
        home.playSound(null, center, SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.5f, 1.4f);
        player.sendSystemMessage(Component.literal(
                "Genesis Seed awakened: " + profile.name() + " now orbits your private void."));
    }

    private static void teleportToPlanet(ServerPlayer player, CompoundTag planet) {
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION,
                Identifier.parse(planet.getStringOr("dim", "slimefun:dimensionalhome")));
        ServerLevel level = player.level().getServer().getLevel(key);
        if (level == null) {
            player.sendSystemMessage(Component.literal("Your Genesis planet's void is not available."));
            return;
        }
        int x = planet.getIntOr("x", 0);
        int z = planet.getIntOr("z", 0);
        int y = planet.getIntOr("y", 80) + planet.getIntOr("radius", PLANET_RADIUS) + 2;
        player.teleportTo(level, x + 0.5, y, z + 0.5, java.util.Set.of(),
                player.getYRot(), player.getXRot(), true);
        player.sendSystemMessage(Component.literal("Returned to your Genesis planet."));
    }

    private static final class ProfileMenu extends ChestMenu {
        private final InteractionHand hand;
        private boolean chosen;

        private ProfileMenu(int syncId, Inventory inventory, InteractionHand hand) {
            super(MenuType.GENERIC_9x3, syncId, inventory, buildView(), 3);
            this.hand = hand;
        }

        private static SimpleContainer buildView() {
            SimpleContainer view = new SimpleContainer(27);
            if (profiles == null) {
                load();
            }
            for (int i = 0; i < order.size() && i < 4; i++) {
                Profile profile = profiles.get(order.get(i));
                ItemStack icon = new ItemStack(BuiltInRegistries.ITEM.getValue(
                        Identifier.parse(profile.icon())));
                icon.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                        Component.literal(profile.name()));
                List<Component> lore = new ArrayList<>();
                lore.add(Component.literal("Fixed GEO table:"));
                int shown = 0;
                for (var e : profile.resources().entrySet()) {
                    if (shown++ >= 5) {
                        break;
                    }
                    lore.add(Component.literal("  " + e.getKey() + ": " + e.getValue()));
                }
                icon.set(net.minecraft.core.component.DataComponents.LORE,
                        new net.minecraft.world.item.component.ItemLore(lore));
                view.setItem(11 + i, icon);
            }
            return view;
        }

        @Override
        public void clicked(int slot, int button, ContainerInput input, Player player) {
            if (chosen || !(player instanceof ServerPlayer sp)) {
                return;
            }
            int index = slot - 11;
            if (index >= 0 && index < order.size() && index < 4) {
                chosen = true;
                String profile = order.get(index);
                sp.closeContainer();
                chooseProfile(sp, hand, profile);
            }
        }

        @Override
        public ItemStack quickMoveStack(Player player, int slot) {
            return ItemStack.EMPTY;
        }
    }
}

package com.slimefun.fabric;

import com.slimefun.fabric.item.ItemStackNbt;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Server-wide Slimefun save data: per-player unlocked researches and
 * backpack contents keyed by their unique backpack id.
 */
public final class SlimefunStorage extends SavedData {

    private static final Identifier ID = Identifier.fromNamespaceAndPath(SlimefunMod.MOD_ID, "storage");

    public static final SavedDataType<SlimefunStorage> TYPE = new SavedDataType<>(
            ID,
            SlimefunStorage::new,
            CompoundTag.CODEC.xmap(SlimefunStorage::fromTag, s -> s.data)
                    .fieldOf("slimefun")
                    .codec(),
            net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

    private CompoundTag data = new CompoundTag();
    private long stillRevision;

    private static SlimefunStorage fromTag(CompoundTag tag) {
        SlimefunStorage s = new SlimefunStorage();
        s.data = tag;
        CompoundTag blocks = tag.getCompoundOrEmpty("blocks");
        for (String key : blocks.keySet()) {
            String id = blocks.getStringOr(key, "");
            String canonical = SlimefunItems.canonicalId(id);
            if (!canonical.equals(id)) {
                blocks.putString(key, canonical);
                s.setDirty();
            }
        }
        return s;
    }

    public static SlimefunStorage get(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }

    String foxyQuest(UUID player) {
        return data.getCompoundOrEmpty("foxy_quests").getStringOr(player.toString(), "");
    }

    void setFoxyQuest(UUID player, String target) {
        var quests = data.getCompoundOrEmpty("foxy_quests");
        if (target.isEmpty()) quests.remove(player.toString());
        else quests.putString(player.toString(), target);
        data.put("foxy_quests", quests);
        setDirty();
    }

    /** The seven shortcuts on the home screen are stored with the player's research. */
    public java.util.List<String> guidePins(UUID player) {
        var pins = data.getCompoundOrEmpty("guide_pins").getListOrEmpty(player.toString());
        var result = new java.util.ArrayList<String>();
        for (Tag pin : pins) {
            pin.asString().map(SlimefunItems::canonicalId)
                    .filter(id -> SlimefunItems.get(id) != null).ifPresent(result::add);
        }
        return result;
    }

    public boolean toggleGuidePin(UUID player, String id) {
        if (SlimefunItems.get(id) == null) return false;
        var pins = guidePins(player);
        if (!pins.remove(id)) {
            if (pins.size() >= 7) return false;
            pins.add(id);
        }
        var players = data.getCompoundOrEmpty("guide_pins");
        ListTag list = new ListTag();
        for (String pin : pins) list.add(net.minecraft.nbt.StringTag.valueOf(pin));
        players.put(player.toString(), list);
        data.put("guide_pins", players);
        setDirty();
        return true;
    }

    // ---------------- researches ----------------

    public Set<String> unlocked(UUID player) {
        CompoundTag players = data.getCompoundOrEmpty("research");
        String key = player.toString();
        Set<String> set = new HashSet<>();
        for (Tag t : players.getListOrEmpty(key)) {
            t.asString().ifPresent(set::add);
        }
        return set;
    }

    public void unlock(UUID player, String research) {
        CompoundTag players = data.getCompoundOrEmpty("research");
        String key = player.toString();
        ListTag list = players.getListOrEmpty(key);
        list.add(net.minecraft.nbt.StringTag.valueOf(research));
        players.put(key, list);
        data.put("research", players);
        setDirty();
    }

    public boolean isUnlocked(UUID player, String research) {
        return unlocked(player).contains(research);
    }

    // ---------------- banned items ----------------

    /** SF4 ban_item: item ids admins disabled via {@code /sf ban_item}. */
    public Set<String> banned() {
        Set<String> set = new HashSet<>();
        for (Tag t : data.getListOrEmpty("banned")) {
            t.asString().map(SlimefunItems::canonicalId).ifPresent(set::add);
        }
        return set;
    }

    // cached: isBanned runs inside per-block tick loops and banned() rebuilds the
    // set from NBT on every call — the dominant tick cost before this cache
    private Set<String> bannedCache;
    private long bannedCacheTick = -1;

    public boolean isBanned(String sfId) {
        if (bannedCache == null) {
            bannedCache = banned();
        }
        return bannedCache.contains(SlimefunItems.canonicalId(sfId));
    }

    public void setBanned(String sfId, boolean banned) {
        sfId = SlimefunItems.canonicalId(sfId);
        bannedCache = null;
        Set<String> set = banned();
        if (banned) {
            set.add(sfId);
        } else {
            set.remove(sfId);
        }
        ListTag list = new ListTag();
        for (String id : set) {
            list.add(net.minecraft.nbt.StringTag.valueOf(id));
        }
        data.put("banned", list);
        setDirty();
    }

    /** First-join tracking for the guide book gift. Returns true once per player. */
    public boolean markJoined(UUID player) {
        CompoundTag joined = data.getCompoundOrEmpty("joined");
        String key = player.toString();
        if (joined.contains(key)) {
            return false;
        }
        joined.putBoolean(key, true);
        data.put("joined", joined);
        setDirty();
        return true;
    }

    // ---------------- radiation exposure ----------------

    public int exposure(UUID player) {
        return data.getCompoundOrEmpty("radiation").getIntOr(player.toString(), 0);
    }

    public void setExposure(UUID player, int level) {
        CompoundTag rad = data.getCompoundOrEmpty("radiation");
        rad.putInt(player.toString(), level);
        data.put("radiation", rad);
        setDirty();
    }

    /** Solar sails this player has permanently deployed in Earth orbit (cap 1,000). */
    public int orbitalSails(UUID player) {
        return data.getCompoundOrEmpty("orbital_sails").getIntOr(player.toString(), 0);
    }

    /** Deploys up to the 1,000-sail cap and returns the number actually added. */
    public int addOrbitalSails(UUID player, int count) {
        if (count <= 0) {
            return 0;
        }
        CompoundTag sails = data.getCompoundOrEmpty("orbital_sails");
        String key = player.toString();
        int before = sails.getIntOr(key, 0);
        int added = Math.min(count, Math.max(0, 1000 - before));
        if (added > 0) {
            sails.putInt(key, before + added);
            data.put("orbital_sails", sails);
            setDirty();
        }
        return added;
    }

    // ---------------- The Still Path ----------------

    /** True when this player has any persisted Still Path state. Hot per-tick
     *  systems use this to skip the overwhelmingly common no-path player without
     *  materializing empty compounds. */
    public boolean hasStillState(UUID player) {
        return data.getCompoundOrEmpty("still").contains(player.toString());
    }

    /** Monotonic in-process revision for Still Path writes, used by cosmetic and
     *  passive caches that must notice direct {@link #stillUpdate} writes in the
     *  same server tick. */
    public long stillRevision() {
        return stillRevision;
    }

    /** Read-only view of the player's Still Path state (empty compound when new). */
    public CompoundTag still(UUID player) {
        CompoundTag all = data.getCompoundOrEmpty("still");
        String key = player.toString();
        return all.contains(key) ? all.getCompoundOrEmpty(key) : new CompoundTag();
    }

    /** All persisted Still Path records, keyed by player UUID string. */
    public CompoundTag allStill() {
        return data.getCompoundOrEmpty("still");
    }

    /** Mutates the player's Still Path state in place and marks the save dirty. */
    public void stillUpdate(UUID player, java.util.function.Consumer<CompoundTag> edit) {
        CompoundTag all = data.getCompoundOrEmpty("still");
        CompoundTag mine = all.getCompoundOrEmpty(player.toString());
        edit.accept(mine);
        all.put(player.toString(), mine);
        data.put("still", all);
        stillRevision++;
        setDirty();
    }

    // ---------------- Cultivation ----------------

    boolean hasCultivationDiscovery(UUID player, String child) {
        return data.getCompoundOrEmpty("cultivationDiscoveries").getCompoundOrEmpty(player.toString())
                .getBooleanOr(child, false);
    }

    void recordCultivationDiscovery(UUID player, String child) {
        CompoundTag discoveries = data.getCompoundOrEmpty("cultivationDiscoveries");
        CompoundTag known = discoveries.getCompoundOrEmpty(player.toString());
        known.putBoolean(child, true);
        discoveries.put(player.toString(), known);
        data.put("cultivationDiscoveries", discoveries);
        setDirty();
    }

    long cultivationSatiatedUntil(UUID player) {
        return data.getCompoundOrEmpty("cultivationSatiated").getLongOr(player.toString(), 0);
    }

    void setCultivationSatiatedUntil(UUID player, long timestamp) {
        CompoundTag cooldowns = data.getCompoundOrEmpty("cultivationSatiated");
        if (timestamp == 0) {
            cooldowns.remove(player.toString());
        } else {
            cooldowns.putLong(player.toString(), timestamp);
        }
        data.put("cultivationSatiated", cooldowns);
        setDirty();
    }

    // ---------------- backpacks ----------------

    /**
     * Reads the backpack contents into the given list (index = slot).
     * Missing/undersized backpacks are treated as empty.
     */
    public void readBackpack(UUID id, ItemStack[] out, int size) {
        CompoundTag bags = data.getCompoundOrEmpty("backpacks");
        Optional<CompoundTag> bag = bags.getCompound(id.toString());
        if (bag.isEmpty()) {
            return;
        }
        for (Tag t : bag.get().getListOrEmpty("items")) {
            t.asCompound().ifPresent(slot -> {
                int idx = slot.getIntOr("slot", -1);
                if (idx < 0 || idx >= size || idx >= out.length) {
                    return;
                }
                Optional.ofNullable(slot.get("stack"))
                        .flatMap(ItemStackNbt::decode)
                        .ifPresent(s -> out[idx] = s);
            });
        }
    }

    public void writeBackpack(UUID id, net.minecraft.world.Container container) {
        ListTag items = new ListTag();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            CompoundTag slot = new CompoundTag();
            slot.putInt("slot", i);
            ItemStackNbt.encode(stack).ifPresent(encoded -> {
                slot.put("stack", encoded);
                items.add(slot);
            });
        }
        CompoundTag bags = data.getCompoundOrEmpty("backpacks");
        CompoundTag bag = new CompoundTag();
        bag.put("items", items);
        bags.put(id.toString(), bag);
        data.put("backpacks", bags);
        setDirty();
    }

    public void deleteBackpack(UUID id) {
        CompoundTag bags = data.getCompoundOrEmpty("backpacks");
        if (bags.contains(id.toString())) {
            bags.remove(id.toString());
            setDirty();
        }
    }

    public void readBlockInventory(String key, ItemStack[] out) {
        Optional<CompoundTag> inventory = data.getCompoundOrEmpty("block_inventories").getCompound(key);
        if (inventory.isEmpty()) {
            return;
        }
        for (Tag t : inventory.get().getListOrEmpty("items")) {
            t.asCompound().ifPresent(slot -> {
                int idx = slot.getIntOr("slot", -1);
                if (idx >= 0 && idx < out.length) {
                    Optional.ofNullable(slot.get("stack"))
                            .flatMap(ItemStackNbt::decode)
                            .ifPresent(stack -> out[idx] = stack);
                }
            });
        }
    }

    public void writeBlockInventory(String key, Container container) {
        ListTag items = new ListTag();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            CompoundTag slot = new CompoundTag();
            slot.putInt("slot", i);
            ItemStackNbt.encode(stack).ifPresent(encoded -> {
                slot.put("stack", encoded);
                items.add(slot);
            });
        }
        CompoundTag inventories = data.getCompoundOrEmpty("block_inventories");
        CompoundTag inventory = new CompoundTag();
        inventory.put("items", items);
        inventories.put(key, inventory);
        data.put("block_inventories", inventories);
        setDirty();
    }

    public void deleteBlockInventory(String key) {
        CompoundTag inventories = data.getCompoundOrEmpty("block_inventories");
        if (inventories.contains(key)) {
            inventories.remove(key);
            data.put("block_inventories", inventories);
            setDirty();
        }
    }

    // ---------------- placed slimefun blocks ----------------

    private static String blockKey(String dim, int x, int y, int z) {
        return dim + ";" + x + ";" + y + ";" + z;
    }

    private long blockVersion = 0;

    /** Monotonic version of the placed-block index; bumped on any put/remove.
     *  Topology caches (electric networks) key off this. */
    public long blockVersion() {
        return blockVersion;
    }

    public void putBlock(String dim, int x, int y, int z, String sfId) {
        CompoundTag blocks = data.getCompoundOrEmpty("blocks");
        String key = blockKey(dim, x, y, z);
        blocks.putString(key, sfId);
        data.put("blocks", blocks);
        if (mirrorBuilt) {
            String old = mirror.put(key, sfId);
            byPos.computeIfAbsent(dim, k -> new HashMap<>()).put(BlockPos.asLong(x, y, z), sfId);
            if (old != null && !old.equals(sfId)) {
                Set<String> oldSet = byId.get(old);
                if (oldSet != null) oldSet.remove(key);
                byIdSnapshotCache.remove(old);
            }
            byId.computeIfAbsent(sfId, k -> new HashSet<>()).add(key);
            byIdSnapshotCache.remove(sfId);
            String chunk = chunkKeyForBlockKey(key);
            if (chunk != null) {
                byChunk.computeIfAbsent(chunk, k -> new HashSet<>()).add(key);
                byChunkSnapshotCache.remove(chunk);
            }
        }
        blockVersion++;
        setDirty();
    }

    public String blockId(String dim, int x, int y, int z) {
        // Positional lookups sit inside multiblock scans and other hot loops;
        // use the packed-position index rather than allocating a string key or
        // touching the persistent NBT compound for every lookup.
        ensureMirror();
        Map<Long, String> positions = byPos.get(dim);
        if (positions == null) {
            return "";
        }
        return positions.getOrDefault(BlockPos.asLong(x, y, z), "");
    }

    public void putBlockOwner(String dim, int x, int y, int z, String uuid) {
        CompoundTag owners = data.getCompoundOrEmpty("block_owners");
        owners.putString(blockKey(dim, x, y, z), uuid);
        data.put("block_owners", owners);
        setDirty();
    }

    public String blockOwner(String dim, int x, int y, int z) {
        return data.getCompoundOrEmpty("block_owners")
                .getStringOr(blockKey(dim, x, y, z), "");
    }

    public void removeBlockOwner(String dim, int x, int y, int z) {
        CompoundTag owners = data.getCompoundOrEmpty("block_owners");
        owners.remove(blockKey(dim, x, y, z));
        data.put("block_owners", owners);
        setDirty();
    }

    // ---------------- Horizons prestige ----------------

    /** Permanent Hall of Horizons entries, oldest first. */
    public ListTag hallOfHorizons() {
        return data.getListOrEmpty("hall_of_horizons");
    }

    public void addHallOfHorizons(UUID player, String name, long epochMillis) {
        ListTag hall = hallOfHorizons().copy();
        String id = player.toString();
        for (Tag t : hall) {
            if (t.asCompound().map(c -> id.equals(c.getStringOr("uuid", ""))).orElse(false)) {
                return;
            }
        }
        CompoundTag entry = new CompoundTag();
        entry.putString("uuid", id);
        entry.putString("name", name);
        entry.putLong("at", epochMillis);
        hall.add(entry);
        data.put("hall_of_horizons", hall);
        setDirty();
    }

    public boolean prestigeRewarded(UUID player, String reward) {
        return data.getCompoundOrEmpty("horizons_prestige")
                .getCompoundOrEmpty(player.toString()).getBooleanOr(reward, false);
    }

    public void setPrestigeRewarded(UUID player, String reward) {
        CompoundTag prestige = data.getCompoundOrEmpty("horizons_prestige");
        CompoundTag entry = prestige.getCompoundOrEmpty(player.toString());
        entry.putBoolean(reward, true);
        prestige.put(player.toString(), entry);
        data.put("horizons_prestige", prestige);
        setDirty();
    }

    /** @return the player's Genesis planet record, or null when uncreated. */
    public CompoundTag genesisPlanet(UUID player) {
        CompoundTag planets = data.getCompoundOrEmpty("genesis_planets");
        return planets.contains(player.toString()) ? planets.getCompoundOrEmpty(player.toString()) : null;
    }

    public void setGenesisPlanet(UUID player, String dim, String profile, int x, int y, int z,
            int radius) {
        CompoundTag planets = data.getCompoundOrEmpty("genesis_planets");
        CompoundTag planet = new CompoundTag();
        planet.putString("dim", dim);
        planet.putString("profile", profile);
        planet.putInt("x", x);
        planet.putInt("y", y);
        planet.putInt("z", z);
        planet.putInt("radius", radius);
        planets.put(player.toString(), planet);
        data.put("genesis_planets", planets);
        setDirty();
    }

    /** Test/reset hook for planet creation paths. */
    public void clearGenesisPlanet(UUID player) {
        CompoundTag planets = data.getCompoundOrEmpty("genesis_planets");
        if (planets.contains(player.toString())) {
            planets.remove(player.toString());
            data.put("genesis_planets", planets);
            setDirty();
        }
    }

    /** Profile id when this chunk lies inside any Genesis planet, otherwise null. */
    public String genesisProfileAt(String dim, int chunkX, int chunkZ) {
        CompoundTag planets = data.getCompoundOrEmpty("genesis_planets");
        for (String owner : planets.keySet()) {
            CompoundTag planet = planets.getCompoundOrEmpty(owner);
            if (!dim.equals(planet.getStringOr("dim", ""))) {
                continue;
            }
            int radius = planet.getIntOr("radius", 0) + 8;
            double x = chunkX * 16.0 + 8.0 - planet.getIntOr("x", 0);
            double z = chunkZ * 16.0 + 8.0 - planet.getIntOr("z", 0);
            if (x * x + z * z <= radius * radius) {
                return planet.getStringOr("profile", "");
            }
        }
        return null;
    }

    // ---------------- GPS waypoints ----------------

    public void addWaypoint(UUID player, String name, String dim, double x, double y, double z) {
        CompoundTag gps = data.getCompoundOrEmpty("waypoints");
        String key = player.toString();
        ListTag list = gps.getListOrEmpty(key);
        CompoundTag wp = new CompoundTag();
        wp.putString("name", name);
        wp.putString("dim", dim);
        wp.putDouble("x", x);
        wp.putDouble("y", y);
        wp.putDouble("z", z);
        list.add(wp);
        gps.put(key, list);
        data.put("waypoints", gps);
        setDirty();
    }

    public ListTag waypoints(UUID player) {
        return data.getCompoundOrEmpty("waypoints").getListOrEmpty(player.toString());
    }

    public void removeWaypoint(UUID player, int index) {
        CompoundTag gps = data.getCompoundOrEmpty("waypoints");
        String key = player.toString();
        ListTag list = gps.getListOrEmpty(key);
        if (index >= 0 && index < list.size()) {
            list.remove(index);
            gps.put(key, list);
            data.put("waypoints", gps);
            setDirty();
        }
    }

    // ---------------- GEO resource supplies (per chunk) ----------------

    /** @return the stored supply for a resource in a chunk, or -1 if not generated yet. */
    public int geoSupply(String dim, int cx, int cz, String resource) {
        return data.getCompoundOrEmpty("geo")
                .getCompoundOrEmpty(dim + ";" + cx + ";" + cz)
                .getIntOr(resource, -1);
    }

    public void setGeoSupply(String dim, int cx, int cz, String resource, int value) {
        CompoundTag geo = data.getCompoundOrEmpty("geo");
        String key = dim + ";" + cx + ";" + cz;
        CompoundTag chunk = geo.getCompoundOrEmpty(key);
        if (chunk.isEmpty()) {
            chunk = new CompoundTag();
            geo.put(key, chunk);
            data.put("geo", geo);
        }
        chunk.putInt(resource, value);
        setDirty();
    }

    public void removeBlock(String dim, int x, int y, int z) {
        CompoundTag blocks = data.getCompoundOrEmpty("blocks");
        String key = blockKey(dim, x, y, z);
        if (blocks.contains(key)) {
            blocks.remove(key);
            if (mirrorBuilt) {
                String old = mirror.remove(key);
                Map<Long, String> positions = byPos.get(dim);
                if (positions != null) {
                    positions.remove(BlockPos.asLong(x, y, z));
                }
                if (old != null) {
                    Set<String> oldSet = byId.get(old);
                    if (oldSet != null) oldSet.remove(key);
                    byIdSnapshotCache.remove(old);
                }
                String chunk = chunkKeyForBlockKey(key);
                if (chunk != null) {
                    Set<String> chunkSet = byChunk.get(chunk);
                    if (chunkSet != null) chunkSet.remove(key);
                    byChunkSnapshotCache.remove(chunk);
                }
            }
            blockVersion++;
            setDirty();
        }
    }

    /** Removes every per-position artifact for an already-removed test block without
     *  dropping items or touching the physical world. GameTest structures are never
     *  reset inside one server run, so the finishing sweep uses this to keep hundreds
     *  of completed fixtures from ticking as phantom production machines. */
    public void clearPlacedBlockArtifacts(String key) {
        String[] parts = key.split(";");
        if (parts.length != 4) {
            throw new IllegalArgumentException("positional block key expected: " + key);
        }
        removeBlock(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                Integer.parseInt(parts[3]));
        CompoundTag owners = data.getCompoundOrEmpty("block_owners");
        if (owners.contains(key)) {
            owners.remove(key);
            data.put("block_owners", owners);
        }
        CompoundTag pedestals = data.getCompoundOrEmpty("pedestals");
        if (pedestals.contains(key)) {
            pedestals.remove(key);
            data.put("pedestals", pedestals);
        }
        deleteBlockInventory(key);
        clearMachineState(key);
        clearCharge(key);
    }

    // ---------------- ancient pedestal items ----------------

    /** @return the item displayed on the pedestal, or null. */
    public ItemStack pedestalItem(String dim, int x, int y, int z) {
        CompoundTag p = data.getCompoundOrEmpty("pedestals").getCompoundOrEmpty(blockKey(dim, x, y, z));
        return Optional.ofNullable(p.get("item"))
                .flatMap(ItemStackNbt::decode)
                .orElse(ItemStack.EMPTY);
    }

    public String pedestalDisplay(String dim, int x, int y, int z) {
        return data.getCompoundOrEmpty("pedestals")
                .getCompoundOrEmpty(blockKey(dim, x, y, z))
                .getStringOr("display", "");
    }

    public void setPedestal(String dim, int x, int y, int z, ItemStack item, String displayUuid) {
        CompoundTag ped = new CompoundTag();
        ItemStackNbt.encode(item).ifPresent(t -> ped.put("item", t));
        ped.putString("display", displayUuid);
        CompoundTag peds = data.getCompoundOrEmpty("pedestals");
        peds.put(blockKey(dim, x, y, z), ped);
        data.put("pedestals", peds);
        blockVersion++;
        setDirty();
    }

    public void clearPedestal(String dim, int x, int y, int z) {
        CompoundTag peds = data.getCompoundOrEmpty("pedestals");
        if (peds.contains(blockKey(dim, x, y, z))) {
            peds.remove(blockKey(dim, x, y, z));
            setDirty();
        }
    }

    // ---------------- electric machines & energy ----------------

    /** @return the slimefun id tracked at {@code dim;x;y;z}, or {@code null}. */
    public String idAt(String dim, int x, int y, int z) {
        String id = blockId(dim, x, y, z);
        return id.isEmpty() ? null : id;
    }

        /** @return every tracked slimefun block as {@code "dim;x;y;z" -> slimefun_id}.
     *  Live read-only mirror — do not mutate; maintained alongside the NBT store so
     *  per-tick scanners do not copy the whole map every call. */
    public Map<String, String> blockMap() {
        ensureMirror();
        return mirror;
    }

    private final Map<String, String> mirror = new HashMap<>();
    private final Map<String, Map<Long, String>> byPos = new HashMap<>();
    private final Map<String, Set<String>> byId = new HashMap<>();
    private final Map<String, Set<String>> byIdSnapshotCache = new HashMap<>();
    private final Map<String, Set<String>> byChunk = new HashMap<>();
    private final Map<String, Set<String>> byChunkSnapshotCache = new HashMap<>();
    private java.util.Set<String> machineStateKeysCache;
    private boolean mirrorBuilt = false;

    private void ensureMirror() {
        if (mirrorBuilt) return;
        mirror.clear();
        byPos.clear();
        byId.clear();
        byIdSnapshotCache.clear();
        byChunk.clear();
        byChunkSnapshotCache.clear();
        CompoundTag blocks = data.getCompoundOrEmpty("blocks");
        for (String key : blocks.keySet()) {
            String id = blocks.getStringOr(key, "");
            mirror.put(key, id);
            byId.computeIfAbsent(id, k -> new HashSet<>()).add(key);
            String[] parts = key.split(";", 4);
            if (parts.length == 4) {
                try {
                    byPos.computeIfAbsent(parts[0], k -> new HashMap<>()).put(
                            BlockPos.asLong(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                                    Integer.parseInt(parts[3])), id);
                } catch (NumberFormatException ignored) {
                }
            }
            String chunk = chunkKeyForBlockKey(key);
            if (chunk != null) {
                byChunk.computeIfAbsent(chunk, k -> new HashSet<>()).add(key);
            }
        }
        mirrorBuilt = true;
    }

    private static String chunkKey(String dim, int chunkX, int chunkZ) {
        return dim + ";" + chunkX + ";" + chunkZ;
    }

    private static String chunkKeyForBlockKey(String key) {
        String[] parts = key.split(";", 4);
        if (parts.length != 4) {
            return null;
        }
        try {
            return chunkKey(parts[0], Integer.parseInt(parts[1]) >> 4,
                    Integer.parseInt(parts[3]) >> 4);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** @return keys (copied) of tracked blocks with the given slimefun id — O(1) lookup
     *  for per-tick scanners that would otherwise scan the entire block map. */
    public Set<String> keysWithId(String id) {
        ensureMirror();
        return byIdSnapshotCache.computeIfAbsent(id, key -> {
            Set<String> set = byId.get(key);
            return set == null || set.isEmpty() ? Set.of() : Set.copyOf(set);
        });
    }

    /** Keys (copied) of tracked blocks whose slimefun id is in {@code ids}. A
     *  single pass over the id index — for scanners that would otherwise issue
     *  one {@link #keysWithId} lookup (and one snapshot copy) per family id. */
    public Set<String> keysWithAnyId(java.util.Collection<String> ids) {
        ensureMirror();
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, Set<String>> entry : byId.entrySet()) {
            if (ids.contains(entry.getKey())) {
                out.addAll(entry.getValue());
            }
        }
        return out;
    }

    /** Keys whose slimefun id starts with {@code prefix}, copied. This scans only
     *  the distinct-id index rather than every placed block, for ticker families
     *  whose exact item id is data-driven (androids, generators and similar). */
    public Set<String> keysWithIdPrefix(String prefix) {
        ensureMirror();
        Set<String> out = new HashSet<>();
        for (Map.Entry<String, Set<String>> entry : byId.entrySet()) {
            if (entry.getKey().startsWith(prefix)) {
                out.addAll(entry.getValue());
            }
        }
        return Set.copyOf(out);
    }

    /** Keys of tracked blocks in one chunk, copied. Chunk-load reattachment
     *  sweeps use this instead of scanning every placed block in the world. */
    public Set<String> keysInChunk(String dim, int chunkX, int chunkZ) {
        ensureMirror();
        String chunk = chunkKey(dim, chunkX, chunkZ);
        return byChunkSnapshotCache.computeIfAbsent(chunk, key -> {
            Set<String> set = byChunk.get(key);
            return set == null || set.isEmpty() ? Set.of() : Set.copyOf(set);
        });
    }

    /** Mutable per-position machine state (virtual inventory + progress + fuel). */
    public CompoundTag machineState(String key) {
        CompoundTag machines = data.getCompoundOrEmpty("machines");
        if (!machines.contains(key)) {
            CompoundTag state = new CompoundTag();
            machines.put(key, state);
            data.put("machines", machines);
            machineStateKeysCache = null;
            setDirty();
        }
        return machines.getCompoundOrEmpty(key);
    }

    /** Non-creating lookup: null when the block has no machine state. Unlike
     *  {@link #machineState} this does not allocate+persist an empty tag, so tickers
     *  can cheaply skip stateless blocks. */
    public CompoundTag machineStateOrNull(String key) {
        CompoundTag machines = data.getCompoundOrEmpty("machines");
        return machines.contains(key) ? machines.getCompoundOrEmpty(key) : null;
    }

    /** Keys of all blocks carrying machine state — the small working set for
     *  state-driven tickers (vs the full placed-block map). */
    public java.util.Set<String> machineStateKeys() {
        if (machineStateKeysCache == null) {
            machineStateKeysCache = java.util.Set.copyOf(data.getCompoundOrEmpty("machines").keySet());
        }
        return machineStateKeysCache;
    }

    /** Move a machine's state tag to a new position key (android relocation). */
    public void moveMachineState(String fromKey, String toKey) {
        CompoundTag machines = data.getCompoundOrEmpty("machines");
        if (machines.contains(fromKey)) {
            machines.put(toKey, machines.getCompoundOrEmpty(fromKey));
            machines.remove(fromKey);
            data.put("machines", machines);
            machineStateKeysCache = null;
            setDirty();
        }
    }

        /** Flags nested machine-state mutations for saving. */
    public void touchMachines() {
        setDirty();
    }

    /** Removes stored machine state when the block is broken. */
    public void clearMachineState(String key) {
        CompoundTag machines = data.getCompoundOrEmpty("machines");
        if (machines.contains(key)) {
            machines.remove(key);
            data.put("machines", machines); // getCompoundOrEmpty may be a detached copy in 26.3 — write back or the clear never persists
            machineStateKeysCache = null;
            setDirty();
        }
    }

    /** SF4 /sf cleardata: wipes all placed-block data (player data is kept). */
    public void clearBlockData() {
        mirrorBuilt = false;
        mirror.clear();
        byPos.clear();
        byId.clear();
        byIdSnapshotCache.clear();
        byChunk.clear();
        byChunkSnapshotCache.clear();
        machineStateKeysCache = null;
        for (String key : new String[] {
                "blocks", "block_owners", "machines", "charge", "geo", "pedestals",
                "block_inventories"}) {
            if (data.contains(key)) {
                data.remove(key);
            }
        }
        setDirty();
    }

    /** Energy charge stored on an energy-net block. 64-bit since Horizons:
     *  reads accept both the legacy int-saved keys (pre-64-bit worlds) and the
     *  current long form, writes always use the long form. */
    public long charge(String key) {
        net.minecraft.nbt.Tag tag = data.getCompoundOrEmpty("charge").get(key);
        return tag instanceof net.minecraft.nbt.NumericTag numeric ? numeric.longValue() : 0L;
    }

    public void setCharge(String key, long amount) {
        CompoundTag charge = data.getCompoundOrEmpty("charge");
        charge.putLong(key, amount);
        data.put("charge", charge);
        setDirty();
    }

    /** Writes a legacy int-typed charge entry: exists solely so migration tests
     *  can reproduce pre-64-bit save data. Production code must use setCharge. */
    void putLegacyIntCharge(String key, int amount) {
        CompoundTag charge = data.getCompoundOrEmpty("charge");
        charge.putInt(key, amount);
        data.put("charge", charge);
        setDirty();
    }

    public void clearCharge(String key) {
        CompoundTag charge = data.getCompoundOrEmpty("charge");
        if (charge.contains(key)) {
            charge.remove(key);
            setDirty();
        }
    }
}

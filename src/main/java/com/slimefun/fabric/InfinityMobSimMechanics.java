package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * InfinityExpansion Mob Simulation Chamber upstream-exact port:
 * 54-slot chest menu (upstream layout: card input 37, status 10, xp claim 46,
 * outputs 13-16/22-25/31-34/40-43), per-card tier xp and weighted drop tables,
 * energy consumption tier.energy + 150 per slimefun tick, output every 20
 * slimefun ticks (upstream config ticks-per-output default).
 */
public final class InfinityMobSimMechanics implements ModInitializer {

    /** Upstream MobDataTier: xp per output / energy consumed per slimefun tick. */
    private enum Tier {
        PASSIVE(1, 75), NEUTRAL(1, 150), HOSTILE(2, 300),
        ADVANCED(4, 600), MINI_BOSS(32, 4500), BOSS(96, 9000);
        final int xp;
        final int energy;
        Tier(int xp, int energy) {
            this.xp = xp;
            this.energy = energy;
        }
    }

    private record Card(Tier tier, List<String> items, List<Integer> weights, int totalWeight) {
        String randomDrop(net.minecraft.util.RandomSource random) {
            if (items.isEmpty()) {
                return null;
            }
            int roll = random.nextInt(totalWeight);
            int acc = 0;
            for (int i = 0; i < items.size(); i++) {
                acc += weights.get(i);
                if (roll < acc) {
                    return items.get(i);
                }
            }
            return items.get(0);
        }
    }

    private static Card card(Tier tier, Object... drops) {
        List<String> items = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        int total = 0;
        for (int i = 0; i < drops.length; i += 2) {
            items.add((String) drops[i]);
            int w = (Integer) drops[i + 1];
            weights.add(w);
            total += w;
        }
        return new Card(tier, items, weights, total);
    }

    /** Upstream MobData registration: id suffix -> card def. Weights upstream are
     *  relative (RandomizedSet); upstream ENDER_DRAGON has no drops (xp-only). */
    private static final Map<String, Card> CARDS = new HashMap<>();
    static {
        CARDS.put("ZOMBIE_DATA_CARD", card(Tier.HOSTILE, "ROTTEN_FLESH", 1));
        CARDS.put("SLIME_DATA_CARD", card(Tier.NEUTRAL, "SLIME_BALL", 1));
        CARDS.put("MAGMA_CUBE_DATA_CARD", card(Tier.NEUTRAL, "MAGMA_CREAM", 1));
        CARDS.put("COW_DATA_CARD", card(Tier.PASSIVE, "LEATHER", 1, "BEEF", 1));
        CARDS.put("SHEEP_DATA_CARD", card(Tier.PASSIVE, "WHITE_WOOL", 1, "MUTTON", 1, "PINK_WOOL", 10000));
        CARDS.put("SPIDER_DATA_CARD", card(Tier.HOSTILE, "STRING", 1, "SPIDER_EYE", 2));
        CARDS.put("SKELETON_DATA_CARD", card(Tier.HOSTILE, "BONE", 1, "ARROW", 3));
        CARDS.put("WITHER_SKELETON_DATA_CARD", card(Tier.ADVANCED, "BONE", 3, "WITHER_SKELETON_SKULL", 15));
        CARDS.put("ENDERMEN_DATA_CARD", card(Tier.ADVANCED, "ENDER_PEARL", 1));
        CARDS.put("ENDERMAN_DATA_CARD", card(Tier.ADVANCED, "ENDER_PEARL", 1));
        CARDS.put("CREEPER_DATA_CARD", card(Tier.HOSTILE, "GUNPOWDER", 1));
        CARDS.put("GUARDIAN_DATA_CARD", card(Tier.HOSTILE,
                "PRISMARINE_SHARD", 1, "PRISMARINE_CRYSTALS", 2, "COD", 3, "SPONGE", 40));
        CARDS.put("CHICKEN_DATA_CARD", card(Tier.PASSIVE, "CHICKEN", 1, "FEATHER", 2));
        CARDS.put("IRON_GOLEM_DATA_CARD", card(Tier.ADVANCED, "POPPY", 3));
        CARDS.put("BLAZE_DATA_CARD", card(Tier.ADVANCED, "BLAZE_ROD", 1));
        CARDS.put("WITHER_DATA_CARD", card(Tier.MINI_BOSS, "NETHER_STAR", 1));
        CARDS.put("BEE_DATA_CARD", card(Tier.NEUTRAL, "HONEYCOMB", 1));
        CARDS.put("VEX_DATA_CARD", card(Tier.HOSTILE,
                "sf:DYNATECH_VEX_GEM", 9, "sf:DYNATECH_GHOSTLY_ESSENCE", 1));
        CARDS.put("PHANTOM_DATA_CARD", card(Tier.HOSTILE, "PHANTOM_MEMBRANE", 1));
        CARDS.put("VILLAGER_DATA_CARD", card(Tier.NEUTRAL, "EMERALD", 1));
        CARDS.put("WITCH_DATA_CARD", card(Tier.ADVANCED,
                "SUGAR", 1, "REDSTONE", 1, "GLASS_BOTTLE", 1, "GLOWSTONE_DUST", 1));
        // upstream ENDER_DRAGON card registers no drops: xp-only BOSS tier
        CARDS.put("ENDER_DRAGON_DATA_CARD",
                new Card(Tier.BOSS, List.of(), List.of(), 0));
    }

    /** Upstream machine energy drawn per slimefun tick in addition to the card tier. */
    private static final int CHAMBER_ENERGY = 150;
    /** Upstream config mob-simulation-options.ticks-per-output default. */
    private static final int TICKS_PER_OUTPUT = 20;

    // upstream menu layout
    private static final int CARD_SLOT = 37;
    private static final int STATUS_SLOT = 10;
    private static final int XP_SLOT = 46;
    private static final int[] OUTPUT_SLOTS = {
            13, 14, 15, 16, 22, 23, 24, 25, 31, 32, 33, 34, 40, 41, 42, 43};

    private static final Set<String> ACTIVE_CHAMBERS = new HashSet<>();
    private static final Map<String, BlockPos> POSITIONS = new HashMap<>();
    private static MinecraftServer indexedServer;
    private static long indexedBlockVersion;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            BlockPos pos = hit.getBlockPos();
            String id = SlimefunBlocks.idAt(level, pos);
            if ("MOB_SIMULATION_CHAMBER".equals(id) && !sp.isShiftKeyDown()) {
                openMenu(sp, level, pos);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });

        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide()) {
                String key = key(level.dimension().identifier().toString(), pos);
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(InfinityMobSimMechanics::tick);
    }

    // ---------------- menu ----------------

    /** NBT-backed 54-slot container: every slot persists into machine state
     *  "menu" as encoded stacks (empty slots are empty compounds). */
    private static final class ChamberContainer extends net.minecraft.world.SimpleContainer {
        private final SlimefunStorage st;
        private final String key;

        ChamberContainer(SlimefunStorage st, String key) {
            super(54);
            this.st = st;
            this.key = key;
            net.minecraft.nbt.CompoundTag state = st.machineState(key);
            net.minecraft.nbt.ListTag menu = state.getListOrEmpty("menu");
            for (int i = 0; i < 54 && i < menu.size(); i++) {
                net.minecraft.nbt.CompoundTag tag = menu.getCompoundOrEmpty(i);
                if (!tag.isEmpty()) {
                    super.setItem(i, com.slimefun.fabric.electric.Electric.decodeStack(tag));
                }
            }
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            super.setItem(slot, stack);
            persist(slot, stack);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            for (int i = 0; i < 54; i++) {
                persist(i, getItem(i));
            }
        }

        private void persist(int slot, ItemStack stack) {
            net.minecraft.nbt.CompoundTag state = st.machineState(key);
            net.minecraft.nbt.ListTag menu = state.getListOrEmpty("menu");
            while (menu.size() < 54) {
                menu.add(new net.minecraft.nbt.CompoundTag());
            }
            menu.set(slot, stack.isEmpty()
                    ? new net.minecraft.nbt.CompoundTag()
                    : com.slimefun.fabric.electric.Electric.encodeStack(stack));
            state.put("menu", menu);
            st.touchMachines();
        }
    }

    private static void openMenu(ServerPlayer player, net.minecraft.world.level.Level level, BlockPos pos) {
        String key = key(level.dimension().identifier().toString(), pos);
        SlimefunStorage storage = SlimefunStorage.get(player.level().getServer());
        ChamberContainer container = new ChamberContainer(storage, key);
        player.openMenu(new net.minecraft.world.SimpleMenuProvider((containerId, inventory, p) ->
                new net.minecraft.world.inventory.ChestMenu(
                        net.minecraft.world.inventory.MenuType.GENERIC_9x6, containerId, inventory, container, 6) {
                    @Override
                    public void clicked(int slotId, int button, net.minecraft.world.inventory.ContainerInput type,
                            net.minecraft.world.entity.player.Player clicker) {
                        if (slotId == XP_SLOT && clicker instanceof ServerPlayer sp) {
                            // upstream: clicking the xp pane claims accumulated xp
                            net.minecraft.nbt.CompoundTag state = storage.machineState(key);
                            int xp = state.getIntOr("xp", 0);
                            if (xp > 0) {
                                sp.giveExperiencePoints(xp);
                                state.putInt("xp", 0);
                                storage.touchMachines();
                                sp.level().playSound(null, sp.blockPosition(), net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                            }
                            return;
                        }
                        if (slotId >= 0 && slotId < 54 && slotId != CARD_SLOT && !isOutput(slotId)) {
                            // decorative/status slots are inert
                            return;
                        }
                        super.clicked(slotId, button, type, clicker);
                        // enforce: card slot accepts only data cards
                        ItemStack inCard = container.getItem(CARD_SLOT);
                        if (!inCard.isEmpty() && !CARDS.containsKey(SlimefunItems.idOf(inCard))) {
                            // not a data card: eject back to the player
                            if (!clicker.getInventory().add(inCard.copy())) {
                                clicker.drop(inCard.copy(), false, net.minecraft.util.Prediction.SERVER_ONLY);
                            }
                            container.setItem(CARD_SLOT, ItemStack.EMPTY);
                        }
                        // enforce: outputs are extract-only — move anything placed there back
                        for (int out : OUTPUT_SLOTS) {
                            ItemStack s = container.getItem(out);
                            if (!s.isEmpty() && SlimefunItems.idOf(s) != null
                                    && SlimefunItems.idOf(s).endsWith("_DATA_CARD")) {
                                // cards never belong in outputs
                                if (!clicker.getInventory().add(s.copy())) {
                                    clicker.drop(s.copy(), false, net.minecraft.util.Prediction.SERVER_ONLY);
                                }
                                container.setItem(out, ItemStack.EMPTY);
                            }
                        }
                    }

                    private boolean isOutput(int slot) {
                        for (int o : OUTPUT_SLOTS) {
                            if (o == slot) {
                                return true;
                            }
                        }
                        return false;
                    }

                    @Override
                    public ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int index) {
                        // shift-click from player inventory targets the card slot only
                        net.minecraft.world.inventory.Slot slot = getSlot(index);
                        if (!slot.hasItem()) {
                            return ItemStack.EMPTY;
                        }
                        ItemStack stack = slot.getItem();
                        ItemStack copy = stack.copy();
                        if (index >= 54) {
                            String sid = SlimefunItems.idOf(stack);
                            if (sid != null && CARDS.containsKey(sid)) {
                                if (!moveItemStackTo(stack, CARD_SLOT, CARD_SLOT + 1, false)) {
                                    return ItemStack.EMPTY;
                                }
                            } else {
                                return ItemStack.EMPTY;
                            }
                        } else {
                            if (!moveItemStackTo(stack, 54, slots.size(), true)) {
                                return ItemStack.EMPTY;
                            }
                        }
                        if (stack.isEmpty()) {
                            slot.setByPlayer(ItemStack.EMPTY);
                        } else {
                            slot.setChanged();
                        }
                        return copy;
                    }
                }, com.slimefun.fabric.ComputerGui.windowTitle("Mob Simulation Chamber", "magic")));
        paintStatus(container, key, storage);
    }

    /** Status/xp panes are visible items (lime glass) rendered into the menu —
     *  they carry state the player can read without the resource pack. */
    private static void paintStatus(ChamberContainer container, String key, SlimefunStorage storage) {
        net.minecraft.nbt.CompoundTag state = storage.machineState(key);
        int xp = state.getIntOr("xp", 0);
        ItemStack xpPane = new ItemStack(Items.STAINED_GLASS_PANE.lime());
        xpPane.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal("Stored xp: " + xp));
        xpPane.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(List.of(Component.literal("> Click to claim"))));
        // paint into a slot the container does not persist as user storage: use
        // status/xp slots via direct super access — they are deco positions.
        container.setItem(STATUS_SLOT, xpPane.copy());
        container.setItem(XP_SLOT, xpPane);
    }

    // ---------------- ticking ----------------

    private static void tick(MinecraftServer server) {
        if (server.getTickCount() % com.slimefun.fabric.electric.Electric.TICK_INTERVAL != 0) {
            return;
        }
        SlimefunStorage storage = SlimefunStorage.get(server);
        refreshChamberIndex(server, storage);
        Map<String, String> blocks = storage.blockMap();
        for (String key : new ArrayList<>(ACTIVE_CHAMBERS)) {
            BlockPos pos = POSITIONS.get(key);
            if (pos == null) {
                ACTIVE_CHAMBERS.remove(key);
                continue;
            }
            String[] parts = key.split(";", 4);
            if (parts.length != 4) {
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
                continue;
            }
            ServerLevel level;
            try {
                ResourceKey<Level> dimension =
                        ResourceKey.create(Registries.DIMENSION, Identifier.parse(parts[0]));
                level = server.getLevel(dimension);
            } catch (IllegalArgumentException exception) {
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
                continue;
            }
            if (level == null || !level.hasChunkAt(pos)) {
                continue;
            }
            if (!"MOB_SIMULATION_CHAMBER".equals(SlimefunBlocks.idAt(level, pos))) {
                ACTIVE_CHAMBERS.remove(key);
                POSITIONS.remove(key);
                continue;
            }

            tickChamber(storage, blocks, level, key);
        }
    }

    /** One slimefun tick of one chamber; package-visible for behavioral tests. */
    static void tickChamber(SlimefunStorage storage, Map<String, String> blocks,
            ServerLevel level, String key) {
        var state = storage.machineState(key);
        net.minecraft.nbt.ListTag menu = state.getListOrEmpty("menu");
        if (menu.size() <= CARD_SLOT) {
            return;
        }
        net.minecraft.nbt.CompoundTag cardTag = menu.getCompoundOrEmpty(CARD_SLOT);
        if (cardTag.isEmpty()) {
            return;
        }
        ItemStack cardStack = com.slimefun.fabric.electric.Electric.decodeStack(cardTag);
        String cardId = SlimefunItems.idOf(cardStack);
        Card card = CARDS.get(cardId);
        if (card == null || Addons.disabled(cardId)) {
            return;
        }

        // upstream: energy consumed every slimefun tick; no charge = no work
        int cost = card.tier().energy + CHAMBER_ENERGY;
        if (!InfinityQuarryMechanics.consumeEnergy(storage, key, cost)) {
            return;
        }

        // upstream: drops+xp every TICKS_PER_OUTPUT slimefun ticks
        int counter = state.getIntOr("sim_counter", 0) + 1;
        state.putInt("sim_counter", counter);
        if (counter % TICKS_PER_OUTPUT != 0) {
            storage.touchMachines();
            return;
        }
        state.putInt("xp", state.getIntOr("xp", 0) + card.tier().xp);

        // weighted random drop into output slots (skip when full, matching
        // upstream fits() check — output is simply not produced)
        String dropId = card.randomDrop(level.getRandom());
        if (dropId != null && dropId.startsWith("sf:")) {
            insertOutput(state, SlimefunItems.stack(dropId.substring("sf:".length())));
        } else if (dropId != null) {
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getValue(Identifier.withDefaultNamespace(dropId.toLowerCase()));
            if (item != null && item != Items.AIR) {
                insertOutput(state, new ItemStack(item));
            }
        }
        storage.touchMachines();
    }

    private static void insertOutput(net.minecraft.nbt.CompoundTag state, ItemStack stack) {
        net.minecraft.nbt.ListTag menu = state.getListOrEmpty("menu");
        while (menu.size() < 54) {
            menu.add(new net.minecraft.nbt.CompoundTag());
        }
        // merge pass then empty-slot pass across output slots only
        for (int pass = 0; pass < 2; pass++) {
            for (int out : OUTPUT_SLOTS) {
                net.minecraft.nbt.CompoundTag tag = menu.getCompoundOrEmpty(out);
                ItemStack existing = tag.isEmpty()
                        ? ItemStack.EMPTY
                        : com.slimefun.fabric.electric.Electric.decodeStack(tag);
                if (pass == 0) {
                    if (!existing.isEmpty()
                            && ItemStack.isSameItemSameComponents(existing, stack)
                            && existing.getCount() + stack.getCount() <= existing.getMaxStackSize()) {
                        existing.grow(stack.getCount());
                        menu.set(out, com.slimefun.fabric.electric.Electric.encodeStack(existing));
                        state.put("menu", menu);
                        return;
                    }
                } else if (existing.isEmpty()) {
                    menu.set(out, com.slimefun.fabric.electric.Electric.encodeStack(stack));
                    state.put("menu", menu);
                    return;
                }
            }
        }
    }

    private static void refreshChamberIndex(MinecraftServer server, SlimefunStorage storage) {
        if (indexedServer == server && indexedBlockVersion == storage.blockVersion()) {
            return;
        }
        indexedServer = server;
        indexedBlockVersion = storage.blockVersion();
        ACTIVE_CHAMBERS.clear();
        POSITIONS.clear();
        for (String key : storage.keysWithId("MOB_SIMULATION_CHAMBER")) {
            add(key);
        }
    }

    private static void add(String key) {
        String[] parts = key.split(";", 4);
        if (parts.length != 4) {
            return;
        }
        try {
            BlockPos pos = new BlockPos(
                    Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
            ACTIVE_CHAMBERS.add(key);
            POSITIONS.put(key, pos);
        } catch (NumberFormatException ignored) {}
    }

    private static String key(String dimension, BlockPos pos) {
        return dimension + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}

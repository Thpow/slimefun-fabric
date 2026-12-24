package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.CombatRules;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * Remaining SlimefunWarfare item and Power Suit module mechanics:
 * <ul>
 *   <li>{@code RADIO} encryption key prompt and XOR-shifted radio chat
 *       ({@code items/Radio.java} + {@code listeners/ChatListener.java})</li>
 *   <li>Missing Power Suit modules: {@code NANOFIBER_CUSHION},
 *       {@code MINI_JETS}, {@code REACTION_WHEELS}
 *       ({@code items/powersuits/Module.java},
 *        {@code listeners/ModuleListener.java},
 *        {@code SlimefunWarfare.java})</li>
 *   <li>{@code MODULE_MANIPULATOR} GUI block
 *       ({@code items/powersuits/ModuleManipulator.java})</li>
 *   <li>{@code DUMMY} spawn egg and hit/remove behavior
 *       ({@code items/Dummy.java} + {@code listeners/HitListener.java})</li>
 *   <li>{@code ENERGY_BLADE} charge gate and 5 J drain per hit
 *       ({@code items/EnergyBlade.java} + {@code listeners/HitListener.java})</li>
 * </ul>
 *
 * <p>All user-facing state (Radio encryption key, installed Power Suit modules,
 * Energy Blade charge) is persisted strictly in visible item lore.
 */
public final class WarfareMachinesItems {

    // ---- Radio ----
    public static final String RADIO_KEY_PREFIX = "Encryption Key: ";

    // ---- Power Suit modules (matches PowerSuitMechanics lore format) ----
    private static final String MODULE_PREFIX = "Installed Power Suit Module: ";
    public static final float NANOFIBER_COST = 5.0f;
    public static final float MINI_JETS_COST = 8.0f;
    public static final float REACTION_WHEELS_COST = 5.0f;
    private static final int POWER_SUIT_TICK_INTERVAL = 20;
    private static final int FLIGHT_PARTICLE_INTERVAL = 4;

    private record ModuleRule(EquipmentSlot allowedSlot, float cost) {}

    private static final Map<String, ModuleRule> ALL_MODULES = Map.ofEntries(
            Map.entry("NANOFIBER_CUSHION", new ModuleRule(EquipmentSlot.FEET, 5.0f)),
            Map.entry("MINI_JETS", new ModuleRule(EquipmentSlot.FEET, 8.0f)),
            Map.entry("LIFE_SUPPORT", new ModuleRule(EquipmentSlot.CHEST, 5.0f)),
            Map.entry("HEAT_SINKS", new ModuleRule(EquipmentSlot.CHEST, 1.0f)),
            Map.entry("HYDRAULICS", new ModuleRule(EquipmentSlot.CHEST, 3.0f)),
            Map.entry("REACTION_WHEELS", new ModuleRule(EquipmentSlot.LEGS, 5.0f)),
            Map.entry("ENERGY_SHIELD", new ModuleRule(EquipmentSlot.CHEST, 3.0f)),
            Map.entry("AQUAMASK", new ModuleRule(EquipmentSlot.HEAD, 2.0f)),
            Map.entry("AUXILIARY_GENERATOR", new ModuleRule(null, 5.0f)),
            Map.entry("ELECTRONIC_SPRINGS", new ModuleRule(EquipmentSlot.LEGS, 3.0f)),
            Map.entry("MINI_PISTONS", new ModuleRule(EquipmentSlot.CHEST, 3.0f)));

    private static final Set<String> EXTRA_MODULES = Set.of(
            "NANOFIBER_CUSHION", "MINI_JETS", "REACTION_WHEELS");

    private static final Set<UUID> MINI_JETS_FLYING = new HashSet<>();
    private static final Set<UUID> WAS_SPRINTING = new HashSet<>();

    // ---- Module Manipulator layout (ModuleManipulator.java) ----
    public static final int MANIP_SUIT_MARKER = 1;
    public static final int MANIP_INSTALLED_BOOK = 3;
    public static final int MANIP_SUIT_SLOT = 10;
    public static final int MANIP_MODULE_MARKER = 28;
    public static final int MANIP_INSTALL_BUTTON = 30;
    public static final int MANIP_MODULE_SLOT = 37;
    public static final int[] MANIP_OUTPUT_SLOTS = {24, 25};
    private static final int[] MANIP_BACKGROUND = {
        0, 2, 4, 5, 6, 7, 8, 9, 11, 12, 13, 18, 19, 20, 21, 22,
        27, 29, 31, 36, 38, 39, 40, 41, 42, 43, 44
    };
    private static final int[] MANIP_BORDER = {14, 15, 16, 17, 23, 26, 32, 33, 34, 35};

    // ---- Dummy ----
    public static final String DUMMY_TAG = "slimefun_dummy";

    // ---- Energy Blade ----
    public static final float ENERGY_BLADE_MAX_CHARGE = 2500.0f;
    public static final float ENERGY_BLADE_COST = 5.0f;
    private static final String ENERGY_BLADE_LORE_PREFIX = "⇨ ⚡ ";

    private WarfareMachinesItems() {}

    static void register() {
        Map<UUID, BlockPos> stoneBreaks = new HashMap<>();
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            if (!level.isClientSide() && state.is(Blocks.STONE) && SlimefunBlocks.idAt(level, pos) == null) {
                stoneBreaks.put(player.getUUID(), pos.immutable());
            } else {
                stoneBreaks.remove(player.getUUID());
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (level instanceof ServerLevel serverLevel && pos.equals(stoneBreaks.remove(player.getUUID()))) {
                dropBorax(serverLevel, pos, state, level.getRandom().nextDouble());
            }
        });
        UseItemCallback.EVENT.register(WarfareMachinesItems::onUseItem);
        UseBlockCallback.EVENT.register(WarfareMachinesItems::onUseBlock);
        UseEntityCallback.EVENT.register(WarfareMachinesItems::onUseEntity);
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(WarfareMachinesItems::onAllowDamage);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damage, blocked) -> {
            if (!blocked && entity instanceof Enderman enderman
                    && source.getDirectEntity() instanceof ServerPlayer player) {
                enderman.setTarget(player);
                enderman.setPersistentAngerTarget(EntityReference.of(player));
                enderman.startPersistentAngerTimer();
            }
        });
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(
                (message, sender, params) -> onChatMessage(sender, message.signedBody().content()));
        ServerTickEvents.END_SERVER_TICK.register(WarfareMachinesItems::onServerTick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.getPlayer().getUUID();
            stoneBreaks.remove(id);
            MINI_JETS_FLYING.remove(id);
            WAS_SPRINTING.remove(id);
        });
    }

    static void dropBorax(ServerLevel level, BlockPos pos, BlockState state, double roll) {
        if (roll < 0.02 && state.is(Blocks.STONE) && SlimefunBlocks.idAt(level, pos) == null
                && !SlimefunItems.disabledFor(level.getServer(), "BORAX")) {
            Block.popResource(level, pos, SlimefunItems.stack("BORAX"));
        }
    }

    // ---------------- Radio (Radio.java + ChatListener.java) ----------------

    private static InteractionResult onUseItem(Player player, Level level, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        if ("RADIO".equals(SlimefunItems.idOf(held))) {
            promptRadioKey(sp, held);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    private static void promptRadioKey(ServerPlayer player, ItemStack radio) {
        player.sendSystemMessage(Component.literal("Enter a new encryption key:")
                .withStyle(ChatFormatting.YELLOW));
        ChatInput.await(player, key -> setRadioKey(radio, key));
    }

    /** Persists the Radio encryption key in visible item lore. */
    public static void setRadioKey(ItemStack radio, String key) {
        List<Component> lines = lore(radio);
        lines.removeIf(line -> line.getString().startsWith(RADIO_KEY_PREFIX));
        if (key != null && !key.isEmpty()) {
            lines.add(Component.literal(RADIO_KEY_PREFIX + key)
                    .withStyle(ChatFormatting.GRAY));
        }
        radio.set(DataComponents.LORE, new ItemLore(lines));
    }

    /** Reads the Radio encryption key from visible item lore, or null if unset. */
    public static String getRadioKey(ItemStack radio) {
        for (Component line : lore(radio)) {
            String text = line.getString();
            if (text.startsWith(RADIO_KEY_PREFIX)) {
                return text.substring(RADIO_KEY_PREFIX.length());
            }
        }
        return null;
    }

    /**
     * Exact upstream ChatListener cipher: repeats {@code key}, XORs each
     * character, and shifts by +20. Returns {@code text} unchanged when key is
     * null or empty (avoiding upstream's divide-by-zero on empty keys).
     */
    public static String encrypt(String text, String key) {
        if (key == null || key.isEmpty()) {
            return text;
        }
        String repeated = repeatKey(text.length(), key);
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            out.append((char) ((text.charAt(i) ^ repeated.charAt(i)) + 20));
        }
        return out.toString();
    }

    /** Exact inverse of {@link #encrypt(String, String)}. */
    public static String decrypt(String encrypted, String key) {
        if (key == null || key.isEmpty()) {
            return encrypted;
        }
        String repeated = repeatKey(encrypted.length(), key);
        StringBuilder out = new StringBuilder(encrypted.length());
        for (int i = 0; i < encrypted.length(); i++) {
            out.append((char) ((encrypted.charAt(i) - 20) ^ repeated.charAt(i)));
        }
        return out.toString();
    }

    private static String repeatKey(int length, String key) {
        StringBuilder builder = new StringBuilder();
        int repeats = (length / key.length()) + 1;
        for (int i = 0; i < repeats; i++) {
            builder.append(key);
        }
        return builder.toString();
    }

    private static boolean onChatMessage(ServerPlayer sender, String messageText) {
        ItemStack held = sender.getMainHandItem();
        if (!"RADIO".equals(SlimefunItems.idOf(held))) {
            return true;
        }
        String key = getRadioKey(held);
        if (messageText.equals(key)) {
            // Upstream: don't leak the encryption key in radio chat.
            return false;
        }
        String encrypted = encrypt(messageText, key);
        MinecraftServer server = sender.level().getServer();
        String senderName = sender.getDisplayName().getString();
        for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
            var inv = recipient.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack item = inv.getItem(i);
                if ("RADIO".equals(SlimefunItems.idOf(item))) {
                    String decrypted = decrypt(encrypted, getRadioKey(item));
                    recipient.sendSystemMessage(radioMessage(senderName, decrypted));
                }
            }
        }
        return false;
    }

    static Component radioMessage(String sender, String message) {
        return Component.literal("[Radio Message] ").withStyle(ChatFormatting.BLUE)
                .append(Component.literal("<" + sender + "> " + message).withStyle(ChatFormatting.WHITE))
                .withStyle(style -> style.withHoverEvent(new HoverEvent.ShowText(
                        Component.literal("This message was sent using a Radio"))));
    }

    // ---------------- Block & entity use ----------------

    private static InteractionResult onUseBlock(
            Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                || !(player instanceof ServerPlayer sp)
                || !(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        ItemStack main = player.getMainHandItem();
        String mainId = SlimefunItems.idOf(main);

        if ("RADIO".equals(mainId)) {
            promptRadioKey(sp, main);
            return InteractionResult.CONSUME;
        }
        if ("DUMMY".equals(mainId)) {
            spawnDummy(sp, serverLevel, hit.getBlockPos().relative(hit.getDirection()), main);
            return InteractionResult.SUCCESS;
        }
        if ("LANTHANUM_INGOT".equals(mainId)
                && player.mayBuild()
                && !SlimefunItems.disabledFor(serverLevel.getServer(), mainId)
                && Researches.isUnlocked(player, mainId)) {
            BlockPos adjacent = hit.getBlockPos().relative(hit.getDirection());
            if (serverLevel.isEmptyBlock(adjacent)) {
                serverLevel.setBlockAndUpdate(adjacent, BaseFireBlock.getState(serverLevel, adjacent));
            }
            return InteractionResult.SUCCESS;
        }
        // Install the 3 extra modules via offhand suit + mainhand module, matching PowerSuitMechanics.
        if (mainId != null && EXTRA_MODULES.contains(mainId) && installModule(player.getOffhandItem(), main)) {
            main.shrink(1);
            SlimefunItems.SfItem def = SlimefunItems.get(mainId);
            String name = def == null ? mainId : def.name().getString();
            player.sendSystemMessage(Component.literal("Installed " + name + " on the Power Suit."));
            return InteractionResult.SUCCESS;
        }
        if ("MODULE_MANIPULATOR".equals(SlimefunBlocks.idAt(level, hit.getBlockPos()))) {
            openModuleManipulator(sp);
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult onUseEntity(
            Player player, Level level, InteractionHand hand, Entity entity, EntityHitResult hit) {
        if (level.isClientSide() || hand != InteractionHand.MAIN_HAND
                || !entity.entityTags().contains(DUMMY_TAG)) {
            return InteractionResult.PASS;
        }
        entity.discard();
        if (SlimefunItems.get("DUMMY") != null) {
            Block.popResource(level, entity.blockPosition(), SlimefunItems.stack("DUMMY"));
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    // ---------------- Power Suit extra modules ----------------

    /**
     * Installs any of the 11 upstream Power Suit modules using the exact
     * visible-lore format owned by {@link PowerSuitMechanics}.
     */
    public static boolean installModule(ItemStack suit, ItemStack moduleStack) {
        String suitId = SlimefunItems.idOf(suit);
        String moduleId = SlimefunItems.idOf(moduleStack);
        EquipmentSlot slot = suitSlot(suitId);
        ModuleRule rule = moduleId == null ? null : ALL_MODULES.get(moduleId);
        if (slot == null || rule == null
                || (rule.allowedSlot() != null && rule.allowedSlot() != slot)) {
            return false;
        }
        List<Component> lines = lore(suit);
        lines.add(Component.literal(MODULE_PREFIX + moduleId));
        suit.set(DataComponents.LORE, new ItemLore(lines));
        return true;
    }

    /** Pops and returns the last installed Power Suit module ID, or null if none. */
    public static String popLastModule(ItemStack suit) {
        List<Component> lines = lore(suit);
        for (int i = lines.size() - 1; i >= 0; i--) {
            String text = lines.get(i).getString();
            if (text.startsWith(MODULE_PREFIX)) {
                String id = text.substring(MODULE_PREFIX.length());
                lines.remove(i);
                suit.set(DataComponents.LORE, new ItemLore(lines));
                return id;
            }
        }
        return null;
    }

    /** Lists installed module IDs in install order from visible lore. */
    public static List<String> installedModules(ItemStack suit) {
        List<String> result = new ArrayList<>();
        for (Component line : lore(suit)) {
            String text = line.getString();
            if (text.startsWith(MODULE_PREFIX)) {
                result.add(text.substring(MODULE_PREFIX.length()));
            }
        }
        return result;
    }

    public static boolean hasModule(ItemStack suit, String moduleId) {
        return moduleId != null && installedModules(suit).contains(moduleId);
    }

    /**
     * Evaluates the Mini Jets flight toggle and 8 J/s flying drain for
     * {@code player}. Exposed for GameTests.
     */
    public static void tickMiniJets(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) {
            return;
        }
        tickMiniJetsUnchecked(player);
    }

    /**
     * Mini-jets logic without the creative/spectator gate. GameTest mock
     * players hardcode {@code gameMode()} to CREATIVE, so behavioral tests
     * exercise this directly; the gate itself is upstream SlimefunWarfare
     * behavior (PowerSuit tick skips creative/spectator).
     */
    public static void tickMiniJetsUnchecked(ServerPlayer player) {
        UUID uuid = player.getUUID();
        ItemStack boots = player.getItemBySlot(EquipmentSlot.FEET);
        boolean hasJets = "POWER_SUIT_BOOTS".equals(SlimefunItems.idOf(boots))
                && hasModule(boots, "MINI_JETS");
        var abilities = player.getAbilities();
        if (hasJets) {
            if (!abilities.mayfly) {
                abilities.mayfly = true;
                player.onUpdateAbilities();
                MINI_JETS_FLYING.add(uuid);
            }
            if (abilities.flying) {
                float charge = PowerSuitMechanics.charge(boots);
                if (charge < MINI_JETS_COST) {
                    abilities.flying = false;
                    abilities.mayfly = false;
                    player.onUpdateAbilities();
                    MINI_JETS_FLYING.remove(uuid);
                } else {
                    PowerSuitMechanics.setCharge(boots, charge - MINI_JETS_COST);
                }
            }
        } else if (MINI_JETS_FLYING.remove(uuid)) {
            abilities.flying = false;
            abilities.mayfly = false;
            player.onUpdateAbilities();
        }
    }

    /**
     * Evaluates Reaction Wheels sprint transitions (Speed III + 5 J drain on
     * sprint start; removes Speed on sprint stop). Exposed for GameTests.
     */
    public static void updateReactionWheels(ServerPlayer player, boolean sprinting) {
        UUID uuid = player.getUUID();
        boolean wasSprinting = WAS_SPRINTING.contains(uuid);
        if (sprinting == wasSprinting) {
            return;
        }
        if (sprinting) {
            WAS_SPRINTING.add(uuid);
        } else {
            WAS_SPRINTING.remove(uuid);
        }
        ItemStack legs = player.getItemBySlot(EquipmentSlot.LEGS);
        if (!"POWER_SUIT_LEGGINGS".equals(SlimefunItems.idOf(legs))
                || !hasModule(legs, "REACTION_WHEELS")) {
            return;
        }
        if (sprinting) {
            float charge = PowerSuitMechanics.charge(legs);
            if (charge >= REACTION_WHEELS_COST) {
                player.addEffect(new MobEffectInstance(
                        MobEffects.SPEED, Integer.MAX_VALUE, 2, false, false, false));
                PowerSuitMechanics.setCharge(legs, charge - REACTION_WHEELS_COST);
            }
        } else {
            player.removeEffect(MobEffects.SPEED);
        }
    }

    private static void onServerTick(MinecraftServer server) {
        int tick = server.getTickCount();
        boolean suitTick = tick % POWER_SUIT_TICK_INTERVAL == 0;
        boolean particleTick = tick % FLIGHT_PARTICLE_INTERVAL == 0;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            updateReactionWheels(player, player.isSprinting());
            if (suitTick) {
                tickMiniJets(player);
            }
            if (particleTick && MINI_JETS_FLYING.contains(player.getUUID())
                    && player.getAbilities().flying
                    && player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        player.getX(), player.getY() - 1.0, player.getZ(),
                        20, 0.5, 0.5, 0.5, 0.0);
            }
        }
    }

    // ---------------- Damage events (Nanofiber Cushion, Dummy, Energy Blade) ----------------

    static boolean onAllowDamage(LivingEntity entity, DamageSource source, float amount) {
        // Nanofiber Cushion: cancel fall damage for 5 J.
        if (entity instanceof ServerPlayer victim && source.is(DamageTypes.FALL)) {
            ItemStack boots = victim.getItemBySlot(EquipmentSlot.FEET);
            if ("POWER_SUIT_BOOTS".equals(SlimefunItems.idOf(boots))
                    && hasModule(boots, "NANOFIBER_CUSHION")) {
                float charge = PowerSuitMechanics.charge(boots);
                if (charge >= NANOFIBER_COST) {
                    PowerSuitMechanics.setCharge(boots, charge - NANOFIBER_COST);
                    return false;
                }
            }
        }

        if (entity instanceof ServerPlayer player && PowerSuitMechanics.wearsFullSuit(player)
                && (source.is(DamageTypes.FLY_INTO_WALL)
                || source.getDirectEntity() instanceof net.minecraft.world.entity.animal.bee.Bee)) {
            return false;
        }

        // Energy Blade: require and drain 5 J on melee hit.
        if (source.getEntity() instanceof ServerPlayer attacker
                && source.getDirectEntity() == attacker) {
            ItemStack held = attacker.getMainHandItem();
            if ("ENERGY_BLADE".equals(SlimefunItems.idOf(held))) {
                float charge = energyBladeCharge(held);
                if (charge < ENERGY_BLADE_COST) {
                    entity.setRemainingFireTicks(0);
                    return false;
                }
                setEnergyBladeCharge(held, charge - ENERGY_BLADE_COST);
            }
            if (entity.entityTags().contains(DUMMY_TAG) && entity.level() instanceof ServerLevel level) {
                attacker.sendOverlayMessage(Component.literal(
                        "You have dealt " + Math.round(dummyDamage(level, entity, source, amount))
                                + " half-hearts of damage").withStyle(ChatFormatting.RED));
                return false;
            }
        }
        return true;
    }

    static float dummyDamage(ServerLevel level, LivingEntity entity, DamageSource source, float damage) {
        if (!source.is(DamageTypeTags.BYPASSES_ARMOR)) {
            damage = CombatRules.getDamageAfterAbsorb(entity, damage, source,
                    entity.getArmorValue(), (float) entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        }
        if (!source.is(DamageTypeTags.BYPASSES_EFFECTS)) {
            MobEffectInstance resistance = entity.getEffect(MobEffects.RESISTANCE);
            if (resistance != null && !source.is(DamageTypeTags.BYPASSES_RESISTANCE)) {
                damage *= Math.max(0, 1 - 0.2f * (resistance.getAmplifier() + 1));
            }
            if (!source.is(DamageTypeTags.BYPASSES_ENCHANTMENTS)) {
                damage = CombatRules.getDamageAfterMagicAbsorb(
                        damage, EnchantmentHelper.getDamageProtection(level, entity, source));
            }
        }
        return Math.max(0, damage - entity.getAbsorptionAmount());
    }

    // ---------------- Module Manipulator GUI (ModuleManipulator.java) ----------------

    private static void openModuleManipulator(ServerPlayer player) {
        SimpleContainer container = new SimpleContainer(45);
        ItemStack bg = menuIcon(new ItemStack(Items.STAINED_GLASS_PANE.black()), " ");
        ItemStack border = menuIcon(new ItemStack(Items.STAINED_GLASS_PANE.orange()), " ");
        for (int i : MANIP_BACKGROUND) {
            container.setItem(i, bg.copy());
        }
        for (int i : MANIP_BORDER) {
            container.setItem(i, border.copy());
        }
        container.setItem(MANIP_INSTALL_BUTTON,
                menuIcon(new ItemStack(Items.REDSTONE), "Install/Uninstall Module"));
        container.setItem(MANIP_INSTALLED_BOOK,
                menuIcon(new ItemStack(Items.BOOK), "Installed Modules (Click to Refresh)"));
        container.setItem(MANIP_SUIT_MARKER,
                menuIcon(new ItemStack(Items.IRON_HELMET), "Place Suit Piece Here"));
        container.setItem(MANIP_MODULE_MARKER,
                menuIcon(new ItemStack(Items.PLAYER_HEAD), "Place Module Here"));

        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, viewer) -> new ChestMenu(
                        MenuType.GENERIC_9x5, syncId, inv, container, 5) {
                    @Override
                    public void clicked(int slotId, int button, ContainerInput input, Player clicker) {
                        if (slotId == MANIP_INSTALLED_BOOK) {
                            refreshManipulatorBook(container);
                            return;
                        }
                        if (slotId == MANIP_INSTALL_BUTTON) {
                            applyManipulator(container);
                            return;
                        }
                        if (slotId >= 0 && slotId < 45
                                && slotId != MANIP_SUIT_SLOT
                                && slotId != MANIP_MODULE_SLOT
                                && slotId != MANIP_OUTPUT_SLOTS[0]
                                && slotId != MANIP_OUTPUT_SLOTS[1]) {
                            return;
                        }
                        super.clicked(slotId, button, input, clicker);
                    }

                    @Override
                    public void removed(Player closing) {
                        super.removed(closing);
                        for (int slot : new int[] {
                            MANIP_SUIT_SLOT, MANIP_MODULE_SLOT,
                            MANIP_OUTPUT_SLOTS[0], MANIP_OUTPUT_SLOTS[1]
                        }) {
                            ItemStack item = container.removeItemNoUpdate(slot);
                            if (!item.isEmpty() && !closing.getInventory().add(item)) {
                                closing.drop(item, false, Prediction.SERVER_ONLY);
                            }
                        }
                    }
                },
                Component.literal("Module Manipulator")));
    }

    /**
     * Executes the Module Manipulator install/uninstall action against
     * {@code container}. Exposed for GameTests.
     */
    public static boolean applyManipulator(SimpleContainer container) {
        ItemStack suit = container.getItem(MANIP_SUIT_SLOT);
        if (suit.isEmpty() || suitSlot(SlimefunItems.idOf(suit)) == null) {
            return false;
        }
        ItemStack module = container.getItem(MANIP_MODULE_SLOT);
        if (!module.isEmpty()) {
            ItemStack updated = suit.copyWithCount(1);
            if (!installModule(updated, module)) {
                return false;
            }
            if (!pushOutput(container, updated)) {
                return false;
            }
            suit.shrink(1);
            module.shrink(1);
            container.setItem(MANIP_SUIT_SLOT, suit.isEmpty() ? ItemStack.EMPTY : suit);
            container.setItem(MANIP_MODULE_SLOT, module.isEmpty() ? ItemStack.EMPTY : module);
            return true;
        }
        ItemStack updated = suit.copyWithCount(1);
        String popped = popLastModule(updated);
        if (!pushOutput(container, updated)) {
            return false;
        }
        suit.shrink(1);
        container.setItem(MANIP_SUIT_SLOT, suit.isEmpty() ? ItemStack.EMPTY : suit);
        if (popped != null && SlimefunItems.get(popped) != null) {
            pushOutput(container, SlimefunItems.stack(popped));
        }
        return true;
    }

    /** Updates the installed-modules book lore from the suit in {@link #MANIP_SUIT_SLOT}. */
    public static void refreshManipulatorBook(SimpleContainer container) {
        ItemStack suit = container.getItem(MANIP_SUIT_SLOT);
        if (suit.isEmpty() || suitSlot(SlimefunItems.idOf(suit)) == null) {
            return;
        }
        ItemStack book = container.getItem(MANIP_INSTALLED_BOOK);
        List<Component> lines = new ArrayList<>();
        for (String id : installedModules(suit)) {
            SlimefunItems.SfItem def = SlimefunItems.get(id);
            lines.add(def != null ? def.name() : Component.literal(id));
        }
        book.set(DataComponents.LORE, new ItemLore(lines));
        container.setChanged();
    }

    private static boolean pushOutput(SimpleContainer container, ItemStack stack) {
        for (int slot : MANIP_OUTPUT_SLOTS) {
            if (container.getItem(slot).isEmpty()) {
                container.setItem(slot, stack);
                return true;
            }
        }
        return false;
    }

    // ---------------- Dummy (Dummy.java) ----------------

    /** Spawns a configured Dummy husk at {@code pos}. Exposed for GameTests. */
    public static Mob spawnDummy(ServerLevel level, BlockPos pos) {
        Entity created = EntityTypes.HUSK.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
        if (!(created instanceof Mob dummy)) {
            return null;
        }
        dummy.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0.0f, 0.0f);
        dummy.addTag(DUMMY_TAG);
        dummy.setCustomName(Component.literal("Dummy"));
        dummy.setCustomNameVisible(true);
        dummy.setPersistenceRequired();
        dummy.setNoAi(true);
        AttributeInstance maxHealth = dummy.getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(1024.0);
        }
        dummy.setHealth(1024.0f);
        AttributeInstance armor = dummy.getAttribute(Attributes.ARMOR);
        if (armor != null) {
            armor.setBaseValue(0.0);
        }
        AttributeInstance toughness = dummy.getAttribute(Attributes.ARMOR_TOUGHNESS);
        if (toughness != null) {
            toughness.setBaseValue(0.0);
        }
        level.addFreshEntity(dummy);
        return dummy;
    }

    private static void spawnDummy(ServerPlayer player, ServerLevel level, BlockPos pos, ItemStack egg) {
        if (spawnDummy(level, pos) != null && !player.isCreative()) {
            egg.shrink(1);
        }
    }

    // ---------------- Energy Blade (EnergyBlade.java) ----------------

    /** Reads Energy Blade charge from visible lore (0..2500 J). */
    public static float energyBladeCharge(ItemStack blade) {
        for (Component line : lore(blade)) {
            String text = line.getString();
            int bolt = text.indexOf('⚡');
            int slash = text.indexOf('/', Math.max(0, bolt));
            if (bolt >= 0 && slash > bolt) {
                try {
                    return Float.parseFloat(text.substring(bolt + 1, slash).trim());
                } catch (NumberFormatException ignored) {
                    return 0.0f;
                }
            }
        }
        return 0.0f;
    }

    /** Writes Energy Blade charge into visible lore (clamped 0..2500 J). */
    public static void setEnergyBladeCharge(ItemStack blade, float charge) {
        float bounded = Math.max(0.0f, Math.min(ENERGY_BLADE_MAX_CHARGE, charge));
        String formatted = bounded == (int) bounded
                ? Integer.toString((int) bounded)
                : Float.toString(bounded);
        List<Component> lines = lore(blade);
        lines.removeIf(line -> line.getString().contains("⚡"));
        lines.add(Component.literal(ENERGY_BLADE_LORE_PREFIX + formatted + " / 2500 J")
                .withStyle(ChatFormatting.GRAY));
        blade.set(DataComponents.LORE, new ItemLore(lines));
    }

    // ---------------- Helpers ----------------

    private static EquipmentSlot suitSlot(String id) {
        if (id == null) {
            return null;
        }
        return switch (id) {
            case "POWER_SUIT_HELMET" -> EquipmentSlot.HEAD;
            case "POWER_SUIT_CHESTPLATE" -> EquipmentSlot.CHEST;
            case "POWER_SUIT_LEGGINGS" -> EquipmentSlot.LEGS;
            case "POWER_SUIT_BOOTS" -> EquipmentSlot.FEET;
            default -> null;
        };
    }

    private static List<Component> lore(ItemStack stack) {
        ItemLore current = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        return new ArrayList<>(current.lines());
    }

    private static ItemStack menuIcon(ItemStack stack, String name) {
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return stack;
    }
}

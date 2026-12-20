package com.slimefun.fabric;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Slimefun talismans: passive charms that live in the player inventory (or the
 * ender chest for {@code ENDER_} variants) and fire on matching triggers.
 * Data-driven from talismans.json (consume / cancelEvent / chance / effects).
 * Faithful port of TalismanListener.
 */
public final class Talismans {

    /** Ores + ancient_debris (CAVEMAN_TALISMAN_TRIGGERS) and ores + gilded_blackstone (MINER). */
    private static final Set<String> ORES = Set.of(
            "coal_ore", "copper_ore", "diamond_ore", "emerald_ore", "gold_ore", "iron_ore",
            "lapis_ore", "redstone_ore", "deepslate_coal_ore", "deepslate_copper_ore",
            "deepslate_diamond_ore", "deepslate_emerald_ore", "deepslate_gold_ore",
            "deepslate_iron_ore", "deepslate_lapis_ore", "deepslate_redstone_ore",
            "nether_gold_ore", "nether_quartz_ore", "ancient_debris");
    /** Ore block ids triggering the Miner talisman (also used by PickaxeOfTheSeeker). */
    public static Set<String> oreTriggers() {
        return MINER_TRIGGERS;
    }

    private static final Set<String> MINER_TRIGGERS = Set.of(
            "coal_ore", "copper_ore", "diamond_ore", "emerald_ore", "gold_ore", "iron_ore",
            "lapis_ore", "redstone_ore", "deepslate_coal_ore", "deepslate_copper_ore",
            "deepslate_diamond_ore", "deepslate_emerald_ore", "deepslate_gold_ore",
            "deepslate_iron_ore", "deepslate_lapis_ore", "deepslate_redstone_ore",
            "nether_gold_ore", "nether_quartz_ore", "ancient_debris", "gilded_blackstone");
    // farmer_talisman_triggers.json: #minecraft:crops + beetroots, carrots,
    // potatoes, wheat, cocoa, sweet_berry_bush, melon
    private static final Set<String> FARMER_TRIGGERS = Set.of(
            "wheat", "beetroots", "carrots", "potatoes", "melon_stem", "pumpkin_stem",
            "torchflower_crop", "pitcher_crop", "cocoa", "sweet_berry_bush", "melon");

    private static final Map<UUID, Boolean> sprinting = new HashMap<>();
    private static final Random RANDOM = new Random();
    /** Reentrancy guard for WISE_TALISMAN's self-recursive xp grant. */
    public static final ThreadLocal<Boolean> XP_IN_PROGRESS = ThreadLocal.withInitial(() -> false);

    private Talismans() {}

    public record Effect(String id, int duration, int level) {}
    public record TalismanInfo(boolean consume, boolean cancelEvent, int chance, java.util.List<Effect> effects) {}

    private static Map<String, TalismanInfo> data = Map.of();

    public static void load(JsonObject obj) {
        Map<String, TalismanInfo> map = new HashMap<>();
        for (var e : obj.entrySet()) {
            JsonObject t = e.getValue().getAsJsonObject();
            var effects = new java.util.ArrayList<Effect>();
            if (t.has("effects")) {
                for (var el : t.getAsJsonArray("effects")) {
                    var eo = el.getAsJsonObject();
                    effects.add(new Effect(
                            eo.get("effect").getAsString(),
                            eo.get("duration").getAsInt(),
                            eo.get("level").getAsInt()));
                }
            }
            map.put(e.getKey(), new TalismanInfo(
                    !t.has("consume") || t.get("consume").getAsBoolean(),
                    !t.has("cancelEvent") || t.get("cancelEvent").getAsBoolean(),
                    t.has("chance") ? t.get("chance").getAsInt() : 100,
                    effects));
        }
        data = Map.copyOf(map);
    }

    public static TalismanInfo info(String id) {
        return data.get(id);
    }

    /**
     * Slimefun4 {@code Talisman.trigger}: chance roll, find talisman in player
     * inventory (or {@code ENDER_<id>} in ender chest), apply effects, consume.
     * Returns true when the talisman activated.
     */
    public static boolean trigger(ServerPlayer player, String id) {
        TalismanInfo info = data.get(id);
        if (info == null || RANDOM.nextInt(100) >= info.chance()) {
            return false;
        }
        Hit hit = find(player.getInventory(), id);
        if (hit == null) {
            hit = find(player.getEnderChestInventory(), "ENDER_" + id);
        }
        if (hit == null || !Researches.isUnlocked(player, hit.endVariant() ? "ENDER_" + id : id)) {
            return false;
        }
        for (Effect eff : info.effects()) {
            var type = BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace(eff.id())).orElse(null);
            if (type != null) {
                player.addEffect(new MobEffectInstance(type, eff.duration(), eff.level() - 1));
            }
        }
        if (info.consume()) {
            hit.container().getItem(hit.slot()).shrink(1);
        }
        // talismans.use-actionbar (default): activation text on the actionbar,
        // keyed by the talisman's message suffix (the id minus "_TALISMAN").
        String suffix = id.endsWith("_TALISMAN")
                ? id.substring(0, id.length() - "_TALISMAN".length()).toLowerCase()
                : id.toLowerCase();
        String msg = MESSAGES.get(suffix);
        if (msg != null && player.connection != null) {
            player.sendOverlayMessage(net.minecraft.network.chat.Component.literal(msg));
        }
        return true;
    }

    /** messages.talisman.* (English). */
    private static final Map<String, String> MESSAGES = Map.ofEntries(
            Map.entry("anvil", "Your Talisman saved your tool from breaking"),
            Map.entry("miner", "Your Talisman just doubled your drops"),
            Map.entry("farmer", "Your Talisman just doubled your drops"),
            Map.entry("hunter", "Your Talisman just doubled your drops"),
            Map.entry("lava", "Your Talisman saved you from burning to death"),
            Map.entry("water", "Your Talisman saved you from drowning"),
            Map.entry("angel", "Your Talisman saved you from taking fall damage"),
            Map.entry("fire", "Your Talisman saved you from burning to death"),
            Map.entry("magician", "Your Talisman gave you an additional Enchantment"),
            Map.entry("traveller", "Your Talisman gave you a Speed Boost"),
            Map.entry("warrior", "Your Talisman has improved your Strength for a While"),
            Map.entry("knight", "Your Talisman gave you 5 Seconds of Regeneration"),
            Map.entry("whirlwind", "Your Talisman reflected the Projectile"),
            Map.entry("wizard", "Your Talisman has given you a better Fortune Level"
                    + " but maybe also lowered some other Enchantment Levels"),
            Map.entry("caveman", "Your Talisman gave you haste"),
            Map.entry("wise", "Your Talisman has doubled your experience drops"));

    private record Hit(Container container, int slot, boolean endVariant) {}

    private static Hit find(Container inv, String id) {
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (id.equals(SlimefunItems.idOf(inv.getItem(i)))) {
                return new Hit(inv, i, id.startsWith("ENDER_"));
            }
        }
        return null;
    }

    public static void register() {
        // ---- Damage causes ----
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer p)) {
                return true;
            }
            boolean[] cancel = {false};
            java.util.function.BiConsumer<String, Runnable> run = (id, extra) -> {
                if (trigger(p, id)) {
                    if (extra != null) extra.run();
                    TalismanInfo info = data.get(id);
                    if (info != null && info.cancelEvent()) {
                        cancel[0] = true;
                    }
                }
            };
            if (source.is(net.minecraft.world.damagesource.DamageTypes.LAVA)) {
                run.accept("LAVA_TALISMAN", null);
            } else if (source.is(net.minecraft.world.damagesource.DamageTypes.DROWN)) {
                run.accept("WATER_TALISMAN", null);
            } else if (source.is(net.minecraft.world.damagesource.DamageTypes.FALL)) {
                run.accept("ANGEL_TALISMAN", null);
            } else if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_FIRE)) {
                run.accept("FIRE_TALISMAN", null);
            } else if (source.is(net.minecraft.tags.DamageTypeTags.IS_PROJECTILE)) {
                Entity direct = source.getDirectEntity();
                if (direct instanceof Projectile projectile && !(direct instanceof ThrownTrident)) {
                    run.accept("WHIRLWIND_TALISMAN", () -> returnProjectile(p, projectile));
                }
            } else if (source.getEntity() instanceof LivingEntity attacker
                    && source.getDirectEntity() == attacker) {
                run.accept("KNIGHT_TALISMAN", null);
                run.accept("WARRIOR_TALISMAN", null);
            }
            return !cancel[0];
        });

        // ---- Hunter: double mob drops ----
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((world, entity, killed, source) -> {
            if (!(entity instanceof ServerPlayer p) || killed instanceof Player) {
                return;
            }
            String type = BuiltInRegistries.ENTITY_TYPE.getKey(killed.getType()).toString();
            if (type.equals("minecraft:armor_stand") || type.equals("minecraft:allay")) {
                return;
            }
            if (killed instanceof net.minecraft.world.entity.Mob mob && mob.canPickUpLoot()) {
                return;
            }
            if (!trigger(p, "HUNTER_TALISMAN")) {
                return;
            }
            // Duplicate fresh drops (equipment items aren't ItemEntities yet)
            AABB box = killed.getBoundingBox().inflate(2.0);
            for (ItemEntity drop : world.getEntitiesOfClass(ItemEntity.class, box)) {
                if (drop.getAge() > 10) {
                    continue;
                }
                ItemStack stack = drop.getItem();
                if (stack.is(Items.SADDLE)) {
                    continue;
                }
                killed.spawnAtLocation((ServerLevel) world, stack.copy());
            }
        });

        // ---- Caveman: haste on ore break (trigger = roll + effects) ----
        PlayerBlockBreakEvents.AFTER.register((world, player, pos, state, blockEntity) -> {
            if (player instanceof ServerPlayer p && ORES.contains(blockKey(state))) {
                trigger(p, "CAVEMAN_TALISMAN");
            }
        });

        // ---- Traveller: speed when sprint starts ----
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                boolean now = p.isSprinting();
                Boolean was = sprinting.put(p.getUUID(), now);
                if (now && (was == null || !was)) {
                    trigger(p, "TRAVELLER_TALISMAN");
                }
            }
        });
    }

    /** Miner/farmer double-drops, called from BlockDropsMixin after vanilla drops. */
    public static void onBlockDrops(ServerLevel level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity be,
            Entity entity, ItemStack tool) {
        if (!(entity instanceof ServerPlayer p)) {
            return;
        }
        String key = blockKey(state);
        String talisman = MINER_TRIGGERS.contains(key) ? "MINER_TALISMAN"
                : FARMER_TRIGGERS.contains(key) ? "FARMER_TALISMAN" : null;
        if (talisman == null || hasSilkTouch(tool) || !trigger(p, talisman)) {
            return;
        }
        int fortune = enchantLevel(tool, "fortune");
        int dropAmount = 1;
        if (fortune > 0) {
            int amount = Math.max(RANDOM.nextInt(fortune + 2) - 1, 1);
            dropAmount = (key.equals("lapis_ore") ? 4 + RANDOM.nextInt(5) : 1) * (amount + 1);
        }
        for (ItemStack drop : net.minecraft.world.level.block.Block.getDrops(
                state, level, pos, be, entity, tool)) {
            if (!drop.getItem().toString().contains("block") && !(drop.getItem() instanceof net.minecraft.world.item.BlockItem)) {
                int amount = Math.max(1, dropAmount * 2 - drop.getCount());
                ItemStack extra = drop.copy();
                extra.setCount(amount);
                net.minecraft.world.level.block.Block.popResource(level, pos, extra);
            }
        }
    }

    private static boolean hasSilkTouch(ItemStack tool) {
        return enchantLevel(tool, "silk_touch") > 0;
    }

    public static int enchantLevel(ItemStack stack, String enchantId) {
        var enchants = stack.getEnchantments();
        for (var entry : enchants.entrySet()) {
            var holder = entry.getKey();
            if (holder.unwrapKey().map(k -> k.identifier().getPath().equals(enchantId)).orElse(false)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }

    /**
     * Magician + Wizard talismans applied to the enchant list produced by the
     * table (TalismanListener.onEnchant port). Called from EnchantTalismanMixin.
     */
    public static void onEnchant(Player player, ItemStack item, java.util.List<EnchantmentInstance> list) {
        if (!(player instanceof ServerPlayer p) || list == null) {
            return;
        }
        var access = p.level().registryAccess();
        var enchantments = access.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);

        // Magician: add one random applicable enchantment (consumed on use).
        if (trigger(p, "MAGICIAN_TALISMAN")) {
            java.util.List<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> pool =
                    new java.util.ArrayList<>();
            boolean isBook = item.is(Items.BOOK);
            for (var ref : enchantments.listElements().toList()) {
                var ench = ref.value();
                if (!isBook && !ench.canEnchant(item)) {
                    continue;
                }
                boolean conflict = false;
                for (EnchantmentInstance existing : list) {
                    if (existing.enchantment() == ref
                            || !net.minecraft.world.item.enchantment.Enchantment.areCompatible(
                                    existing.enchantment(), ref)) {
                        conflict = true;
                        break;
                    }
                }
                if (!conflict) {
                    pool.add(ref);
                }
            }
            if (!pool.isEmpty()) {
                var pick = pool.get(RANDOM.nextInt(pool.size()));
                int lvl = 1 + RANDOM.nextInt(Math.max(1, pick.value().getMaxLevel()));
                list.add(new EnchantmentInstance(pick, lvl));
            }
        }

        // Wizard: fortune 3-5, 40% downgrade of each existing level>1 enchant
        // (only when the item supports fortune and lacks silk touch).
        boolean hasSilk = list.stream().anyMatch(e -> e.enchantment().unwrapKey()
                .map(k -> k.identifier().getPath().equals("silk_touch")).orElse(false));
        var fortune = enchantments.getOrThrow(
                net.minecraft.world.item.enchantment.Enchantments.FORTUNE);
        if (!hasSilk && fortune.value().canEnchant(item) && trigger(p, "WIZARD_TALISMAN")) {
            for (int i = 0; i < list.size(); i++) {
                EnchantmentInstance e = list.get(i);
                if (e.level() > 1 && RANDOM.nextInt(100) < 40) {
                    list.set(i, new EnchantmentInstance(e.enchantment(), e.level() - 1));
                }
            }
            list.add(new EnchantmentInstance(fortune, 3 + RANDOM.nextInt(3)));
        }
    }

    private static String blockKey(net.minecraft.world.level.block.state.BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    /** Whirlwind: reflect a copy of the projectile back at the shooter. */
    private static void returnProjectile(ServerPlayer p, Projectile projectile) {
        Vec3 dir = p.getLookAngle().scale(2.0);
        ServerLevel level = (ServerLevel) p.level();
        Entity copy = projectile.getType().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
        if (copy == null) {
            return;
        }
        Vec3 eye = p.getEyePosition().add(dir);
        copy.snapTo(eye.x, eye.y, eye.z);
        copy.setDeltaMovement(dir);
        if (copy instanceof Projectile proj && projectile.getOwner() != null) {
            proj.setOwner(projectile.getOwner());
        }
        if (copy instanceof AbstractArrow returned && projectile instanceof AbstractArrow fired) {
            var firedAcc = (com.slimefun.fabric.mixin.AbstractArrowAccessor) fired;
            var returnedAcc = (com.slimefun.fabric.mixin.AbstractArrowAccessor) returned;
            returnedAcc.slimefun$setBaseDamage(firedAcc.slimefun$getBaseDamage());
            returnedAcc.slimefun$setPierceLevel(fired.getPierceLevel());
            returned.pickup = fired.pickup;
            returned.setCritArrow(fired.isCritArrow());
        }
        level.addFreshEntity(copy);
        projectile.remove(Entity.RemovalReason.DISCARDED);
    }
}

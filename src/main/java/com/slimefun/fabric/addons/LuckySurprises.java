package com.slimefun.fabric.addons;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.slimefun.fabric.SlimefunItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * SlimefunLuckyBlocks addon: 52 bespoke surprise behaviors ported upstream-exact
 * from TheBusyBiscuit/luckyblocks-sf. The base lucky block rolls uniformly over all
 * non-pandora surprises (49); the very-lucky / very-unlucky variants and Pandora's
 * Box roll only their own tier (20 / 16 / 2).
 *
 * Upstream quirks preserved: CobwebSurprise.java actually spawns a size-7 slime and
 * GiantSlimeSurprise.java actually places cobwebs (the filenames are swapped upstream);
 * the fake diamond block re-registers one of the two blocks as LUCKY_BLOCK_UNLUCKY.
 */
public final class LuckySurprises {

    public enum Tier { LUCKY, NEUTRAL, UNLUCKY, PANDORA }

    @FunctionalInterface
    private interface Surprise {
        void activate(Random random, ServerPlayer player, ServerLevel level, BlockPos pos);
    }

    private record Entry(Tier tier, Surprise action) {}

    private static final List<Entry> SURPRISES = new ArrayList<>();

    private LuckySurprises() {}

    /** Rolls the correct tier for the broken lucky block id — mirrors upstream
     *  LuckyBlock.register predicates exactly. */
    public static void roll(String sfId, ServerLevel level, ServerPlayer player, BlockPos pos) {
        List<Entry> pool = new ArrayList<>();
        for (Entry e : SURPRISES) {
            boolean include = switch (sfId) {
                case "LUCKY_BLOCK" -> e.tier() != Tier.PANDORA;
                case "LUCKY_BLOCK_LUCKY" -> e.tier() == Tier.LUCKY;
                case "LUCKY_BLOCK_UNLUCKY" -> e.tier() == Tier.UNLUCKY;
                case "PANDORAS_BOX" -> e.tier() == Tier.PANDORA;
                default -> false;
            };
            if (include) {
                pool.add(e);
            }
        }
        if (pool.isEmpty()) {
            return;
        }
        Random random = new Random();
        pool.get(random.nextInt(pool.size())).action().activate(random, player, level, pos);
    }

    public static boolean isLuckyBlock(String sfId) {
        return "LUCKY_BLOCK".equals(sfId) || "LUCKY_BLOCK_LUCKY".equals(sfId)
                || "LUCKY_BLOCK_UNLUCKY".equals(sfId) || "PANDORAS_BOX".equals(sfId);
    }

    public static int surpriseCount() {
        return SURPRISES.size();
    }

    // ---------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------

    private static void drop(ServerLevel level, BlockPos pos, ItemStack stack) {
        Block.popResource(level, pos.above(), stack.copy());
    }

    private static void spawn(ServerLevel level, EntityType<?> type, BlockPos pos) {
        var en = type.create(level, EntitySpawnReason.NATURAL);
        if (en != null) {
            en.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
            level.addFreshEntity(en);
        }
    }

    private static void spawnAt(ServerLevel level, EntityType<?> type, double x, double y, double z) {
        var en = type.create(level, EntitySpawnReason.NATURAL);
        if (en != null) {
            en.snapTo(x, y, z);
            level.addFreshEntity(en);
        }
    }

    /** Thrown-projectile fountain: upstream spawns eggs / xp bottles / primed tnt with
     *  fixed velocity vectors in 8 directions. */
    private static void fountain(ServerLevel level, BlockPos pos, EntityType<?> type) {
        double[][] velocities = {
                {0, 0.5, 0.15}, {0.15, 0.5, 0.15}, {0.15, 0.5, 0},
                {0, 0.5, -0.15}, {-0.15, 0.5, -0.15}, {-0.15, 0.5, 0},
                {-0.15, 0.5, 0.15}, {0.15, 0.5, -0.15}};
        for (double[] v : velocities) {
            var en = type.create(level, EntitySpawnReason.NATURAL);
            if (en != null) {
                en.snapTo(pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5);
                en.setDeltaMovement(new Vec3(v[0], v[1], v[2]));
                level.addFreshEntity(en);
            }
        }
    }

    private static void lightning(ServerLevel level, BlockPos pos) {
        var bolt = new net.minecraft.world.entity.LightningBolt(EntityTypes.LIGHTNING_BOLT, level);
        bolt.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
        level.addFreshEntity(bolt);
    }

    private static void title(ServerPlayer player, String title, String subtitle) {
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 20, 10));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
        if (subtitle != null && !subtitle.isEmpty()) {
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
        }
    }

    private static net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment(
            ServerLevel level, String name) {
        var registry = level.getServer().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var key = ResourceKey.create(Registries.ENCHANTMENT, Identifier.withDefaultNamespace(name));
        return registry.get(key).map(h -> (net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>) h)
                .orElse(null);
    }

    private static void ench(ItemStack stack, ServerLevel level, String name, int lvl) {
        var holder = enchantment(level, name);
        if (holder != null) {
            stack.enchant(holder, lvl);
        }
    }

    /** Lucky tool/armor: golden or diamond base with high-level unsafe enchantments,
     *  yellow bold display name — matches upstream CustomItemStack. */
    private static ItemStack luckyGear(ServerLevel level, net.minecraft.world.item.Item base,
            String displayName, String[][] enchantments) {
        ItemStack stack = new ItemStack(base);
        for (String[] e : enchantments) {
            ench(stack, level, e[0], Integer.parseInt(e[1]));
        }
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal("§e§l" + displayName));
        return stack;
    }

    private static net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect(String name) {
        return BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace(name))
                .map(h -> (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>) h).orElse(null);
    }

    /** Upstream createPotion: drinkable for lucky, splash for unlucky, colored with
     *  one custom effect, gold/red display name. */
    private static ItemStack luckyPotion(String effectName, int durationTicks, int amplifier,
            int rgb, boolean lucky) {
        ItemStack potion = new ItemStack(lucky ? Items.POTION : Items.SPLASH_POTION);
        var holder = effect(effectName);
        List<MobEffectInstance> effects = new ArrayList<>();
        if (holder != null) {
            effects.add(new MobEffectInstance(holder, durationTicks, amplifier));
        }
        potion.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS,
                new PotionContents(java.util.Optional.empty(), java.util.Optional.of(rgb), effects, java.util.Optional.empty()));
        potion.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                Component.literal((lucky ? "§6Lucky" : "§cUnlucky") + " potion"));
        return potion;
    }

    private static void effect(ServerLevel level, net.minecraft.world.entity.LivingEntity en,
            String name, int duration, int amplifier) {
        var holder = effect(name);
        if (holder != null) {
            en.addEffect(new MobEffectInstance(holder, duration, amplifier));
        }
    }

    private static void falling(ServerLevel level, double x, double y, double z, BlockState state) {
        net.minecraft.world.entity.item.FallingBlockEntity.fall(level,
                BlockPos.containing(x, y, z), state);
    }

    // dye-order terracotta for the diamond pillar (bukkit ColoredMaterial order)
    private static final BlockState[] TERRACOTTA = {
            Blocks.DYED_TERRACOTTA.white().defaultBlockState(), Blocks.DYED_TERRACOTTA.orange().defaultBlockState(),
            Blocks.DYED_TERRACOTTA.magenta().defaultBlockState(), Blocks.DYED_TERRACOTTA.lightBlue().defaultBlockState(),
            Blocks.DYED_TERRACOTTA.yellow().defaultBlockState(), Blocks.DYED_TERRACOTTA.lime().defaultBlockState(),
            Blocks.DYED_TERRACOTTA.pink().defaultBlockState(), Blocks.DYED_TERRACOTTA.gray().defaultBlockState()};

    // upstream: potion durations are in bukkit ticks already (they pass small values raw)
    static {
        // ============ LUCKY (20) ============
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            lightningFireworks(level, p);
            for (net.minecraft.world.item.Item food : new net.minecraft.world.item.Item[]{
                    Items.COOKED_BEEF, Items.COOKED_CHICKEN, Items.COOKED_PORKCHOP, Items.COOKED_COD,
                    Items.COOKED_MUTTON, Items.COOKED_RABBIT, Items.COOKED_SALMON}) {
                drop(level, pos, new ItemStack(food, 4));
            }
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            drop(level, pos, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
            drop(level, pos, new ItemStack(Items.GOLDEN_APPLE, 3));
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            level.setBlock(pos, Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
            lightning(level, pos.above());
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            for (int i = 0; i < 8; i++) {
                falling(level, pos.getX() + 0.5, pos.getY() + (i + 1) * 4.0, pos.getZ() + 0.5, TERRACOTTA[i]);
            }
            falling(level, pos.getX() + 0.5, pos.getY() + 36.0, pos.getZ() + 0.5,
                    Blocks.DIAMOND_BLOCK.defaultBlockState());
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) ->
                falling(level, pos.getX() + 0.5, pos.getY() + 5, pos.getZ() + 0.5,
                        Blocks.EMERALD_BLOCK.defaultBlockState())));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) ->
                falling(level, pos.getX() + 0.5, pos.getY() + 5, pos.getZ() + 0.5,
                        Blocks.IRON_BLOCK.defaultBlockState())));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            for (int i = 0; i < 8; i++) {
                double x = pos.getX() + 0.5 + r.nextInt(4) - (double) r.nextInt(8);
                double z = pos.getZ() + 0.5 + r.nextInt(4) - (double) r.nextInt(8);
                var en = EntityTypes.WOLF.create(level, EntitySpawnReason.NATURAL);
                if (en instanceof Wolf wolf) {
                    wolf.snapTo(x, pos.getY() + 1, z);
                    // deviation: collar color setter is private in 26.3 — tamed dogs
                    // keep the default collar (cosmetic only)
                    wolf.tame(p);
                    level.addFreshEntity(wolf);
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            for (int i = 0; i < 8; i++) {
                double x = pos.getX() + 0.5 + r.nextInt(4) - (double) r.nextInt(8);
                double z = pos.getZ() + 0.5 + r.nextInt(4) - (double) r.nextInt(8);
                var en = EntityTypes.CAT.create(level, EntitySpawnReason.NATURAL);
                if (en instanceof Cat cat) {
                    cat.snapTo(x, pos.getY() + 1, z);
                    cat.tame(p);
                    level.addFreshEntity(cat);
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            lightningFireworks(level, p);
            drop(level, pos, new ItemStack(Items.EMERALD, 4));
            drop(level, pos, new ItemStack(Items.DIAMOND, 4));
            drop(level, pos, new ItemStack(Items.GOLD_INGOT, 4));
            drop(level, pos, new ItemStack(Items.IRON_INGOT, 4));
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> drop(level, pos,
                luckyGear(level, Items.GOLDEN_SWORD, "Lucky Sword", new String[][]{
                        {"sharpness", "10"}, {"looting", "10"}, {"unbreaking", "10"}, {"fire_aspect", "5"}}))));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> drop(level, pos,
                luckyGear(level, Items.GOLDEN_PICKAXE, "Lucky Pickaxe", new String[][]{
                        {"efficiency", "10"}, {"fortune", "10"}, {"unbreaking", "10"}}))));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> drop(level, pos,
                luckyGear(level, Items.GOLDEN_AXE, "Lucky Axe", new String[][]{
                        {"sharpness", "10"}, {"efficiency", "10"}, {"fortune", "10"}, {"unbreaking", "10"}}))));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) ->
                fountain(level, pos, EntityTypes.EXPERIENCE_BOTTLE)));
        String[][] armorEnch = {{"protection", "10"}, {"projectile_protection", "10"},
                {"blast_protection", "5"}, {"thorns", "10"}, {"unbreaking", "10"}};
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> drop(level, pos,
                luckyGear(level, Items.DIAMOND_HELMET, "Lucky Helmet", armorEnch))));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> drop(level, pos,
                luckyGear(level, Items.DIAMOND_CHESTPLATE, "Lucky Chestplate", armorEnch))));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> drop(level, pos,
                luckyGear(level, Items.DIAMOND_LEGGINGS, "Lucky Leggings", armorEnch))));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> drop(level, pos,
                luckyGear(level, Items.DIAMOND_BOOTS, "Lucky Boots", armorEnch))));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            // durations upstream are raw bukkit ticks: 45/180 of a second-ish — they pass
            // the values directly; PotionEffect(type, ticks, amp) so 45 = 2.25s, 180 = 9s
            drop(level, pos, luckyPotion("regeneration", 45, 0, 0xFF00FF, true));
            drop(level, pos, luckyPotion("speed", 180, 0, 0xC0C0C0, true));
            drop(level, pos, luckyPotion("fire_resistance", 180, 0, 0xFFA500, true));
            drop(level, pos, luckyPotion("instant_health", 1, 0, 0xFF0000, true));
            drop(level, pos, luckyPotion("night_vision", 180, 0, 0x000080, true));
            drop(level, pos, luckyPotion("strength", 180, 0, 0x800000, true));
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) -> {
            drop(level, pos, luckyPotion("poison", 45, 0, 0x008000, false));
            drop(level, pos, luckyPotion("weakness", 90, 0, 0x800080, false));
            drop(level, pos, luckyPotion("slowness", 90, 0, 0x808080, false));
            drop(level, pos, luckyPotion("instant_damage", 1, 0, 0x800000, false));
        }));
        SURPRISES.add(new Entry(Tier.LUCKY, (r, p, level, pos) ->
                level.setBlock(pos, Blocks.CAKE.defaultBlockState(), 3)));

        // ============ NEUTRAL (13) ============
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            level.setBlock(pos.below(), Blocks.PODZOL.defaultBlockState(), 3);
            level.setBlock(pos, Blocks.OAK_SAPLING.defaultBlockState(), 3);
            title(p, "", "§6I am Groot!");
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            for (net.minecraft.world.item.Item food : new net.minecraft.world.item.Item[]{
                    Items.BEEF, Items.CHICKEN, Items.PORKCHOP, Items.COD,
                    Items.SALMON, Items.RABBIT, Items.MUTTON}) {
                drop(level, pos, new ItemStack(food, 4));
            }
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            lightningFireworks(level, p);
            drop(level, pos, new ItemStack(Items.COD));
            drop(level, pos, new ItemStack(Items.SALMON));
            drop(level, pos, new ItemStack(Items.PUFFERFISH));
            drop(level, pos, new ItemStack(Items.TROPICAL_FISH));
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) ->
                spawn(level, EntityTypes.WANDERING_TRADER, pos)));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            String base = "Mr. Rainbow";
            String[] colors = {"§b", "§9", "§3", "§1", "§2", "§5", "§4", "§6", "§a", "§d", "§c", "§e"};
            StringBuilder name = new StringBuilder();
            for (int i = 0; i < base.length(); i++) {
                name.append(colors[r.nextInt(colors.length)]).append(base.charAt(i));
            }
            for (int i = 0; i < 8; i++) {
                var en = EntityTypes.SHEEP.create(level, EntitySpawnReason.NATURAL);
                if (en instanceof Sheep sheep) {
                    sheep.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                    sheep.setColor(DyeColor.values()[r.nextInt(DyeColor.values().length)]);
                    sheep.setCustomName(Component.literal(name.toString()));
                    sheep.setCustomNameVisible(true);
                    level.addFreshEntity(sheep);
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) ->
                fountain(level, pos, EntityTypes.EGG)));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            for (net.minecraft.world.item.Item dye : new net.minecraft.world.item.Item[]{
                    Items.DYE.cyan(), Items.DYE.lightBlue(), Items.DYE.lime(), Items.DYE.magenta(),
                    Items.DYE.orange(), Items.DYE.pink(), Items.DYE.purple()}) {
                drop(level, pos, new ItemStack(dye));
            }
            title(p, p.getGameProfile().name(), " has almost §b§odyed");
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            drop(level, pos, new ItemStack(Items.WHEAT));
            title(p, "§bHay §rthere,", "how's it going?");
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            drop(level, pos, new ItemStack(Items.COOKIE));
            title(p, "", "§bCOOOOOKKIIIIIEESSS!!!!");
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            var en = EntityTypes.SHEEP.create(level, EntitySpawnReason.NATURAL);
            if (en instanceof Sheep sheep) {
                sheep.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                sheep.setCustomName(Component.literal("jeb_"));
                sheep.setCustomNameVisible(true);
                level.addFreshEntity(sheep);
            }
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            for (int i = 0; i < 8; i++) {
                var en = EntityTypes.VILLAGER.create(level, EntitySpawnReason.NATURAL);
                if (en instanceof Villager v) {
                    v.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                    v.setCustomName(Component.literal("Villager #" + (6 + r.nextInt(30))));
                    v.setCustomNameVisible(true);
                    level.addFreshEntity(v);
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            ItemStack potato = new ItemStack(Items.POTATO);
            potato.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                    Component.literal("§e§lPotatOS"));
            drop(level, pos, potato);
        }));
        SURPRISES.add(new Entry(Tier.NEUTRAL, (r, p, level, pos) -> {
            var en = EntityTypes.SLIME.create(level, EntitySpawnReason.NATURAL);
            if (en instanceof net.minecraft.world.entity.monster.cubemob.Slime slime) {
                slime.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                slime.setSize(1, true);
                slime.setCustomName(Component.literal("§2Jerry"));
                slime.setCustomNameVisible(true);
                level.addFreshEntity(slime);
            }
        }));

        // ============ UNLUCKY (16) ============
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            spawn(level, EntityTypes.CREEPER, pos);
            lightning(level, pos);
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) ->
                spawn(level, EntityTypes.WITCH, pos)));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) ->
                level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        7.0f, Level.ExplosionInteraction.BLOCK)));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            BlockPos c = p.blockPosition();
            for (int x = c.getX() - 1; x <= c.getX() + 1; x++) {
                for (int z = c.getZ() - 1; z <= c.getZ() + 1; z++) {
                    for (int y = c.getY() + 1; y >= Math.max(level.getMinY(), c.getY() - 60); y--) {
                        level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            BlockPos c = p.blockPosition();
            for (int x = c.getX() - 1; x <= c.getX() + 1; x++) {
                for (int z = c.getZ() - 1; z <= c.getZ() + 1; z++) {
                    for (int y = c.getY() - 1; y <= c.getY() + 2; y++) {
                        BlockPos bp = new BlockPos(x, y, z);
                        if (y == c.getY() - 1) {
                            level.setBlock(bp, Blocks.OBSIDIAN.defaultBlockState(), 3);
                        } else if (!(c.getX() == x && c.getZ() == z)) {
                            level.setBlock(bp, Blocks.IRON_BARS.defaultBlockState(), 3);
                        }
                    }
                }
            }
            falling(level, c.getX() + 0.5, c.getY() + 16, c.getZ() + 0.5, Blocks.ANVIL.defaultBlockState());
            falling(level, c.getX() + 0.5, c.getY() + 24, c.getZ() + 0.5, Blocks.ANVIL.defaultBlockState());
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            BlockPos c = p.blockPosition();
            for (int x = c.getX() - 1; x <= c.getX() + 1; x++) {
                for (int z = c.getZ() - 1; z <= c.getZ() + 1; z++) {
                    for (int y = c.getY() - 1; y <= c.getY() + 2; y++) {
                        BlockPos bp = new BlockPos(x, y, z);
                        if (y == c.getY() - 1 || y == c.getY() + 2) {
                            level.setBlock(bp, Blocks.OBSIDIAN.defaultBlockState(), 3);
                        } else if (c.getX() == x && c.getZ() == z) {
                            level.setBlock(bp, Blocks.WATER.defaultBlockState(), 3);
                        } else {
                            level.setBlock(bp, Blocks.OBSIDIAN.defaultBlockState(), 3);
                        }
                    }
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) ->
                fountain(level, pos, EntityTypes.TNT)));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            for (int i = 0; i < 4; i++) {
                var batEn = EntityTypes.BAT.create(level, EntitySpawnReason.NATURAL);
                if (batEn != null) {
                    batEn.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                    effect(level, batEn, "invisibility", 999999999, 255);
                    var creeper = EntityTypes.CREEPER.create(level, EntitySpawnReason.NATURAL);
                    if (creeper != null) {
                        creeper.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                        level.addFreshEntity(creeper);
                        creeper.startRiding(batEn);
                    }
                    level.addFreshEntity(batEn);
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            for (int i = 0; i < 6; i++) {
                var batEn = EntityTypes.BAT.create(level, EntitySpawnReason.NATURAL);
                if (batEn != null) {
                    batEn.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                    effect(level, batEn, "invisibility", 999999999, 255);
                    var tnt = EntityTypes.TNT.create(level, EntitySpawnReason.NATURAL);
                    if (tnt != null) {
                        tnt.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                        level.addFreshEntity(tnt);
                        tnt.startRiding(batEn);
                    }
                    level.addFreshEntity(batEn);
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            level.setBlock(pos.above(2), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
            level.setBlock(pos.above(), Blocks.DIAMOND_BLOCK.defaultBlockState(), 3);
            title(p, "", "§7§oOne is real, one is not...");
            // upstream quirk: one of the two diamond blocks secretly re-registers as an
            // unlucky lucky block — breaking it rolls the unlucky table again
            BlockPos fake = r.nextInt(10) < 5 ? pos.above() : pos;
            com.slimefun.fabric.SlimefunStorage.get(level.getServer()).putBlock(
                    level.dimension().identifier().toString(), fake.getX(), fake.getY(), fake.getZ(),
                    "LUCKY_BLOCK_UNLUCKY");
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            var en = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.NATURAL);
            if (en instanceof Zombie zombie) {
                zombie.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                var attr = zombie.getAttribute(Attributes.MAX_HEALTH);
                if (attr != null) {
                    attr.setBaseValue(60.0);
                }
                zombie.setHealth(60.0f);
                zombie.setItemSlot(EquipmentSlot.MAINHAND,
                        luckyGear(level, Items.GOLDEN_AXE, "Lucky Axe", new String[][]{
                                {"sharpness", "10"}, {"efficiency", "10"}, {"fortune", "10"}, {"unbreaking", "10"}}));
                zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
                zombie.setCanPickUpLoot(false);
                zombie.setCustomName(Component.literal("§eBryan"));
                zombie.setCustomNameVisible(true);
                level.addFreshEntity(zombie);
            }
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            var en = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.NATURAL);
            if (en instanceof Zombie zombie) {
                zombie.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                var attr = zombie.getAttribute(Attributes.MAX_HEALTH);
                if (attr != null) {
                    attr.setBaseValue(40.0);
                }
                zombie.setHealth(40.0f);
                zombie.setItemSlot(EquipmentSlot.MAINHAND,
                        luckyGear(level, Items.GOLDEN_SWORD, "Lucky Sword", new String[][]{
                                {"sharpness", "10"}, {"looting", "10"}, {"unbreaking", "10"}, {"fire_aspect", "5"}}));
                zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
                zombie.setCanPickUpLoot(false);
                zombie.setCustomName(Component.literal("§4Walshrus"));
                zombie.setCustomNameVisible(true);
                level.addFreshEntity(zombie);
            }
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            title(p, "", "§bUp up and away!");
            p.setDeltaMovement(new Vec3(0, 2.75, 0));
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            // upstream file quirk: CobwebSurprise.java spawns the size-7 slime
            var en = EntityTypes.SLIME.create(level, EntitySpawnReason.NATURAL);
            if (en instanceof net.minecraft.world.entity.monster.cubemob.Slime slime) {
                slime.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                slime.setSize(7, true);
                slime.setTarget(p);
                level.addFreshEntity(slime);
            }
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            // upstream file quirk: GiantSlimeSurprise.java places the cobwebs
            level.setBlock(p.blockPosition(), Blocks.COBWEB.defaultBlockState(), 3);
            level.setBlock(BlockPos.containing(p.getEyePosition()), Blocks.COBWEB.defaultBlockState(), 3);
        }));
        SURPRISES.add(new Entry(Tier.UNLUCKY, (r, p, level, pos) -> {
            for (int i = 0; i < 4; i++) {
                double x = pos.getX() + 0.5 + r.nextInt(4) - (double) r.nextInt(8);
                double z = pos.getZ() + 0.5 + r.nextInt(4) - (double) r.nextInt(8);
                var en = EntityTypes.ZOMBIFIED_PIGLIN.create(level, EntitySpawnReason.NATURAL);
                if (en instanceof ZombifiedPiglin piglin) {
                    piglin.snapTo(x, pos.getY() + 1, z);
                    piglin.setTarget(p);
                    level.addFreshEntity(piglin);
                }
            }
        }));

        // ============ PANDORA (2) ============
        SURPRISES.add(new Entry(Tier.PANDORA, (r, p, level, pos) -> {
            for (int i = 0; i < 4; i++) {
                var en = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.NATURAL);
                if (en instanceof Zombie zombie) {
                    zombie.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                    var attr = zombie.getAttribute(Attributes.MAX_HEALTH);
                    if (attr != null) {
                        attr.setBaseValue(120.0);
                    }
                    zombie.setHealth(120.0f);
                    zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.WITHER_SKELETON_SKULL));
                    zombie.setDropChance(EquipmentSlot.HEAD, 0.0f);
                    zombie.setItemSlot(EquipmentSlot.MAINHAND,
                            luckyGear(level, Items.GOLDEN_HOE, "Lucky Hoe", new String[][]{
                                    {"sharpness", "10"}, {"looting", "10"}, {"fire_aspect", "5"}, {"unbreaking", "10"}}));
                    zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0f);
                    zombie.setCanPickUpLoot(false);
                    effect(level, zombie, "invisibility", 999999999, 255);
                    effect(level, zombie, "strength", 999999999, 1);
                    effect(level, zombie, "speed", 999999999, 1);
                    level.addFreshEntity(zombie);
                }
            }
        }));
        SURPRISES.add(new Entry(Tier.PANDORA, (r, p, level, pos) -> {
            for (int i = 0; i < 12; i++) {
                var en = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.NATURAL);
                if (en instanceof net.minecraft.world.entity.animal.golem.IronGolem golem) {
                    golem.snapTo(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5);
                    effect(level, golem, "strength", 999999999, 3);
                    effect(level, golem, "speed", 999999999, 1);
                    golem.setTarget(p);
                    level.addFreshEntity(golem);
                }
            }
        }));
    }

    /** Simple firework celebration approximating upstream FireworkUtils.launchRandom —
     *  visual only. */
    private static void lightningFireworks(ServerLevel level, Player player) {
        for (int i = 0; i < 3; i++) {
            var en = EntityTypes.FIREWORK_ROCKET.create(level, EntitySpawnReason.NATURAL);
            if (en != null) {
                en.snapTo(player.getX(), player.getY() + 1, player.getZ());
                level.addFreshEntity(en);
            }
        }
    }
}

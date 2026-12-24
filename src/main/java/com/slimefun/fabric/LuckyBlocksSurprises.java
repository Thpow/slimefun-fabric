package com.slimefun.fabric;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * LuckyBlocks' surprise catalog, ported from upstream
 * {@code io.github.thebusybiscuit.slimefunluckyblocks}. Upstream picks ONE
 * surprise uniformly at random from the luck levels the broken block allows:
 * LUCKY_BLOCK rolls everything except pandora, the very lucky/unlucky blocks
 * roll only their own level, and Pandora's Box rolls only pandora surprises.
 *
 * <p>The JSON {@code lucky} tables for these blocks list the upstream surprise
 * names for validation/documentation; the generic weighted-roll engine cannot
 * express scripted multi-step surprises, so it treats those entries as no-ops
 * and this class performs the real upstream roll.
 *
 * <p>WIRING: must be added to the {@code main} entrypoints (integrator-owned
 * fabric.mod.json) alongside LuckyBlocksMechanics.
 */
public final class LuckyBlocksSurprises implements ModInitializer {

    private static final String LUCKY_BLOCK = "LUCKY_BLOCK";
    private static final String LUCKY_BLOCK_LUCKY = "LUCKY_BLOCK_LUCKY";
    private static final String LUCKY_BLOCK_UNLUCKY = "LUCKY_BLOCK_UNLUCKY";
    private static final String PANDORAS_BOX = "PANDORAS_BOX";

    private enum LuckLevel {
        LUCKY, NEUTRAL, UNLUCKY, PANDORA
    }

    private record Surprise(String name, LuckLevel level,
            java.util.function.BiConsumer<Context, ThreadLocalRandom> action) {
        void activate(ServerLevel level, ServerPlayer player, BlockPos pos) {
            action().accept(new Context(level, player, pos), ThreadLocalRandom.current());
        }
    }

    private record Context(ServerLevel level, ServerPlayer player, BlockPos pos) {
    }

    private static final List<Surprise> SURPRISES = new ArrayList<>();

    /** All upstream surprise names, for DataLint cross-validation. */
    public static final java.util.Set<String> SURPRISE_NAMES = new java.util.HashSet<>();

    static {
        registerSurprises();
    }

    @Override
    public void onInitialize() {
        java.util.Map<UUID, BreakInfo> broken = new java.util.HashMap<>();
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
            if (!level.isClientSide()) {
                String id = SlimefunBlocks.idAt(level, pos);
                if (id != null) {
                    broken.put(player.getUUID(), new BreakInfo(id, pos.immutable()));
                }
            }
            return true;
        });
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, be) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)
                    || !(level instanceof ServerLevel serverLevel)) {
                return;
            }
            BreakInfo info = broken.remove(player.getUUID());
            if (info != null) {
                rollAndActivate(serverLevel, serverPlayer, info.pos(), info.id());
            }
        });
    }

    private record BreakInfo(String id, BlockPos pos) {
    }

    /** Rolls one upstream surprise for the given broken lucky block id and
     *  activates it at the block position. Public for GameTests. */
    public static boolean rollAndActivate(ServerLevel level, ServerPlayer player,
            BlockPos pos, String sfId) {
        List<Surprise> eligible = eligibleSurprises(sfId);
        if (eligible.isEmpty()) {
            return false;
        }
        Surprise surprise = eligible.get(ThreadLocalRandom.current().nextInt(eligible.size()));
        surprise.activate(level, player, pos);
        return true;
    }

    /** Upstream uniform selection pool for each lucky block id. */
    static List<Surprise> eligibleSurprises(String sfId) {
        List<Surprise> out = new ArrayList<>();
        for (Surprise s : SURPRISES) {
            boolean include = switch (sfId) {
                case LUCKY_BLOCK -> s.level() != LuckLevel.PANDORA;
                case LUCKY_BLOCK_LUCKY -> s.level() == LuckLevel.LUCKY;
                case LUCKY_BLOCK_UNLUCKY -> s.level() == LuckLevel.UNLUCKY;
                case PANDORAS_BOX -> s.level() == LuckLevel.PANDORA;
                default -> false;
            };
            if (include) {
                out.add(s);
            }
        }
        return out;
    }

    /** Activates one named surprise directly; used by GameTests to exercise
     *  specific behaviors deterministically. */
    public static boolean activateNamed(String name, ServerLevel level,
            ServerPlayer player, BlockPos pos) {
        for (Surprise s : SURPRISES) {
            if (s.name().equals(name)) {
                s.activate(level, player, pos);
                return true;
            }
        }
        return false;
    }

    private static void add(String name, LuckLevel level,
            java.util.function.BiConsumer<Context, ThreadLocalRandom> action) {
        SURPRISES.add(new Surprise(name, level, action));
        SURPRISE_NAMES.add(name);
    }

    // ---------------- upstream surprise catalog ----------------

    private static void registerSurprises() {
        // ----- Lucky surprises -----
        add("Cooked Food", LuckLevel.LUCKY, (c, r) -> {
            launchFirework(c.level(), c.player());
            dropItems(c.level(), c.pos(),
                    new ItemStack(Items.COOKED_BEEF, 4), new ItemStack(Items.COOKED_CHICKEN, 4),
                    new ItemStack(Items.COOKED_PORKCHOP, 4), new ItemStack(Items.COOKED_COD, 4),
                    new ItemStack(Items.COOKED_MUTTON, 4), new ItemStack(Items.COOKED_RABBIT, 4),
                    new ItemStack(Items.COOKED_SALMON, 4));
        });
        add("Golden Apples", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), new ItemStack(Items.GOLDEN_APPLE, 3)));
        add("Diamond Block with Lightning", LuckLevel.LUCKY, (c, r) -> {
            c.level().setBlockAndUpdate(c.pos(), Blocks.DIAMOND_BLOCK.defaultBlockState());
            strikeLightning(c.level(), c.pos().getX() + 0.5, c.pos().getY() + 1, c.pos().getZ() + 0.5);
        });
        add("Stained Clay Pillar with Diamond Block on top", LuckLevel.LUCKY, (c, r) -> {
            Block[] terracotta = {Blocks.DYED_TERRACOTTA.white(), Blocks.DYED_TERRACOTTA.orange(),
                    Blocks.DYED_TERRACOTTA.magenta(), Blocks.DYED_TERRACOTTA.lightBlue(),
                    Blocks.DYED_TERRACOTTA.yellow(), Blocks.DYED_TERRACOTTA.lime(),
                    Blocks.DYED_TERRACOTTA.pink(), Blocks.DYED_TERRACOTTA.gray()};
            for (int i = 0; i < 8; i++) {
                spawnFalling(c.level(), c.pos(), (i + 1) * 4.0, terracotta[i]);
            }
            spawnFalling(c.level(), c.pos(), 9 * 4.0, Blocks.DIAMOND_BLOCK);
        });
        add("Emerald Block", LuckLevel.LUCKY,
                (c, r) -> spawnFalling(c.level(), c.pos(), 5.0, Blocks.EMERALD_BLOCK));
        add("Iron Block", LuckLevel.LUCKY,
                (c, r) -> spawnFalling(c.level(), c.pos(), 5.0, Blocks.IRON_BLOCK));
        add("Tamed Dogs", LuckLevel.LUCKY, (c, r) -> {
            for (int i = 0; i < 8; i++) {
                var wolf = spawn(EntityTypes.WOLF, c.level(), scatterPos(c.pos(), r));
                if (wolf instanceof TamableAnimal tamable) {
                    tamable.setAge(0);
                    tamable.tame(c.player());
                }
            }
        });
        add("Tamed Cats", LuckLevel.LUCKY, (c, r) -> {
            for (int i = 0; i < 8; i++) {
                var cat = spawn(EntityTypes.CAT, c.level(), scatterPos(c.pos(), r));
                if (cat instanceof TamableAnimal tamable) {
                    tamable.setAge(0);
                    tamable.tame(c.player());
                }
            }
        });
        add("Valuables", LuckLevel.LUCKY, (c, r) -> {
            launchFirework(c.level(), c.player());
            dropItems(c.level(), c.pos(),
                    new ItemStack(Items.EMERALD, 4), new ItemStack(Items.DIAMOND, 4),
                    new ItemStack(Items.GOLD_INGOT, 4), new ItemStack(Items.IRON_INGOT, 4),
                    new ItemStack(Items.LAPIS_LAZULI, 8));
        });
        add("Lucky Sword", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyGear(c.level(), new ItemStack(Items.GOLDEN_SWORD), "Lucky Sword",
                        new String[][] {{"sharpness", "10"}, {"looting", "10"},
                                {"unbreaking", "10"}, {"fire_aspect", "5"}})));
        add("Lucky Pickaxe", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyGear(c.level(), new ItemStack(Items.GOLDEN_PICKAXE), "Lucky Pickaxe",
                        new String[][] {{"efficiency", "10"}, {"fortune", "10"},
                                {"unbreaking", "10"}})));
        add("Lucky Axe", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyGear(c.level(), new ItemStack(Items.GOLDEN_AXE), "Lucky Axe",
                        new String[][] {{"sharpness", "10"}, {"efficiency", "10"},
                                {"fortune", "10"}, {"unbreaking", "10"}})));
        add("XP Rain", LuckLevel.LUCKY, (c, r) -> sprayProjectiles(c.level(), c.pos(), EntityTypes.EXPERIENCE_BOTTLE));
        add("Lucky Helmet", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyArmor(c.level(), new ItemStack(Items.DIAMOND_HELMET), "Lucky Helmet")));
        add("Lucky Chestplate", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyArmor(c.level(), new ItemStack(Items.DIAMOND_CHESTPLATE), "Lucky Chestplate")));
        add("Lucky Leggings", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyArmor(c.level(), new ItemStack(Items.DIAMOND_LEGGINGS), "Lucky Leggings")));
        add("Lucky Boots", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyArmor(c.level(), new ItemStack(Items.DIAMOND_BOOTS), "Lucky Boots")));
        add("Lucky Potions", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyPotion(true, 0xFF00FF, "regeneration", 45, 0),
                luckyPotion(true, 0xC0C0C0, "speed", 180, 0),
                luckyPotion(true, 0xFFA500, "fire_resistance", 180, 0),
                luckyPotion(true, 0xFF0000, "instant_health", 0, 0),
                luckyPotion(true, 0x000080, "night_vision", 180, 0),
                luckyPotion(true, 0x800000, "strength", 180, 0)));
        add("Unlucky Potions", LuckLevel.LUCKY, (c, r) -> dropItems(c.level(), c.pos(),
                luckyPotion(false, 0x00FF00, "poison", 45, 0),
                luckyPotion(false, 0x800080, "weakness", 90, 0),
                luckyPotion(false, 0x808080, "slowness", 90, 0),
                luckyPotion(false, 0x800000, "instant_damage", 0, 0)));
        add("Cake", LuckLevel.LUCKY,
                (c, r) -> c.level().setBlockAndUpdate(c.pos(), Blocks.CAKE.defaultBlockState()));

        // ----- Neutral surprises -----
        add("I am Groot", LuckLevel.NEUTRAL, (c, r) -> {
            c.level().setBlockAndUpdate(c.pos().below(), Blocks.PODZOL.defaultBlockState());
            c.level().setBlockAndUpdate(c.pos(), Blocks.OAK_SAPLING.defaultBlockState());
            sendTitle(c.player(), "", ChatFormatting.GOLD + "I am Groot!");
        });
        add("Raw Food", LuckLevel.NEUTRAL, (c, r) -> dropItems(c.level(), c.pos(),
                new ItemStack(Items.BEEF, 4), new ItemStack(Items.CHICKEN, 4),
                new ItemStack(Items.PORKCHOP, 4), new ItemStack(Items.COD, 4),
                new ItemStack(Items.SALMON, 4), new ItemStack(Items.RABBIT, 4),
                new ItemStack(Items.MUTTON, 4)));
        add("Fish", LuckLevel.NEUTRAL, (c, r) -> {
            launchFirework(c.level(), c.player());
            dropItems(c.level(), c.pos(),
                    new ItemStack(Items.COD), new ItemStack(Items.SALMON),
                    new ItemStack(Items.PUFFERFISH), new ItemStack(Items.TROPICAL_FISH));
        });
        add("Wandering Trader", LuckLevel.NEUTRAL,
                (c, r) -> spawn(EntityTypes.WANDERING_TRADER, c.level(), center(c.pos())));
        add("Mister Rainbow", LuckLevel.NEUTRAL, (c, r) -> {
            String string = "Mr. Rainbow";
            ChatFormatting[] colors = {ChatFormatting.AQUA, ChatFormatting.BLUE,
                    ChatFormatting.DARK_AQUA, ChatFormatting.DARK_BLUE, ChatFormatting.DARK_GREEN,
                    ChatFormatting.DARK_PURPLE, ChatFormatting.DARK_RED, ChatFormatting.GOLD,
                    ChatFormatting.GREEN, ChatFormatting.LIGHT_PURPLE, ChatFormatting.RED,
                    ChatFormatting.YELLOW};
            var name = Component.literal("");
            for (int i = 0; i < string.length(); i++) {
                name.append(Component.literal(String.valueOf(string.charAt(i)))
                        .withStyle(colors[r.nextInt(colors.length)]));
            }
            for (int i = 0; i < 8; i++) {
                var sheep = spawn(EntityTypes.SHEEP, c.level(), center(c.pos()));
                if (sheep instanceof Sheep s) {
                    s.setAge(0);
                    s.setColor(DyeColor.byId(r.nextInt(16)));
                    s.setCustomName(name);
                    s.setCustomNameVisible(true);
                }
            }
        });
        add("Chicken Rain", LuckLevel.NEUTRAL, (c, r) -> sprayProjectiles(c.level(), c.pos(), EntityTypes.EGG));
        add("Dyes", LuckLevel.NEUTRAL, (c, r) -> {
            dropItems(c.level(), c.pos(),
                    new ItemStack(Items.DYE.cyan()), new ItemStack(Items.DYE.lightBlue()),
                    new ItemStack(Items.DYE.lime()), new ItemStack(Items.DYE.magenta()),
                    new ItemStack(Items.DYE.orange()), new ItemStack(Items.DYE.pink()),
                    new ItemStack(Items.DYE.purple()));
            sendTitle(c.player(), c.player().getGameProfile().name(),
                    " has almost " + ChatFormatting.AQUA + ChatFormatting.ITALIC + "dyed");
        });
        add("Hay there", LuckLevel.NEUTRAL, (c, r) -> {
            dropItems(c.level(), c.pos(), new ItemStack(Items.WHEAT));
            sendTitle(c.player(), ChatFormatting.AQUA + "Hay " + ChatFormatting.RESET + "there,",
                    "how's it going?");
        });
        add("Cookies", LuckLevel.NEUTRAL, (c, r) -> {
            dropItems(c.level(), c.pos(), new ItemStack(Items.COOKIE));
            sendTitle(c.player(), "",
                    ChatFormatting.AQUA + "COOOOOKKIIIIIEEESSS!!!!");
        });
        add("jeb Sheep", LuckLevel.NEUTRAL, (c, r) -> {
            var sheep = spawn(EntityTypes.SHEEP, c.level(), center(c.pos()));
            if (sheep != null) {
                sheep.setCustomName(Component.literal("jeb_"));
                sheep.setCustomNameVisible(true);
            }
        });
        add("Villager Number X", LuckLevel.NEUTRAL, (c, r) -> {
            for (int i = 0; i < 8; i++) {
                var villager = spawn(EntityTypes.VILLAGER, c.level(), center(c.pos()));
                if (villager instanceof net.minecraft.world.entity.AgeableMob ageable) {
                    ageable.setAge(0);
                }
                if (villager != null) {
                    villager.setCustomName(Component.literal("Villager #" + (6 + r.nextInt(30))));
                    villager.setCustomNameVisible(true);
                }
            }
        });
        add("PotatOS", LuckLevel.NEUTRAL, (c, r) -> {
            ItemStack potato = new ItemStack(Items.POTATO);
            potato.set(DataComponents.CUSTOM_NAME, goldBold("PotatOS"));
            dropItems(c.level(), c.pos(), potato);
        });
        add("Jerry the Slime", LuckLevel.NEUTRAL, (c, r) -> {
            var slime = spawn(EntityTypes.SLIME, c.level(), center(c.pos()));
            if (slime instanceof net.minecraft.world.entity.monster.cubemob.Slime s) {
                s.setSize(1, true);
                s.setCustomName(Component.literal("Jerry").withStyle(ChatFormatting.DARK_GREEN));
                s.setCustomNameVisible(true);
            }
        });

        // ----- Unlucky surprises -----
        add("Charged Creeper", LuckLevel.UNLUCKY, (c, r) -> {
            spawn(EntityTypes.CREEPER, c.level(), center(c.pos()));
            strikeLightning(c.level(), c.pos().getX() + 0.5, c.pos().getY(), c.pos().getZ() + 0.5);
        });
        add("Witch and Bats", LuckLevel.UNLUCKY, (c, r) -> {
            effectHolder("blindness").ifPresent(h ->
                    c.player().addEffect(new MobEffectInstance(h, 30, 1)));
            spawn(EntityTypes.WITCH, c.level(), center(c.pos()));
            for (int i = 0; i < 16; i++) {
                spawn(EntityTypes.BAT, c.level(), center(c.pos()));
            }
        });
        add("Explosion", LuckLevel.UNLUCKY, (c, r) -> c.level().explode(null,
                c.pos().getX() + 0.5, c.pos().getY() + 0.5, c.pos().getZ() + 0.5,
                7.0F, Level.ExplosionInteraction.BLOCK));
        add("Void Hole", LuckLevel.UNLUCKY, (c, r) -> {
            BlockPos pp = c.player().blockPosition();
            int minY = c.level().getMinY();
            for (int x = pp.getX() - 1; x <= pp.getX() + 1; x++) {
                for (int z = pp.getZ() - 1; z <= pp.getZ() + 1; z++) {
                    for (int y = pp.getY() + 1; y >= minY; y--) {
                        c.level().setBlockAndUpdate(new BlockPos(x, y, z),
                                Blocks.AIR.defaultBlockState());
                    }
                }
            }
        });
        add("Anvil Rain", LuckLevel.UNLUCKY, (c, r) -> {
            BlockPos pp = c.player().blockPosition();
            for (int x = pp.getX() - 1; x <= pp.getX() + 1; x++) {
                for (int z = pp.getZ() - 1; z <= pp.getZ() + 1; z++) {
                    for (int y = pp.getY() - 1; y <= pp.getY() + 2; y++) {
                        BlockPos at = new BlockPos(x, y, z);
                        if (y == pp.getY() - 1) {
                            c.level().setBlockAndUpdate(at, Blocks.OBSIDIAN.defaultBlockState());
                        } else if (!(pp.getX() == x && pp.getZ() == z)) {
                            c.level().setBlockAndUpdate(at, Blocks.IRON_BARS.defaultBlockState());
                        }
                    }
                }
            }
            spawnFalling(c.level(), c.player().blockPosition(), 16.0, Blocks.ANVIL);
            spawnFalling(c.level(), c.player().blockPosition(), 24.0, Blocks.ANVIL);
        });
        add("Enclosed Water Pool", LuckLevel.UNLUCKY, (c, r) -> {
            BlockPos pp = c.player().blockPosition();
            for (int x = pp.getX() - 1; x <= pp.getX() + 1; x++) {
                for (int z = pp.getZ() - 1; z <= pp.getZ() + 1; z++) {
                    for (int y = pp.getY() - 1; y <= pp.getY() + 2; y++) {
                        BlockPos at = new BlockPos(x, y, z);
                        if (y == pp.getY() - 1 || y == pp.getY() + 2) {
                            c.level().setBlockAndUpdate(at, Blocks.OBSIDIAN.defaultBlockState());
                        } else if (pp.getX() == x && pp.getZ() == z) {
                            c.level().setBlockAndUpdate(at, Blocks.WATER.defaultBlockState());
                        } else {
                            c.level().setBlockAndUpdate(at, Blocks.OBSIDIAN.defaultBlockState());
                        }
                    }
                }
            }
        });
        add("TNT Rain", LuckLevel.UNLUCKY, (c, r) -> sprayTnt(c.level(), c.pos()));
        add("Flying Creepers", LuckLevel.UNLUCKY, (c, r) -> {
            for (int i = 0; i < 4; i++) {
                var bat = spawn(EntityTypes.BAT, c.level(), center(c.pos()));
                var creeper = spawn(EntityTypes.CREEPER, c.level(), center(c.pos()));
                if (bat instanceof net.minecraft.world.entity.LivingEntity batLiving
                        && creeper != null) {
                    effectHolder("invisibility").ifPresent(h ->
                            batLiving.addEffect(new MobEffectInstance(h, Integer.MAX_VALUE / 2, 255)));
                    creeper.startRiding(bat);
                }
            }
        });
        add("Flying TNT", LuckLevel.UNLUCKY, (c, r) -> {
            for (int i = 0; i < 6; i++) {
                var bat = spawn(EntityTypes.BAT, c.level(), center(c.pos()));
                if (bat instanceof net.minecraft.world.entity.LivingEntity batLiving) {
                    effectHolder("invisibility").ifPresent(h ->
                            batLiving.addEffect(new MobEffectInstance(h, Integer.MAX_VALUE / 2, 255)));
                    Vec3 ctr = center(c.pos());
                    PrimedTnt tnt = new PrimedTnt(c.level(), ctr.x, ctr.y, ctr.z, null);
                    c.level().addFreshEntity(tnt);
                    tnt.startRiding(bat);
                }
            }
        });
        add("Normal and Fake Diamond Block", LuckLevel.UNLUCKY, (c, r) -> {
            c.level().setBlockAndUpdate(c.pos().above(2), Blocks.DIAMOND_BLOCK.defaultBlockState());
            c.level().setBlockAndUpdate(c.pos().above(), Blocks.DIAMOND_BLOCK.defaultBlockState());
            sendTitle(c.player(), "", ChatFormatting.GRAY + "" + ChatFormatting.ITALIC
                    + "One is real, one is not...");
            BlockPos fake = r.nextInt(10) < 5 ? c.pos().above() : c.pos();
            String dim = c.level().dimension().identifier().toString();
            SlimefunStorage.get(c.level().getServer()).putBlock(dim,
                    fake.getX(), fake.getY(), fake.getZ(), LUCKY_BLOCK_UNLUCKY);
        });
        add("Bryan", LuckLevel.UNLUCKY, (c, r) -> {
            var zombie = spawnZombie(c, 60.0, "Bryan", ChatFormatting.YELLOW);
            if (zombie != null) {
                zombie.setItemSlot(EquipmentSlot.MAINHAND,
                        luckyGear(c.level(), new ItemStack(Items.GOLDEN_AXE), "Lucky Axe",
                                new String[][] {{"sharpness", "10"}, {"efficiency", "10"},
                                        {"fortune", "10"}, {"unbreaking", "10"}}));
                zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
            }
        });
        add("Walshrus", LuckLevel.UNLUCKY, (c, r) -> {
            var zombie = spawnZombie(c, 40.0, "Walshrus", ChatFormatting.DARK_RED);
            if (zombie != null) {
                zombie.setItemSlot(EquipmentSlot.HEAD, texturedHead(
                        "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvYzk2NmYwZWJkNzdmMWJjZDY1NmZhMmRjM2VmMDMwM2UyNmE2YTNkZTQ5OGMzOTk5ZDM5ZmRjYWNjNWY1YWQifX19"));
                zombie.setDropChance(EquipmentSlot.HEAD, 0.0F);
                zombie.setItemSlot(EquipmentSlot.MAINHAND,
                        luckyGear(c.level(), new ItemStack(Items.GOLDEN_SWORD), "Lucky Sword",
                                new String[][] {{"sharpness", "10"}, {"looting", "10"},
                                        {"unbreaking", "10"}, {"fire_aspect", "5"}}));
                zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
            }
        });
        add("Up up and away", LuckLevel.UNLUCKY, (c, r) -> {
            sendTitle(c.player(), "", ChatFormatting.AQUA + "Up up and away!");
            c.player().setDeltaMovement(0.0, 2.75, 0.0);
            if (c.player().connection != null) {
                c.player().connection.send(
                        new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(c.player()));
            }
        });
        // Upstream file/class name swap is faithful: "CobwebSurprise" spawns the
        // giant slime and "GiantSlimeSurprise" places the cobwebs.
        add("Giant Slime", LuckLevel.UNLUCKY, (c, r) -> {
            var slime = spawn(EntityTypes.SLIME, c.level(), center(c.pos()));
            if (slime instanceof net.minecraft.world.entity.monster.cubemob.Slime s) {
                s.setSize(7, true);
                s.setTarget(c.player());
            }
        });
        add("Cobwebs", LuckLevel.UNLUCKY, (c, r) -> {
            BlockPos feet = c.player().blockPosition();
            c.level().setBlockAndUpdate(feet, Blocks.COBWEB.defaultBlockState());
            c.level().setBlockAndUpdate(feet.above(), Blocks.COBWEB.defaultBlockState());
        });
        add("Angry Zombie Pigmen", LuckLevel.UNLUCKY, (c, r) -> {
            for (int i = 0; i < 4; i++) {
                var piglin = spawn(EntityTypes.ZOMBIFIED_PIGLIN, c.level(), scatterPos(c.pos(), r));
                if (piglin instanceof net.minecraft.world.entity.monster.zombie.ZombifiedPiglin z) {
                    z.setTarget(c.player());
                    z.startPersistentAngerTimer();
                }
            }
        });

        // ----- Pandora's Box surprises -----
        add("Reapers", LuckLevel.PANDORA, (c, r) -> {
            for (int i = 0; i < 4; i++) {
                var zombie = spawnZombie(c, 120.0, null, null);
                if (zombie != null) {
                    zombie.setItemSlot(EquipmentSlot.HEAD, texturedHead(
                            "eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNTkzN2FmMjYzMzI2ZTJiNDA5MDQyNzFiODMxYzNiMTc2ZWEyMWYwMTg2YmZhZjRlMTZlZWUxZTI4OWRkYWQ4In19fQ=="));
                    zombie.setDropChance(EquipmentSlot.HEAD, 0.0F);
                    zombie.setItemSlot(EquipmentSlot.MAINHAND,
                            luckyGear(c.level(), new ItemStack(Items.GOLDEN_HOE), "Lucky Hoe",
                                    new String[][] {{"sharpness", "10"}, {"looting", "10"},
                                            {"fire_aspect", "5"}, {"unbreaking", "10"}}));
                    zombie.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
                    effectHolder("invisibility").ifPresent(h ->
                            zombie.addEffect(new MobEffectInstance(h, Integer.MAX_VALUE / 2, 255)));
                    effectHolder("strength").ifPresent(h ->
                            zombie.addEffect(new MobEffectInstance(h, Integer.MAX_VALUE / 2, 1)));
                    effectHolder("speed").ifPresent(h ->
                            zombie.addEffect(new MobEffectInstance(h, Integer.MAX_VALUE / 2, 1)));
                }
            }
        });
        add("Iron Golem Invasion", LuckLevel.PANDORA, (c, r) -> {
            for (int i = 0; i < 12; i++) {
                var golem = spawn(EntityTypes.IRON_GOLEM, c.level(), center(c.pos()));
                if (golem instanceof net.minecraft.world.entity.animal.golem.IronGolem g) {
                    effectHolder("strength").ifPresent(h ->
                            g.addEffect(new MobEffectInstance(h, Integer.MAX_VALUE / 2, 3)));
                    effectHolder("speed").ifPresent(h ->
                            g.addEffect(new MobEffectInstance(h, Integer.MAX_VALUE / 2, 1)));
                    g.setTarget(c.player());
                }
            }
        });
    }

    // ---------------- helpers ----------------

    private static Zombie spawnZombie(Context c, double maxHealth, String name,
            ChatFormatting color) {
        var entity = spawn(EntityTypes.ZOMBIE, c.level(), center(c.pos()));
        if (!(entity instanceof Zombie zombie)) {
            return null;
        }
        var attr = zombie.getAttribute(Attributes.MAX_HEALTH);
        if (attr != null) {
            attr.setBaseValue(maxHealth);
        }
        zombie.setHealth((float) maxHealth);
        zombie.setCanPickUpLoot(false);
        if (name != null && color != null) {
            zombie.setCustomName(Component.literal(name).withStyle(color));
            zombie.setCustomNameVisible(true);
        }
        return zombie;
    }

    private static Vec3 center(BlockPos pos) {
        return Vec3.atCenterOf(pos);
    }

    private static Vec3 scatterPos(BlockPos pos, ThreadLocalRandom r) {
        // Upstream: x/z offset by nextInt(4) - nextInt(8), one block up.
        return new Vec3(pos.getX() + 0.5 + r.nextInt(4) - (double) r.nextInt(8),
                pos.getY() + 1,
                pos.getZ() + 0.5 + r.nextInt(4) - (double) r.nextInt(8));
    }

    private static Entity spawn(EntityType<?> type, ServerLevel level, Vec3 pos) {
        var entity = type.create(level, EntitySpawnReason.NATURAL);
        if (entity == null) {
            return null;
        }
        entity.snapTo(pos.x, pos.y, pos.z);
        if (!level.addFreshEntity(entity)) {
            return null;
        }
        return entity;
    }

    private static void dropItems(ServerLevel level, BlockPos pos, ItemStack... stacks) {
        for (ItemStack stack : stacks) {
            ItemEntity drop = new ItemEntity(level,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
            drop.setDefaultPickUpDelay();
            drop.setDeltaMovement(
                    (level.getRandom().nextDouble() - 0.5) * 0.25,
                    level.getRandom().nextDouble() * 0.2 + 0.1,
                    (level.getRandom().nextDouble() - 0.5) * 0.25);
            level.addFreshEntity(drop);
        }
    }

    private static void strikeLightning(ServerLevel level, double x, double y, double z) {
        LightningBolt bolt = new LightningBolt(EntityTypes.LIGHTNING_BOLT, level);
        bolt.snapTo(x, y, z);
        level.addFreshEntity(bolt);
    }

    private static void spawnFalling(ServerLevel level, BlockPos pos, double yOffset, Block block) {
        net.minecraft.world.entity.item.FallingBlockEntity.fall(level,
                BlockPos.containing(pos.getX() + 0.5, pos.getY() + yOffset, pos.getZ() + 0.5),
                block.defaultBlockState());
    }

    private static final double[][] SPRAY_VELOCITIES = {
            {0, 0.5, 0.15}, {0.15, 0.5, 0.15}, {0.15, 0.5, 0}, {0, 0.5, -0.15},
            {-0.15, 0.5, -0.15}, {-0.15, 0.5, 0}, {-0.15, 0.5, 0.15}, {0.15, 0.5, -0.15}};

    private static void sprayProjectiles(ServerLevel level, BlockPos pos, EntityType<?> type) {
        for (double[] v : SPRAY_VELOCITIES) {
            var entity = type.create(level, EntitySpawnReason.NATURAL);
            if (entity != null) {
                entity.snapTo(pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5);
                if (level.addFreshEntity(entity)) {
                    entity.setDeltaMovement(v[0], v[1], v[2]);
                }
            }
        }
    }

    private static void sprayTnt(ServerLevel level, BlockPos pos) {
        for (double[] v : SPRAY_VELOCITIES) {
            PrimedTnt tnt = new PrimedTnt(level,
                    pos.getX() + 0.5, pos.getY() + 2, pos.getZ() + 0.5, null);
            if (level.addFreshEntity(tnt)) {
                tnt.setDeltaMovement(v[0], v[1], v[2]);
            }
        }
    }

    /** Upstream FireworkUtils.launchRandom(player, 3): three fireworks scattered
     *  within +/-3 blocks horizontally. */
    private static void launchFirework(ServerLevel level, ServerPlayer player) {
        var rand = level.getRandom();
        for (int i = 0; i < 3; i++) {
            int color = DyeColor.byId(rand.nextInt(16)).getFireworkColor();
            var explosion = new net.minecraft.world.item.component.FireworkExplosion(
                    net.minecraft.world.item.component.FireworkExplosion.Shape.SMALL_BALL,
                    it.unimi.dsi.fastutil.ints.IntList.of(color),
                    it.unimi.dsi.fastutil.ints.IntList.of(), false, false);
            var rocket = new ItemStack(Items.FIREWORK_ROCKET);
            rocket.set(DataComponents.FIREWORKS,
                    new net.minecraft.world.item.component.Fireworks(1, List.of(explosion)));
            double x = player.getX() + rand.nextInt(6) - 3;
            double z = player.getZ() + rand.nextInt(6) - 3;
            var entity = new net.minecraft.world.entity.projectile.FireworkRocketEntity(
                    level, player, x, player.getY() + 0.5, z, rocket);
            level.addFreshEntity(entity);
        }
    }

    private static void sendTitle(ServerPlayer player, String title, String subtitle) {
        if (player.connection == null) {
            return; // GameTest mock players have no network connection
        }
        player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 20, 10));
        player.connection.send(new ClientboundSetTitleTextPacket(Component.literal(title)));
        player.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(subtitle)));
    }

    private static Component goldBold(String text) {
        return Component.literal(text).withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
                .withStyle(style -> style.withItalic(false));
    }

    private static ItemStack luckyGear(ServerLevel level, ItemStack stack, String name,
            String[][] enchants) {
        stack.set(DataComponents.CUSTOM_NAME, goldBold(name));
        var lookup = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var mutable = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        for (String[] e : enchants) {
            var key = ResourceKey.create(Registries.ENCHANTMENT,
                    Identifier.withDefaultNamespace(e[0]));
            lookup.get(key).ifPresent(h -> mutable.set(h, Integer.parseInt(e[1])));
        }
        stack.set(DataComponents.ENCHANTMENTS, mutable.toImmutable());
        return stack;
    }

    private static ItemStack luckyArmor(ServerLevel level, ItemStack stack, String name) {
        return luckyGear(level, stack, name,
                new String[][] {{"protection", "10"}, {"projectile_protection", "10"},
                        {"blast_protection", "5"}, {"thorns", "10"}, {"unbreaking", "10"}});
    }

    private static java.util.Optional<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>>
            effectHolder(String id) {
        return BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace(id))
                .map(h -> (net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>) h);
    }

    private static ItemStack luckyPotion(boolean lucky, int colorRgb, String effectId,
            int duration, int amplifier) {
        ItemStack potion = new ItemStack(lucky ? Items.POTION : Items.SPLASH_POTION);
        List<MobEffectInstance> effects = new ArrayList<>();
        effectHolder(effectId).ifPresent(h -> effects.add(new MobEffectInstance(h, duration, amplifier)));
        potion.set(DataComponents.POTION_CONTENTS, new PotionContents(
                java.util.Optional.empty(), java.util.Optional.of(colorRgb), effects,
                java.util.Optional.empty()));
        potion.set(DataComponents.CUSTOM_NAME, Component
                .literal((lucky ? "Lucky" : "Unlucky") + " potion")
                .withStyle(lucky ? ChatFormatting.GOLD : ChatFormatting.RED)
                .withStyle(style -> style.withItalic(false)));
        return potion;
    }

    /** Player head with an upstream base64 textures property (Walshrus/Reaper). */
    private static ItemStack texturedHead(String base64Textures) {
        ItemStack head = new ItemStack(Items.PLAYER_HEAD);
        var props = com.google.common.collect.LinkedHashMultimap
                .<String, Property>create();
        props.put("textures", new Property("textures", base64Textures));
        GameProfile profile = new GameProfile(
                UUID.nameUUIDFromBytes(base64Textures.getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "LuckyBlocks", new com.mojang.authlib.properties.PropertyMap(props));
        head.set(DataComponents.PROFILE,
                net.minecraft.world.item.component.ResolvableProfile.createResolved(profile));
        return head;
    }
}

package com.slimefun.fabric;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Port of upstream TickEvents trait handlers.
 */
public final class TinkerTraitTick {

    private static final EquipmentSlot[] ARMOUR_SLOTS = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final Map<ServerLevel, Map<PoweredTarget, PendingPower>> POWERED = new WeakHashMap<>();

    private record PoweredTarget(BlockPos pos, UUID wearer) {}
    private record PendingPower(Map<BlockPos, PowerChange> blocks, long expiresAt) {}
    private record PowerChange(BlockState original, BlockState powered) {}

    private TinkerTraitTick() {}

    public static void register(Map<String, TinkerTraits.TraitHandler> handlers) {
        handlers.put("TickEvents.bindCarbonMesh", TinkerTraitTick::bindCarbonMesh);
        handlers.put("TickEvents.bindSlimesteel", TinkerTraitTick::bindSlimesteel);
        handlers.put("TickEvents.bindWarpedRoot", TinkerTraitTick::bindWarpedRoot);
        handlers.put("TickEvents.binderCrimsonRoot", TinkerTraitTick::binderCrimsonRoot);
        handlers.put("TickEvents.binderTwistingVine", TinkerTraitTick::binderTwistingVine);
        handlers.put("TickEvents.binderVine", TinkerTraitTick::binderVine);
        handlers.put("TickEvents.binderWeepingVine", TinkerTraitTick::binderWeepingVine);
        handlers.put("TickEvents.brightBurn", TinkerTraitTick::brightBurn);
        handlers.put("TickEvents.gambesonCarbonMesh", TinkerTraitTick::gambesonCarbonMesh);
        handlers.put("TickEvents.gambesonCrimsonRoots", TinkerTraitTick::gambesonCrimsonRoots);
        handlers.put("TickEvents.gambesonGhostly", TinkerTraitTick::gambesonGhostly);
        handlers.put("TickEvents.gambesonRubber", TinkerTraitTick::gambesonRubber);
        handlers.put("TickEvents.gambesonTwistingWines", TinkerTraitTick::gambesonTwistingWines);
        handlers.put("TickEvents.gambesonVex", TinkerTraitTick::gambesonVex);
        handlers.put("TickEvents.gambesonVine", TinkerTraitTick::gambesonVine);
        handlers.put("TickEvents.gambesonWarpedRoots", TinkerTraitTick::gambesonWarpedRoots);
        handlers.put("TickEvents.gambesonWeepingVines", TinkerTraitTick::gambesonWeepingVines);
        handlers.put("TickEvents.headAlubronze", TinkerTraitTick::headAlubronze);
        handlers.put("TickEvents.headBillon", TinkerTraitTick::headBillon);
        handlers.put("TickEvents.headBrass", TinkerTraitTick::headBrass);
        handlers.put("TickEvents.headBronze", TinkerTraitTick::headBronze);
        handlers.put("TickEvents.headDuralium", TinkerTraitTick::headDuralium);
        handlers.put("TickEvents.headGold", TinkerTraitTick::headGold);
        handlers.put("TickEvents.headMagic", TinkerTraitTick::headMagic);
        handlers.put("TickEvents.headMetal", TinkerTraitTick::headMetal);
        handlers.put("TickEvents.headMixedMetal", TinkerTraitTick::headMixedMetal);
        handlers.put("TickEvents.headMythril", TinkerTraitTick::headMythril);
        handlers.put("TickEvents.headOsmiumSuperalloy", TinkerTraitTick::headOsmiumSuperalloy);
        handlers.put("TickEvents.headSingGold", TinkerTraitTick::headSingGold);
        handlers.put("TickEvents.headSingTin", TinkerTraitTick::headSingTin);
        handlers.put("TickEvents.headSingZinc", TinkerTraitTick::headSingZinc);
        handlers.put("TickEvents.headSolder", TinkerTraitTick::headSolder);
        handlers.put("TickEvents.headTin", TinkerTraitTick::headTin);
        handlers.put("TickEvents.headZinc", TinkerTraitTick::headZinc);
        handlers.put("TickEvents.hyperbolic", TinkerTraitTick::hyperbolic);
        handlers.put("TickEvents.linksCobalt", TinkerTraitTick::linksCobalt);
        handlers.put("TickEvents.linksCorBronze", TinkerTraitTick::linksCorBronze);
        handlers.put("TickEvents.linksCringleium", TinkerTraitTick::linksCringleium);
        handlers.put("TickEvents.linksGhostly", TinkerTraitTick::linksGhostly);
        handlers.put("TickEvents.linksGold", TinkerTraitTick::linksGold);
        handlers.put("TickEvents.linksLead", TinkerTraitTick::linksLead);
        handlers.put("TickEvents.linksLove", TinkerTraitTick::linksLove);
        handlers.put("TickEvents.linksMagnesium", TinkerTraitTick::linksMagnesium);
        handlers.put("TickEvents.linksNickel", TinkerTraitTick::linksNickel);
        handlers.put("TickEvents.linksOsmiumSuperalloy", TinkerTraitTick::linksOsmiumSuperalloy);
        handlers.put("TickEvents.linksRedstoneAlloy", TinkerTraitTick::linksRedstoneAlloy);
        handlers.put("TickEvents.linksSingGold", TinkerTraitTick::linksSingGold);
        handlers.put("TickEvents.linksSingLead", TinkerTraitTick::linksSingLead);
        handlers.put("TickEvents.linksSingMagnesium", TinkerTraitTick::linksSingMagnesium);
        handlers.put("TickEvents.linksStainlessSteel", TinkerTraitTick::linksStainlessSteel);
        handlers.put("TickEvents.linksSteel", TinkerTraitTick::linksSteel);
        handlers.put("TickEvents.plateAluBronze", TinkerTraitTick::plateAluBronze);
        handlers.put("TickEvents.plateAluminum", TinkerTraitTick::plateAluminum);
        handlers.put("TickEvents.plateAnniversary", TinkerTraitTick::plateAnniversary);
        handlers.put("TickEvents.plateBoomerite", TinkerTraitTick::plateBoomerite);
        handlers.put("TickEvents.plateCobalt", TinkerTraitTick::plateCobalt);
        handlers.put("TickEvents.plateCorBronze", TinkerTraitTick::plateCorBronze);
        handlers.put("TickEvents.plateDamSteel", TinkerTraitTick::plateDamSteel);
        handlers.put("TickEvents.plateDaxiAbsorption", TinkerTraitTick::plateDaxiAbsorption);
        handlers.put("TickEvents.plateDaxiFortitude", TinkerTraitTick::plateDaxiFortitude);
        handlers.put("TickEvents.plateDaxiRegeneration", TinkerTraitTick::plateDaxiRegeneration);
        handlers.put("TickEvents.plateDaxiSaturation", TinkerTraitTick::plateDaxiSaturation);
        handlers.put("TickEvents.plateEarth", TinkerTraitTick::plateEarth);
        handlers.put("TickEvents.plateFerrosilicon", TinkerTraitTick::plateFerrosilicon);
        handlers.put("TickEvents.plateLead", TinkerTraitTick::plateLead);
        handlers.put("TickEvents.plateMagnesium", TinkerTraitTick::plateMagnesium);
        handlers.put("TickEvents.plateNickel", TinkerTraitTick::plateNickel);
        handlers.put("TickEvents.plateOsmium", TinkerTraitTick::plateOsmium);
        handlers.put("TickEvents.plateOsmiumSuperalloy", TinkerTraitTick::plateOsmiumSuperalloy);
        handlers.put("TickEvents.plateRedstoneAlloy", TinkerTraitTick::plateRedstoneAlloy);
        handlers.put("TickEvents.plateReinforcedSlimesteel", TinkerTraitTick::plateReinforcedSlimesteel);
        handlers.put("TickEvents.plateSegganesson", TinkerTraitTick::plateSegganesson);
        handlers.put("TickEvents.plateSingAluminium", TinkerTraitTick::plateSingAluminium);
        handlers.put("TickEvents.plateSingLead", TinkerTraitTick::plateSingLead);
        handlers.put("TickEvents.plateSingMagnesium", TinkerTraitTick::plateSingMagnesium);
        handlers.put("TickEvents.plateSingTin", TinkerTraitTick::plateSingTin);
        handlers.put("TickEvents.plateStardust", TinkerTraitTick::plateStardust);
        handlers.put("TickEvents.plateUnpatentabilum", TinkerTraitTick::plateUnpatentabilum);
        handlers.put("TickEvents.rodBillon", TinkerTraitTick::rodBillon);
        handlers.put("TickEvents.rodBrass", TinkerTraitTick::rodBrass);
        handlers.put("TickEvents.rodBronze", TinkerTraitTick::rodBronze);
        handlers.put("TickEvents.rodCorbronze", TinkerTraitTick::rodCorbronze);
        handlers.put("TickEvents.rodDamsteel", TinkerTraitTick::rodDamsteel);
        handlers.put("TickEvents.rodFortune", TinkerTraitTick::rodFortune);
        handlers.put("TickEvents.rodGold", TinkerTraitTick::rodGold);
        handlers.put("TickEvents.rodIron", TinkerTraitTick::rodIron);
        handlers.put("TickEvents.rodLead", TinkerTraitTick::rodLead);
        handlers.put("TickEvents.rodMagic", TinkerTraitTick::rodMagic);
        handlers.put("TickEvents.rodMagnesium", TinkerTraitTick::rodMagnesium);
        handlers.put("TickEvents.rodMythril", TinkerTraitTick::rodMythril);
        handlers.put("TickEvents.rodRefinedIron", TinkerTraitTick::rodRefinedIron);
        handlers.put("TickEvents.rodSegganesson", TinkerTraitTick::rodSegganesson);
        handlers.put("TickEvents.rodSilver", TinkerTraitTick::rodSilver);
        handlers.put("TickEvents.rodSingGold", TinkerTraitTick::rodSingGold);
        handlers.put("TickEvents.rodSingIron", TinkerTraitTick::rodSingIron);
        handlers.put("TickEvents.rodSingLead", TinkerTraitTick::rodSingLead);
        handlers.put("TickEvents.rodSingMagnesium", TinkerTraitTick::rodSingMagnesium);
        handlers.put("TickEvents.rodSingTin", TinkerTraitTick::rodSingTin);
        handlers.put("TickEvents.rodSingZinc", TinkerTraitTick::rodSingZinc);
        handlers.put("TickEvents.rodStarDust", TinkerTraitTick::rodStarDust);
        handlers.put("TickEvents.rodSteel", TinkerTraitTick::rodSteel);
        handlers.put("TickEvents.rodTin", TinkerTraitTick::rodTin);
        handlers.put("TickEvents.rodZinc", TinkerTraitTick::rodZinc);
    }

    private static java.util.List<Entity> nearby(Player player, double range) {
        AABB box = player.getBoundingBox().inflate(range);
        return player.level().getEntities(player, box);
    }

    private static void attractItems(Player player, double range, boolean midpoint, double chance) {
        for (Entity entity : nearby(player, range)) {
            if (entity instanceof ItemEntity) {
                if (chance < 1.0 && ThreadLocalRandom.current().nextDouble() >= chance) {
                    continue;
                }
                Vec3 target = midpoint ? TinkerTraits.mid(entity.position(), player.position()) : player.position();
                entity.setPos(target.x, target.y, target.z);
            }
        }
    }

    static void bindCarbonMesh(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SPEED);
    }

    static void bindSlimesteel(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.JUMP_BOOST, 2);
    }

    static void bindWarpedRoot(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(1, 5) == 1) {
            Player player = friend.player;
            player.setHealth(Math.min(player.getHealth() + 1, (float) player.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)));
        }
    }

    static void binderCrimsonRoot(TinkerTraits.Friend friend) {
        if (!TinkerTraits.day(friend.player.level()) && ThreadLocalRandom.current().nextInt(1, 5) == 1) {
            TinkerTraits.incrementRepair(friend.tool);
        }
    }

    static void binderTwistingVine(TinkerTraits.Friend friend) {
        attractItems(friend.player, 5, true, 1.0);
    }

    static void binderVine(TinkerTraits.Friend friend) {
        if (TinkerTraits.day(friend.player.level()) && ThreadLocalRandom.current().nextInt(1, 5) == 1) {
            TinkerTraits.incrementRepair(friend.tool);
        }
    }

    static void binderWeepingVine(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.BAD_OMEN);
    }

    static void brightBurn(TinkerTraits.Friend friend) {
        friend.brightBurn++;
        if (friend.brightBurn >= 4) {
            for (Entity entity : nearby(friend.player, 5)) {
                if (entity instanceof Monster monster && !(entity instanceof WitherBoss) && !(entity instanceof EnderDragon)) {
                    TinkerTraits.push(monster, friend.player.position(), 0.3);
                }
            }
        }
    }

    static void gambesonCarbonMesh(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SPEED);
    }

    static void gambesonCrimsonRoots(TinkerTraits.Friend friend) {
        if (!TinkerTraits.day(friend.player.level()) && ThreadLocalRandom.current().nextInt(1, 5) == 1) {
            TinkerTraits.incrementRepair(friend.activeStack);
        }
    }

    static void gambesonGhostly(TinkerTraits.Friend friend) {
        ItemStack stack = friend.activeStack;
        if (TinkerModifierEffects.isTinkersBroken(stack)) {
            return;
        }
        ServerLevel level = (ServerLevel) friend.player.level();
        for (Entity entity : nearby(friend.player, 3)) {
            if (entity instanceof net.minecraft.world.entity.Mob mob && mob.getHealth() >= 2) {
                mob.hurtServer(level, friend.player.damageSources().magic(), 1);
                level.sendParticles(net.minecraft.core.particles.ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFFF), mob.getX(), mob.getY() + 0.5, mob.getZ(), 1, 0.5, 0.5, 0.5, 0);
                TinkerTraits.damageTinkersItem(stack, 1);
            }
        }
    }

    static void gambesonRubber(TinkerTraits.Friend friend) {
        friend.player.setRemainingFireTicks(TinkerTraits.TICK_RATE + 5);
    }

    static void gambesonTwistingWines(TinkerTraits.Friend friend) {
        attractItems(friend.player, 5, true, 1.0);
    }

    static void gambesonVex(TinkerTraits.Friend friend) {
        ItemStack stack = friend.activeStack;
        Player player = friend.player;
        if (!TinkerTraits.onCooldown(stack, "annoying")) {
            ServerLevel level = (ServerLevel) player.level();
            double x = player.getX() + ThreadLocalRandom.current().nextInt(-3, 4);
            double y = player.getY() + ThreadLocalRandom.current().nextInt(-3, 4);
            double z = player.getZ() + ThreadLocalRandom.current().nextInt(-3, 4);
            Vex vex = new Vex(net.minecraft.world.entity.EntityTypes.VEX, level);
            vex.setPos(x, y, z);
            level.addFreshEntity(vex);
            vex.setTarget(player);
            TinkerTraits.setCooldown(stack, "annoying", 600000);
        }
    }

    static void gambesonVine(TinkerTraits.Friend friend) {
        if (TinkerTraits.day(friend.player.level()) && ThreadLocalRandom.current().nextInt(1, 5) == 1) {
            TinkerTraits.incrementRepair(friend.activeStack);
        }
    }

    static void gambesonWarpedRoots(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 4)) {
            Player player = friend.player;
            player.setHealth(Math.min(player.getHealth() + 1, (float) player.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)));
        }
    }

    static void gambesonWeepingVines(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.BAD_OMEN);
    }

    static void headAlubronze(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.STRENGTH);
    }

    static void headBillon(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.HASTE);
    }

    static void headBrass(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.UNLUCK, 3);
    }

    static void headBronze(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.FIRE_RESISTANCE);
    }

    static void headDuralium(TinkerTraits.Friend friend) {
        if (TinkerModifierEffects.isTinkersBroken(friend.tool)) {
            TinkerTraits.effect(friend, MobEffects.MINING_FATIGUE);
        }
    }

    static void headGold(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.INVISIBILITY);
    }

    static void headMagic(TinkerTraits.Friend friend) {
        ServerLevel level = (ServerLevel) friend.player.level();
        for (Entity entity : nearby(friend.player, 5)) {
            int rnd = ThreadLocalRandom.current().nextInt(1, 10);
            if (!(entity instanceof LivingEntity living) || entity instanceof net.minecraft.world.entity.decoration.ArmorStand) {
                continue;
            }
            switch (rnd) {
                case 1 -> TinkerTraits.push(living, friend.player.position(), 3);
                case 2 -> living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        MobEffects.POISON, 100, 0, true, true, false));
                case 3 -> {
                    double x = living.getX() + ThreadLocalRandom.current().nextInt(-25, 26);
                    double y = living.getY() + ThreadLocalRandom.current().nextInt(0, 5);
                    double z = living.getZ() + ThreadLocalRandom.current().nextInt(-25, 26);
                    BlockPos pos = BlockPos.containing(x, y, z);
                    if (level.getBlockState(pos).isAir()) {
                        living.teleportTo(x, y, z);
                        level.sendParticles(ParticleTypes.REVERSE_PORTAL, friend.player.getX(),
                                friend.player.getY(), friend.player.getZ(), 10, 0.2, 0.2, 0.2, 0);
                    }
                }
                case 4 -> living.setRemainingFireTicks(40);
                case 5 -> living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        MobEffects.SPEED, 60, 4, true, true, false));
                default -> { }
            }
        }
    }

    static void headMetal(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.HASTE, 2);
    }

    static void headMixedMetal(TinkerTraits.Friend friend) {
        int rnd = ThreadLocalRandom.current().nextInt(1, 4);
        if (rnd == 1) {
            TinkerTraits.effect(friend, MobEffects.SPEED);
        } else if (rnd == 2) {
            TinkerTraits.effect(friend, MobEffects.FIRE_RESISTANCE);
        } else if (rnd == 3) {
            TinkerTraits.effect(friend, MobEffects.LUCK);
        }
    }

    static void headMythril(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.HASTE, 2);
        TinkerTraits.effect(friend, MobEffects.SPEED);
    }

    static void headOsmiumSuperalloy(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.MINING_FATIGUE);
    }

    static void headSingGold(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.INVISIBILITY, 2);
    }

    static void headSingTin(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.LUCK, 2);
        TinkerTraits.effect(friend, MobEffects.SPEED, 2);
    }

    static void headSingZinc(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.DOLPHINS_GRACE, 2);
    }

    static void headSolder(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.INVISIBILITY);
    }

    static void headTin(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.LUCK);
    }

    static void headZinc(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.DOLPHINS_GRACE);
    }

    static void hyperbolic(TinkerTraits.Friend friend) {
        friend.hyperbolic++;
        // upstream: with 8+ hyperbolic parts worn inside the dimensionalhome world,
        // the hidden charge store fills by 1 per tick per piece up to 50.
        if (friend.hyperbolic >= 8 && friend.player.level().dimension().identifier().getPath().equals("dimensionalhome")) {
            ItemStack armor = friend.activeStack;
            if (armor.isEmpty()) {
                return;
            }
            net.minecraft.world.item.component.CustomData data = armor.get(
                    net.minecraft.core.component.DataComponents.CUSTOM_DATA);
            net.minecraft.nbt.CompoundTag tag = data == null ? new net.minecraft.nbt.CompoundTag()
                    : data.copyTag();
            int amount = tag.getInt("tinker_hyperbolic").orElse(0);
            tag.putInt("tinker_hyperbolic", Math.min(amount + 1, 50));
            armor.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                    net.minecraft.world.item.component.CustomData.of(tag));
        }
    }

    static void linksCobalt(TinkerTraits.Friend friend) {
        friend.negativity++;
    }

    static void linksCorBronze(TinkerTraits.Friend friend) {
        var dimension = friend.player.level().dimension();
        if (dimension == Level.NETHER) {
            TinkerTraits.effect(friend, MobEffects.SPEED, 2);
        } else if (dimension == Level.END) {
            TinkerTraits.effect(friend, MobEffects.SLOWNESS);
        }
    }

    static void linksCringleium(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SATURATION, 2);
    }

    static void linksGhostly(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.LEVITATION);
    }

    static void linksGold(TinkerTraits.Friend friend) {
        calmPiglins(friend.player);
    }

    static void linksLead(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.POISON, 2);
    }

    static void linksLove(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.REGENERATION, 1);
    }

    static void linksMagnesium(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.NIGHT_VISION);
    }

    static void linksNickel(TinkerTraits.Friend friend) {
        friend.positivity++;
    }

    static void linksOsmiumSuperalloy(TinkerTraits.Friend friend) {
        ServerLevel level = (ServerLevel) friend.player.level();
        for (Entity entity : nearby(friend.player, 2)) {
            if (entity instanceof net.minecraft.world.entity.Mob mob && mob.getHealth() > 1) {
                mob.hurtServer(level, friend.player.damageSources().playerAttack(friend.player), 1);
            }
        }
    }

    static void linksRedstoneAlloy(TinkerTraits.Friend friend) {
        powerAround(friend.player, BlockPos.containing(friend.player.position().add(0, -1, 0)));
    }

    static void linksSingGold(TinkerTraits.Friend friend) {
        calmPiglins(friend.player);
    }

    static void linksSingLead(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.POISON, 5);
    }

    static void linksSingMagnesium(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.NIGHT_VISION);
        for (Entity entity : nearby(friend.player, 10)) {
            if (entity instanceof net.minecraft.world.entity.Mob mob) {
                mob.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.GLOWING, 100, 0));
            }
        }
    }

    static void linksStainlessSteel(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.WATER_BREATHING);
    }

    static void linksSteel(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.HEALTH_BOOST);
    }

    static void plateAluBronze(TinkerTraits.Friend friend) {
        // Upstream: 1-in-5 per tick to pick a grass block near the player and
        // plant a random flower (1-in-101 wither rose) on it.
        if (ThreadLocalRandom.current().nextInt(0, 5) != 0) {
            return;
        }
        Player player = friend.player;
        ServerLevel level = (ServerLevel) player.level();
        BlockPos center = player.blockPosition();
        java.util.List<BlockPos> grass = new java.util.ArrayList<>();
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                for (int y = -1; y <= 1; y++) {
                    BlockPos pos = center.offset(x, y, z);
                    if (level.getBlockState(pos).is(Blocks.GRASS_BLOCK)
                            && level.getBlockState(pos.above()).isAir()) {
                        grass.add(pos.above());
                    }
                }
            }
        }
        if (grass.isEmpty()) {
            return;
        }
        BlockPos target = grass.get(0);
        if (ThreadLocalRandom.current().nextInt(0, 101) == 0) {
            level.setBlockAndUpdate(target, Blocks.WITHER_ROSE.defaultBlockState());
            return;
        }
        var flowers = new net.minecraft.world.level.block.Block[] {
            Blocks.DANDELION, Blocks.POPPY, Blocks.BLUE_ORCHID, Blocks.ALLIUM, Blocks.AZURE_BLUET,
            Blocks.WHITE_TULIP, Blocks.ORANGE_TULIP, Blocks.PINK_TULIP, Blocks.RED_TULIP,
            Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.LILY_OF_THE_VALLEY, Blocks.SUNFLOWER
        };
        level.setBlockAndUpdate(target,
                flowers[ThreadLocalRandom.current().nextInt(0, flowers.length)].defaultBlockState());
    }

    static void plateAluminum(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SPEED);
    }

    static void plateAnniversary(TinkerTraits.Friend friend) {
        friend.anniversary++;
        if (friend.anniversary >= 4) {
            TinkerTraits.effect(friend, MobEffects.REGENERATION, 1);
        }
    }

    static void plateBoomerite(TinkerTraits.Friend friend) {
        Player player = friend.player;
        ServerLevel level = (ServerLevel) player.level();
        net.minecraft.world.entity.item.PrimedTnt tnt = new net.minecraft.world.entity.item.PrimedTnt(
                level, player.getX(), player.getY(), player.getZ(), player);
        Vec3 direction = player.getLookAngle();
        tnt.setDeltaMovement(direction.x, 1, direction.z);
        level.addFreshEntity(tnt);
    }

    static void plateCobalt(TinkerTraits.Friend friend) {
        friend.negativity++;
    }

    static void plateCorBronze(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 5)) {
            for (Entity entity : nearby(friend.player, 2)) {
                if (entity instanceof net.minecraft.world.entity.Mob) {
                    entity.setRemainingFireTicks(100);
                }
            }
        }
    }

    static void plateDamSteel(TinkerTraits.Friend friend) {
        friend.compounding++;
        TinkerTraits.effect(friend, MobEffects.HEALTH_BOOST, friend.compounding);
    }

    static void plateDaxiAbsorption(TinkerTraits.Friend friend) {
        friend.daxiPlateMask |= 0b0001;
    }

    static void plateDaxiFortitude(TinkerTraits.Friend friend) {
        friend.daxiPlateMask |= 0b0010;
    }

    static void plateDaxiRegeneration(TinkerTraits.Friend friend) {
        friend.daxiPlateMask |= 0b0100;
    }

    static void plateDaxiSaturation(TinkerTraits.Friend friend) {
        friend.daxiPlateMask |= 0b1000;
    }

    static void plateEarth(TinkerTraits.Friend friend) {
        Player player = friend.player;
        ServerLevel level = (ServerLevel) player.level();
        BlockPos stood = player.blockPosition().below();
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos pos = stood.offset(x, 0, z);
                var state = level.getBlockState(pos);
                if (state.is(Blocks.LAVA) && state.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL) == 0) {
                    level.setBlockAndUpdate(pos, Blocks.MAGMA_BLOCK.defaultBlockState());
                    MagmaRevert.schedule(level, pos);
                }
            }
        }
    }

    static void plateFerrosilicon(TinkerTraits.Friend friend) {
        if (TinkerTraits.day(friend.player.level())) {
            TinkerTraits.incrementRepair(friend.activeStack);
        }
    }

    static void plateLead(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.POISON, 2);
    }

    static void plateMagnesium(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SPEED, 3);
    }

    static void plateNickel(TinkerTraits.Friend friend) {
        friend.positivity++;
    }

    static void plateOsmium(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SLOWNESS);
    }

    static void plateOsmiumSuperalloy(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 25)) {
            Player player = friend.player;
            ServerLevel level = (ServerLevel) player.level();
            int strikes = ThreadLocalRandom.current().nextInt(7, 15);
            for (int i = 0; i <= strikes; i++) {
                double x = player.getX() + ThreadLocalRandom.current().nextInt(-5, 6);
                double z = player.getZ() + ThreadLocalRandom.current().nextInt(-5, 6);
                net.minecraft.world.entity.LightningBolt bolt = new net.minecraft.world.entity.LightningBolt(
                        net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, level);
                bolt.setPos(x, player.getY(), z);
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }
        }
    }

    static void plateRedstoneAlloy(TinkerTraits.Friend friend) {
        var random = ThreadLocalRandom.current();
        var level = friend.player.level();
        for (int attempt = 0; attempt < 49; attempt++) {
            BlockPos target = friend.player.blockPosition().offset(
                    random.nextInt(-5, 6), random.nextInt(-2, 3), random.nextInt(-5, 6));
            if (level.isLoaded(target) && !level.getBlockState(target).isAir()) {
                powerAround(friend.player, target);
                return;
            }
        }
    }

    private static void powerAround(net.minecraft.server.level.ServerPlayer player, BlockPos target) {
        ServerLevel level = (ServerLevel) player.level();
        if (!level.isLoaded(target) || !level.mayInteract(player, target)) {
            return;
        }
        Map<BlockPos, PowerChange> changes = new HashMap<>();
        setPower(level, target, changes);
        for (Direction direction : Direction.values()) {
            BlockPos pos = target.relative(direction);
            if (level.isLoaded(pos) && level.mayInteract(player, pos)) {
                setPower(level, pos, changes);
            }
        }
        if (!changes.isEmpty()) {
            POWERED.computeIfAbsent(level, ignored -> new HashMap<>())
                    .computeIfAbsent(new PoweredTarget(target, player.getUUID()),
                            ignored -> new PendingPower(new HashMap<>(), level.getGameTime() + 100))
                    .blocks().putAll(changes);
        }
    }

    private static void setPower(ServerLevel level, BlockPos pos, Map<BlockPos, PowerChange> changes) {
        var state = level.getBlockState(pos);
        var updated = state;
        if (state.hasProperty(BlockStateProperties.POWERED)) {
            updated = state.setValue(BlockStateProperties.POWERED, true);
        } else if (state.hasProperty(BlockStateProperties.POWER)) {
            updated = state.setValue(BlockStateProperties.POWER, 15);
        } else if (state.getBlock() instanceof RedstoneLampBlock) {
            updated = state.setValue(BlockStateProperties.LIT, true);
        }
        if (state != updated && level.setBlockAndUpdate(pos, updated)) {
            changes.put(pos, new PowerChange(state, updated));
        }
    }

    private static void tickPoweredTargets(ServerLevel level) {
        var pending = POWERED.get(level);
        if (pending == null) {
            return;
        }
        long now = level.getGameTime();
        var iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            BlockPos pos = entry.getKey().pos();
            var power = entry.getValue();
            if (now < power.expiresAt() || !level.isLoaded(pos)) {
                continue;
            }
            var wearer = level.getPlayerByUUID(entry.getKey().wearer());
            if (wearer != null && Math.abs(wearer.getX() - pos.getX()) <= 1
                    && Math.abs(wearer.getY() - pos.getY()) <= 1
                    && Math.abs(wearer.getZ() - pos.getZ()) <= 1) {
                entry.setValue(new PendingPower(power.blocks(), now + 100));
                continue;
            }
            var blocks = power.blocks().entrySet().iterator();
            while (blocks.hasNext()) {
                var block = blocks.next();
                if (!level.isLoaded(block.getKey())) {
                    continue;
                }
                var change = block.getValue();
                if (level.getBlockState(block.getKey()) == change.powered()) {
                    level.setBlockAndUpdate(block.getKey(), change.original());
                }
                blocks.remove();
            }
            if (power.blocks().isEmpty()) {
                iterator.remove();
            }
        }
    }

    static void plateReinforcedSlimesteel(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.JUMP_BOOST);
        TinkerTraits.effect(friend, MobEffects.SPEED);
    }

    static void plateSegganesson(TinkerTraits.Friend friend) {
        friend.gravity++;
        if (TinkerTraits.testChance(friend.gravity, 4)) {
            for (Entity entity : nearby(friend.player, 4)) {
                Vec3 target = TinkerTraits.mid(entity.position(), friend.player.position());
                TinkerTraits.teleport(entity, target);
            }
        }
    }

    static void plateSingAluminium(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SPEED, 2);
    }

    static void plateSingLead(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.POISON, 5);
    }

    static void plateSingMagnesium(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SPEED, 2);
    }

    static void plateSingTin(TinkerTraits.Friend friend) {
        Player player = friend.player;
        player.removeEffect(MobEffects.POISON);
        player.removeEffect(MobEffects.HUNGER);
        player.removeEffect(MobEffects.WEAKNESS);
    }

    static void plateStardust(TinkerTraits.Friend friend) {
        Player player = friend.player;
        if (!TinkerTraits.day(player.level()) && TinkerTraits.testChance(5, 100)) {
            player.setHealth(Math.min(player.getHealth() + 1, (float) player.getAttributeValue(
                    net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)));
        }
    }

    static void plateUnpatentabilum(TinkerTraits.Friend friend) {
        Player player = friend.player;
        Entity looked = lookedAtEntity(player);
        if (looked != null && !(looked instanceof Player)
                && !(looked instanceof net.minecraft.world.entity.decoration.ArmorStand)
                && !(looked instanceof WitherBoss) && !(looked instanceof EnderDragon)) {
            TinkerTraits.teleport(looked, player.position());
        }
    }

    private static Entity lookedAtEntity(Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(10));
        Entity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity entity : player.level().getEntities(player, player.getBoundingBox().inflate(10))) {
            if (entity == player) {
                continue;
            }
            AABB box = entity.getBoundingBox().inflate(0.3);
            var hit = box.clip(eye, end);
            if (hit.isPresent()) {
                double dist = eye.distanceTo(hit.get());
                if (dist < bestDist) {
                    bestDist = dist;
                    best = entity;
                }
            }
        }
        return best;
    }

    static void rodBillon(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.JUMP_BOOST, 4);
    }

    static void rodBrass(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.WATER_BREATHING);
    }

    static void rodBronze(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.WITHER);
    }

    static void rodCorbronze(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.NAUSEA);
    }

    static void rodDamsteel(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.NIGHT_VISION);
    }

    static void rodFortune(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.INVISIBILITY, 3);
    }

    static void rodGold(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.GLOWING);
    }

    static void rodIron(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.STRENGTH);
    }

    static void rodLead(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.HEALTH_BOOST, 3);
        TinkerTraits.effect(friend, MobEffects.HUNGER);
    }

    static void rodMagic(TinkerTraits.Friend friend) {
        for (Entity entity : nearby(friend.player, 10)) {
            if (entity instanceof LivingEntity living) {
                living.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        MobEffects.GLOWING, TinkerTraits.TICK_RATE + 5, 0));
            }
        }
    }

    static void rodMagnesium(TinkerTraits.Friend friend) {
        attractItems(friend.player, 10, false, 0.5);
    }

    static void rodMythril(TinkerTraits.Friend friend) {
        for (Entity entity : nearby(friend.player, 5)) {
            if (entity instanceof Monster monster && !(entity instanceof WitherBoss) && !(entity instanceof EnderDragon)) {
                TinkerTraits.push(monster, friend.player.position(), 0.2);
            }
        }
    }

    static void rodRefinedIron(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SPEED);
    }

    static void rodSegganesson(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.BLINDNESS, 2);
        TinkerTraits.effect(friend, MobEffects.SPEED, 6);
    }

    static void rodSilver(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SLOW_FALLING, 3);
    }

    static void rodSingGold(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.GLOWING);
    }

    static void rodSingIron(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.STRENGTH, 2);
    }

    static void rodSingLead(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.HEALTH_BOOST, 2);
    }

    static void rodSingMagnesium(TinkerTraits.Friend friend) {
        attractItems(friend.player, 10, true, 1.0);
    }

    static void rodSingTin(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SATURATION, 3);
    }

    static void rodSingZinc(TinkerTraits.Friend friend) {
        if (friend.player.isShiftKeyDown()) {
            TinkerTraits.effect(friend, MobEffects.LEVITATION, 2);
        }
    }

    static void rodStarDust(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.GLOWING);
        for (Entity entity : nearby(friend.player, 10)) {
            if (entity instanceof Villager) {
                TinkerTraits.teleport(entity, TinkerTraits.mid(entity.position(), friend.player.position()));
            }
        }
    }

    static void rodSteel(TinkerTraits.Friend friend) {
        friend.incrementItemExpMod(0.5);
        TinkerTraits.effect(friend, MobEffects.SPEED);
    }

    static void rodTin(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.SATURATION);
    }

    static void rodZinc(TinkerTraits.Friend friend) {
        if (!friend.player.isShiftKeyDown()) {
            TinkerTraits.effect(friend, MobEffects.LEVITATION, 2);
        }
    }

    private static void calmPiglins(Player player) {
        for (Entity entity : nearby(player, 5)) {
            if (entity instanceof Piglin piglin) {
                // upstream: PersistentDataAPI ARMOUR_HAPPY_PIGLIN + target cancelled on retarget
                piglin.addTag("slimefun_happy_piglin_" + player.getUUID());
                piglin.setTarget(null);
            }
        }
    }

    /** Reverts magma blocks created by plateEarth after 100 ticks (5s), matching
     *  upstream RemoveMagmaBlock. */
    private static final class MagmaRevert {
        private static final java.util.List<long[]> PENDING = new java.util.ArrayList<>();

        static void schedule(ServerLevel level, BlockPos pos) {
            PENDING.add(new long[] {level.getGameTime() + 100, pos.asLong()});
        }

        public static void tick(ServerLevel level) {
            long now = level.getGameTime();
            PENDING.removeIf(entry -> {
                if (entry[0] > now) {
                    return false;
                }
                BlockPos pos = BlockPos.of(entry[1]);
                if (level.getBlockState(pos).is(Blocks.MAGMA_BLOCK)) {
                    level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
                }
                return true;
            });
        }
    }

    /** Every RUNNABLE_TICK_RATE ticks: run TICK traits for held tool and worn
     *  armour, then settle potion effects — upstream EffectTick runnable. */
    public static void tick(net.minecraft.server.MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            MagmaRevert.tick(level);
            TinkerTraitPlayerDamaged.tickWolves(level);
            tickPoweredTargets(level);
        }
        if (server.getTickCount() % TinkerTraits.TICK_RATE != 0) {
            return;
        }
        for (net.minecraft.server.level.ServerPlayer player : server.getPlayerList().getPlayers()) {
            TinkerTraits.Friend friend = new TinkerTraits.Friend(player);
            ItemStack held = player.getMainHandItem();
            boolean any = false;
            if (TinkerProgression.isTool(held)) {
                TinkerTraits.runToolEvent("TICK", friend, held);
                any = true;
            }
            for (EquipmentSlot slot : ARMOUR_SLOTS) {
                ItemStack piece = player.getItemBySlot(slot);
                if (TinkerProgression.isArmour(piece)) {
                    TinkerTraits.runArmourEvent("TICK", friend, piece, slot);
                    any = true;
                }
            }
            if (friend.daxiPlateMask == 0b1111 && player.isAlive()) {
                TranscendenceMechanics.extendTinkerProtection(player);
            }
            // Magnetic trait (nickel/cobalt plate+link accumulation).
            int pos = friend.positivity;
            int neg = friend.negativity;
            int range = (pos + neg) - Math.abs(pos - neg);
            if (range > 0) {
                attractItems(player, range, false, 1.0);
            }
            if (any) {
                TinkerTraits.settlePotionEffects(friend);
            }
            unequipBrokenArmour(player);
        }
    }

    private static void unequipBrokenArmour(net.minecraft.server.level.ServerPlayer player) {
        for (EquipmentSlot slot : ARMOUR_SLOTS) {
            ItemStack piece = player.getItemBySlot(slot);
            if (!TinkerProgression.isArmour(piece) || !TinkerModifierEffects.isTinkersBroken(piece)
                    || "DURALIUM".equals(TinkerTools.materialFromVisibleLore(piece, 'P'))) {
                continue;
            }
            ItemStack removed = piece.copy();
            player.setItemSlot(slot, ItemStack.EMPTY);
            if (player.getInventory().getFreeSlot() >= 0) {
                player.getInventory().add(removed);
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "A piece of armour has broken! It's been placed in your inventory."));
            } else {
                player.spawnAtLocation((ServerLevel) player.level(), removed);
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "A piece of armour has broken! You had no room for it and it has been dropped."));
            }
        }
    }
}

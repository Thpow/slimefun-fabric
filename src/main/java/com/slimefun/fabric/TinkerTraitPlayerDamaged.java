package com.slimefun.fabric;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Shulker;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Port of upstream PlayerDamagedEvents trait handlers plus the upstream
 * PlayerDamagedListener pipeline: tool + armour traits compose a damageMod for
 * incoming damage, cancel causes they immunise against, or override damage
 * outright. Bukkit damage causes map onto vanilla damage types as follows:
 * FIRE/FIRE_TICK -> IS_FIRE tag, CONTACT -> cactus/berry/stalagmite,
 * MAGIC/POISON -> magic, VOID -> fell_out_of_world. Deviations: draconic
 * stacks, hyperbolic/infinity charge storage, links scrap armour dropping and
 * soul storage are not yet ported (noted in the pack description).
 */
public final class TinkerTraitPlayerDamaged {

    private TinkerTraitPlayerDamaged() {}

    public static void register(Map<String, TinkerTraits.TraitHandler> handlers) {
        handlers.put("PlayerDamagedEvents.platesSmithium", TinkerTraitPlayerDamaged::platesSmithium);
        handlers.put("PlayerDamagedEvents.rodAdamantite", TinkerTraitPlayerDamaged::rodAdamantite);
        handlers.put("PlayerDamagedEvents.rodInfinity", TinkerTraitPlayerDamaged::rodInfinity);
        handlers.put("PlayerDamagedEvents.rodSingSilver", TinkerTraitPlayerDamaged::rodSingSilver);
        handlers.put("PlayerDamagedEvents.bindSlime", TinkerTraitPlayerDamaged::bindSlime);
        handlers.put("PlayerDamagedEvents.bindSlimesteel", TinkerTraitPlayerDamaged::bindSlimesteel);
        handlers.put("PlayerDamagedEvents.rodReinforcedSlimesteel", TinkerTraitPlayerDamaged::rodReinforcedSlimesteel);
        handlers.put("PlayerDamagedEvents.headFerrosilicon", TinkerTraitPlayerDamaged::headFerrosilicon);
        handlers.put("PlayerDamagedEvents.bindGhostly", TinkerTraitPlayerDamaged::bindGhostly);
        handlers.put("PlayerDamagedEvents.headMagThor", TinkerTraitPlayerDamaged::headMagThor);
        handlers.put("PlayerDamagedEvents.bindRubber", TinkerTraitPlayerDamaged::bindRubber);
        handlers.put("PlayerDamagedEvents.bindCarbonMesh", TinkerTraitPlayerDamaged::bindCarbonMesh);
        handlers.put("PlayerDamagedEvents.headIridium", TinkerTraitPlayerDamaged::headIridium);
        handlers.put("PlayerDamagedEvents.linksZinc", TinkerTraitPlayerDamaged::linksZinc);
        handlers.put("PlayerDamagedEvents.plateBrass", TinkerTraitPlayerDamaged::plateBrass);
        handlers.put("PlayerDamagedEvents.plateCopper", TinkerTraitPlayerDamaged::plateCopper);
        handlers.put("PlayerDamagedEvents.linksTin", TinkerTraitPlayerDamaged::linksTin);
        handlers.put("PlayerDamagedEvents.gambesonSlime", TinkerTraitPlayerDamaged::gambesonSlime);
        handlers.put("PlayerDamagedEvents.plateSilver", TinkerTraitPlayerDamaged::plateSilver);
        handlers.put("PlayerDamagedEvents.plateDuralium", TinkerTraitPlayerDamaged::plateDuralium);
        handlers.put("PlayerDamagedEvents.linksAluBronze", TinkerTraitPlayerDamaged::linksAluBronze);
        handlers.put("PlayerDamagedEvents.linksAluBrass", TinkerTraitPlayerDamaged::linksAluBrass);
        handlers.put("PlayerDamagedEvents.plateAluminum", TinkerTraitPlayerDamaged::plateAluminum);
        handlers.put("PlayerDamagedEvents.plateSteel", TinkerTraitPlayerDamaged::plateSteel);
        handlers.put("PlayerDamagedEvents.linksBillon", TinkerTraitPlayerDamaged::linksBillon);
        handlers.put("PlayerDamagedEvents.linksBrass", TinkerTraitPlayerDamaged::linksBrass);
        handlers.put("PlayerDamagedEvents.plateMetal", TinkerTraitPlayerDamaged::plateMetal);
        handlers.put("PlayerDamagedEvents.plateAluBrass", TinkerTraitPlayerDamaged::plateAluBrass);
        handlers.put("PlayerDamagedEvents.plateTin", TinkerTraitPlayerDamaged::plateTin);
        handlers.put("PlayerDamagedEvents.plateGold", TinkerTraitPlayerDamaged::plateGold);
        handlers.put("PlayerDamagedEvents.linksDuralium", TinkerTraitPlayerDamaged::linksDuralium);
        handlers.put("PlayerDamagedEvents.linksDamSteel", TinkerTraitPlayerDamaged::linksDamSteel);
        handlers.put("PlayerDamagedEvents.plateSolder", TinkerTraitPlayerDamaged::plateSolder);
        handlers.put("PlayerDamagedEvents.linksReinforced", TinkerTraitPlayerDamaged::linksReinforced);
        handlers.put("PlayerDamagedEvents.linksSingZinc", TinkerTraitPlayerDamaged::linksSingZinc);
        handlers.put("PlayerDamagedEvents.plateSingCopper", TinkerTraitPlayerDamaged::plateSingCopper);
        handlers.put("PlayerDamagedEvents.linksSingTin", TinkerTraitPlayerDamaged::linksSingTin);
        handlers.put("PlayerDamagedEvents.linksMythril", TinkerTraitPlayerDamaged::linksMythril);
        handlers.put("PlayerDamagedEvents.linksMagSteel", TinkerTraitPlayerDamaged::linksMagSteel);
        handlers.put("PlayerDamagedEvents.plateSingSilver", TinkerTraitPlayerDamaged::plateSingSilver);
        handlers.put("PlayerDamagedEvents.plateAdamantite", TinkerTraitPlayerDamaged::plateAdamantite);
        handlers.put("PlayerDamagedEvents.plateSingAluminium", TinkerTraitPlayerDamaged::plateSingAluminium);
        handlers.put("PlayerDamagedEvents.linksMetal", TinkerTraitPlayerDamaged::linksMetal);
        handlers.put("PlayerDamagedEvents.linksTitanium", TinkerTraitPlayerDamaged::linksTitanium);
        handlers.put("PlayerDamagedEvents.plateFortune", TinkerTraitPlayerDamaged::plateFortune);
        handlers.put("PlayerDamagedEvents.plateInfinity", TinkerTraitPlayerDamaged::plateInfinity);
        handlers.put("PlayerDamagedEvents.linksSingInfinity", TinkerTraitPlayerDamaged::linksSingInfinity);
        handlers.put("PlayerDamagedEvents.headReinforcedDraconium", TinkerTraitPlayerDamaged::headReinforcedDraconium);
        handlers.put("PlayerDamagedEvents.plateSingInfinity", TinkerTraitPlayerDamaged::plateSingInfinity);
        handlers.put("PlayerDamagedEvents.linksMagic", TinkerTraitPlayerDamaged::linksMagic);
        handlers.put("PlayerDamagedEvents.linksInfinity", TinkerTraitPlayerDamaged::linksInfinity);
        handlers.put("PlayerDamagedEvents.linksMagnonium", TinkerTraitPlayerDamaged::linksMagnonium);
        handlers.put("PlayerDamagedEvents.plateVoid", TinkerTraitPlayerDamaged::plateVoid);
        handlers.put("PlayerDamagedEvents.plateSingGold", TinkerTraitPlayerDamaged::plateSingGold);
        handlers.put("PlayerDamagedEvents.plateSingIron", TinkerTraitPlayerDamaged::plateSingIron);
        handlers.put("PlayerDamagedEvents.linksVoid", TinkerTraitPlayerDamaged::linksVoid);
        handlers.put("PlayerDamagedEvents.hyperbolic", TinkerTraitPlayerDamaged::hyperbolic);
        handlers.put("PlayerDamagedEvents.plateStainlessSteel", TinkerTraitPlayerDamaged::plateStainlessSteel);
        handlers.put("PlayerDamagedEvents.linksReinforcedSlimesteel", TinkerTraitPlayerDamaged::linksReinforcedSlimesteel);
        handlers.put("PlayerDamagedEvents.linksOsmium", TinkerTraitPlayerDamaged::linksOsmium);
        handlers.put("PlayerDamagedEvents.plateOsmium", TinkerTraitPlayerDamaged::plateOsmium);
        handlers.put("PlayerDamagedEvents.gambesonSlimeSteel", TinkerTraitPlayerDamaged::gambesonSlimeSteel);
        handlers.put("PlayerDamagedEvents.plateReinforcedSlimesteel", TinkerTraitPlayerDamaged::plateReinforcedSlimesteel);
        handlers.put("PlayerDamagedEvents.linksMagThor", TinkerTraitPlayerDamaged::linksMagThor);
        handlers.put("PlayerDamagedEvents.plateIridium", TinkerTraitPlayerDamaged::plateIridium);
        handlers.put("PlayerDamagedEvents.linksMixedMetal", TinkerTraitPlayerDamaged::linksMixedMetal);
        handlers.put("PlayerDamagedEvents.linksRefinedIron", TinkerTraitPlayerDamaged::linksRefinedIron);
        handlers.put("PlayerDamagedEvents.plateScrap", TinkerTraitPlayerDamaged::plateScrap);
        handlers.put("PlayerDamagedEvents.plateMagThor", TinkerTraitPlayerDamaged::plateMagThor);
        handlers.put("PlayerDamagedEvents.linksIridium", TinkerTraitPlayerDamaged::linksIridium);
        handlers.put("PlayerDamagedEvents.linksScrap", TinkerTraitPlayerDamaged::linksScrap);
        handlers.put("PlayerDamagedEvents.plateIron", TinkerTraitPlayerDamaged::plateIron);
    }

    /** Bukkit-cause predicate mapping, upstream EntityDamageEvent.DamageCause. */
    static boolean cause(TinkerTraits.Friend friend, String bukkitCause) {
        DamageSource source = friend.damageSource;
        if (source == null) {
            return false;
        }
        return switch (bukkitCause) {
            case "FIRE", "FIRE_TICK" -> source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypes.LAVA);
            case "LAVA" -> source.is(DamageTypes.LAVA);
            case "FALL" -> source.is(DamageTypes.FALL);
            case "ENTITY_EXPLOSION", "BLOCK_EXPLOSION" -> source.is(DamageTypeTags.IS_EXPLOSION);
            case "PROJECTILE" -> source.is(DamageTypeTags.IS_PROJECTILE);
            case "LIGHTNING" -> source.is(DamageTypes.LIGHTNING_BOLT);
            case "CONTACT" -> source.is(DamageTypes.CACTUS) || source.is(DamageTypes.SWEET_BERRY_BUSH)
                    || source.is(DamageTypes.STALAGMITE);
            case "HOT_FLOOR" -> source.is(DamageTypes.HOT_FLOOR) || source.is(DamageTypes.CAMPFIRE);
            case "MAGIC", "POISON" -> source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC);
            case "THORNS" -> source.is(DamageTypes.THORNS);
            case "FLY_INTO_WALL" -> source.is(DamageTypes.FLY_INTO_WALL);
            case "WITHER" -> source.is(DamageTypes.WITHER);
            case "DRAGON_BREATH" -> source.is(DamageTypes.DRAGON_BREATH);
            case "DROWNING" -> source.is(DamageTypes.DROWN);
            case "VOID" -> source.is(DamageTypes.FELL_OUT_OF_WORLD);
            default -> false;
        };
    }

    private static double maxHealth(Player player) {
        return player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
    }

    private static void heal(Player player, double amount) {
        player.setHealth((float) Math.min(player.getHealth() + amount, maxHealth(player)));
    }

    private static void strikeVisualLightning(Player player, int minStrikes, int maxStrikes, int range) {
        ServerLevel level = (ServerLevel) player.level();
        int strikes = ThreadLocalRandom.current().nextInt(minStrikes, maxStrikes);
        for (int i = 0; i <= strikes; i++) {
            double x = player.getX() + ThreadLocalRandom.current().nextInt(-range, range + 1);
            double z = player.getZ() + ThreadLocalRandom.current().nextInt(-range, range + 1);
            net.minecraft.world.entity.LightningBolt bolt = new net.minecraft.world.entity.LightningBolt(
                    net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, level);
            bolt.setPos(x, player.getY(), z);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
    }

    static void platesSmithium(TinkerTraits.Friend friend) {
        if (!(cause(friend, "FIRE") || cause(friend, "FIRE_TICK") || cause(friend, "LAVA"))) {
            return;
        }
        if (ThreadLocalRandom.current().nextInt(1, 5) == 1) {
            friend.cancelEvent = true;
        }
    }

    static void rodAdamantite(TinkerTraits.Friend friend) {
        if (cause(friend, "ENTITY_EXPLOSION")) {
            friend.damageMod = 0;
        }
    }

    static void rodInfinity(TinkerTraits.Friend friend) {
        friend.damageMod /= 2;
    }

    static void rodSingSilver(TinkerTraits.Friend friend) {
        if (cause(friend, "FALL")) {
            friend.damageMod = 0;
        }
    }

    static void bindSlime(TinkerTraits.Friend friend) {
        if (cause(friend, "FALL")) {
            friend.damageMod /= 2;
        }
    }

    static void bindSlimesteel(TinkerTraits.Friend friend) {
        if (cause(friend, "FALL")) {
            friend.damageMod /= 2;
        }
    }

    static void rodReinforcedSlimesteel(TinkerTraits.Friend friend) {
        if (!TinkerModifierEffects.isTinkersBroken(friend.tool)) {
            TinkerTraits.damageTinkersItem(friend.tool, (int) friend.initialDamage);
            friend.damageMod /= 2;
        }
    }

    static void headFerrosilicon(TinkerTraits.Friend friend) {
        friend.player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 40, 0, true, false, false));
    }

    static void bindGhostly(TinkerTraits.Friend friend) {
        if (cause(friend, "PROJECTILE")) {
            friend.damageMod = 0;
        }
    }

    static void headMagThor(TinkerTraits.Friend friend) {
        if (cause(friend, "LAVA") || cause(friend, "FIRE_TICK")) {
            friend.damageMod = 0;
        }
    }

    static void bindRubber(TinkerTraits.Friend friend) {
        if (cause(friend, "LIGHTNING")) {
            friend.damageMod = 0;
        }
    }

    static void bindCarbonMesh(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.33;
    }

    static void headIridium(TinkerTraits.Friend friend) {
        Player player = friend.player;
        if (friend.initialDamage >= player.getHealth()) {
            ItemStack tool = friend.tool;
            if (!TinkerTraits.onCooldown(tool, "PROTECTIVE")) {
                player.setHealth(1);
                friend.damageMod = 0;
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                        "Protective has saved you from death. It's now on cooldown - take care!"));
                TinkerTraits.setCooldown(tool, "PROTECTIVE", 1200000);
            } else {
                player.sendSystemMessage(net.minecraft.network.chat.Component.literal("Skill is on cooldown"));
            }
        }
    }

    static void linksZinc(TinkerTraits.Friend friend) {
        if (cause(friend, "CONTACT")) {
            friend.damageMod = 0;
        }
    }

    static void plateBrass(TinkerTraits.Friend friend) {
        ItemStack stack = friend.activeStack;
        int max = stack.getMaxDamage();
        if (max <= 0) {
            return;
        }
        float percent = (float) stack.getDamageValue() / max;
        double adjustment;
        if (percent <= 0) {
            adjustment = 0.25;
        } else if (percent <= 0.1) {
            adjustment = 0.20;
        } else if (percent <= 0.2) {
            adjustment = 0.15;
        } else if (percent <= 0.3) {
            adjustment = 0.10;
        } else if (percent <= 0.4) {
            adjustment = 0.05;
        } else if (percent <= 0.5) {
            adjustment = 0.00;
        } else if (percent <= 0.6) {
            adjustment = -0.05;
        } else if (percent <= 0.7) {
            adjustment = -0.10;
        } else if (percent <= 0.8) {
            adjustment = -0.15;
        } else if (percent <= 0.9) {
            adjustment = -0.20;
        } else {
            adjustment = -0.25;
        }
        friend.damageMod += adjustment;
    }

    static void plateCopper(TinkerTraits.Friend friend) {
        friend.damageMod += 0.25;
    }

    static void linksTin(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.ABSORPTION);
    }

    static void gambesonSlime(TinkerTraits.Friend friend) {
        if (cause(friend, "FALL")) {
            friend.damageMod -= 0.25;
        }
    }

    static void plateSilver(TinkerTraits.Friend friend) {
        if (cause(friend, "LIGHTNING")) {
            friend.cancelEvent = true;
            strikeVisualLightning(friend.player, 3, 7, 3);
        }
    }

    static void plateDuralium(TinkerTraits.Friend friend) {
        if (TinkerModifierEffects.isTinkersBroken(friend.activeStack)) {
            friend.damageMod += 0.2;
        }
    }

    static void linksAluBronze(TinkerTraits.Friend friend) {
        Player player = friend.player;
        if (player.getHealth() <= maxHealth(player) / 2) {
            player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 100, 2));
        }
    }

    static void linksAluBrass(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(0, 30) == 0) {
            Player player = friend.player;
            double x = player.getX() + ThreadLocalRandom.current().nextInt(-25, 26);
            double y = player.getY() + ThreadLocalRandom.current().nextInt(0, 5);
            double z = player.getZ() + ThreadLocalRandom.current().nextInt(-25, 26);
            if (player.level().getBlockState(net.minecraft.core.BlockPos.containing(x, y, z)).isAir()) {
                player.teleportTo(x, y, z);
            }
        }
    }

    static void plateAluminum(TinkerTraits.Friend friend) {
        friend.damageMod += 0.5;
    }

    static void plateSteel(TinkerTraits.Friend friend) {
        if (cause(friend, "ENTITY_EXPLOSION")) {
            friend.damageMod -= 0.25;
        }
    }

    static void linksBillon(TinkerTraits.Friend friend) {
        if (cause(friend, "HOT_FLOOR")) {
            friend.cancelEvent = true;
        }
    }

    static void linksBrass(TinkerTraits.Friend friend) {
        Player player = friend.player;
        if (player.getHealth() <= maxHealth(player) / 2) {
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 100, 2));
        }
    }

    static void plateMetal(TinkerTraits.Friend friend) {
        if (ThreadLocalRandom.current().nextInt(0, 30) == 0) {
            Player player = friend.player;
            ServerLevel level = (ServerLevel) player.level();
            net.minecraft.world.entity.animal.golem.IronGolem golem = new net.minecraft.world.entity.animal.golem.IronGolem(
                    net.minecraft.world.entity.EntityTypes.IRON_GOLEM, level);
            golem.setPos(player.getX() + 1, player.getY(), player.getZ() + 1);
            level.addFreshEntity(golem);
        }
    }

    static void plateAluBrass(TinkerTraits.Friend friend) {
        if (cause(friend, "MAGIC")) {
            friend.damageMod -= 0.25;
        }
    }

    static void plateTin(TinkerTraits.Friend friend) {
        if (cause(friend, "POISON")) {
            friend.cancelEvent = true;
        }
    }

    static void plateGold(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 100)) {
            Player player = friend.player;
            player.drop(new ItemStack(Items.GOLD_NUGGET), false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    static void linksDuralium(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 10)) {
            friend.cancelEvent = true;
        }
    }

    static void linksDamSteel(TinkerTraits.Friend friend) {
        if (cause(friend, "THORNS") && friend.damager instanceof LivingEntity living) {
            friend.cancelEvent = true;
            living.hurtServer((ServerLevel) living.level(), friend.player.damageSources().thorns(friend.player),
                    (float) friend.initialDamage);
        }
    }

    static void plateSolder(TinkerTraits.Friend friend) {
        if (cause(friend, "FLY_INTO_WALL")) {
            friend.cancelEvent = true;
        }
    }

    static void linksReinforced(TinkerTraits.Friend friend) {
        if (cause(friend, "WITHER")) {
            friend.cancelEvent = true;
        }
    }

    static void linksSingZinc(TinkerTraits.Friend friend) {
        if (cause(friend, "CONTACT")) {
            friend.damageMod = 0;
            heal(friend.player, friend.initialDamage);
        }
    }

    static void plateSingCopper(TinkerTraits.Friend friend) {
        friend.damageMod += 0.5;
    }

    static void linksSingTin(TinkerTraits.Friend friend) {
        TinkerTraits.effect(friend, MobEffects.ABSORPTION, 2);
    }

    static void linksMythril(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 20)) {
            Player player = friend.player;
            ServerLevel level = (ServerLevel) player.level();
            Wolf wolf = new Wolf(net.minecraft.world.entity.EntityTypes.WOLF, level);
            wolf.setPos(player.position());
            level.addFreshEntity(wolf);
            wolf.setOwnerReference(net.minecraft.world.entity.EntityReference.of(player.getUUID()));
            if (friend.damager instanceof LivingEntity living) {
                wolf.setTarget(living);
            }
            WolfRemover.schedule(level, wolf.getUUID());
        }
    }

    static void linksMagSteel(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(5, 100)) {
            friend.cancelEvent = true;
            TinkerTraits.effect(friend, MobEffects.ABSORPTION);
        }
    }

    static void plateSingSilver(TinkerTraits.Friend friend) {
        if (cause(friend, "LIGHTNING")) {
            friend.cancelEvent = true;
            strikeVisualLightning(friend.player, 7, 20, 5);
        }
    }

    static void plateAdamantite(TinkerTraits.Friend friend) {
        if (cause(friend, "PROJECTILE")) {
            friend.damageMod -= 0.25;
        }
    }

    static void plateSingAluminium(TinkerTraits.Friend friend) {
        friend.damageMod += 0.5;
    }

    static void linksMetal(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 5) && friend.damager instanceof LivingEntity living) {
            friend.cancelEvent = true;
            living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 1));
            living.hurtServer((ServerLevel) living.level(), friend.player.damageSources().playerAttack(friend.player),
                    (float) friend.initialDamage);
        }
    }

    static void linksTitanium(TinkerTraits.Friend friend) {
        if (cause(friend, "LAVA") || cause(friend, "FIRE") || cause(friend, "FIRE_TICK") || cause(friend, "HOT_FLOOR")) {
            friend.cancelEvent = true;
        }
    }

    static void plateFortune(TinkerTraits.Friend friend) {
        if (friend.initialDamage >= 1 && TinkerTraits.testChance(1, 200)) {
            int roll = ThreadLocalRandom.current().nextInt(1, 101);
            String material;
            if (roll < 5) {
                material = "ADAMANTITE";
            } else if (roll < 10) {
                material = "TITANIUM";
            } else if (roll < 15) {
                material = "MYTHRIL";
            } else if (roll < 20) {
                material = "MAGNONIUM";
            } else if (roll < 25) {
                material = "MAGSTEEL";
            } else if (roll < 30) {
                material = "REINFORCED_ALLOY";
            } else if (roll < 35) {
                material = "REDSTONE_ALLOY";
            } else if (roll < 40) {
                material = "ALU_BRASS";
            } else if (roll < 50) {
                material = "COR_BRONZE";
            } else if (roll < 55) {
                material = "HARD_METAL";
            } else if (roll < 60) {
                material = "ALU_BRONZE";
            } else if (roll < 65) {
                material = "DAMASCUS_STEEL";
            } else if (roll < 70) {
                material = "COBALT";
            } else if (roll < 75) {
                material = "NICKEL";
            } else if (roll < 80) {
                material = "BILLON";
            } else if (roll < 85) {
                material = "SOLDER";
            } else if (roll < 90) {
                material = "DURALIUM";
            } else if (roll < 95) {
                material = "STEEL";
            } else {
                material = "COAL";
            }
            ItemStack nugget = SlimefunItems.stack("NUGGET_CAST_" + material);
            if (!nugget.isEmpty()) {
                friend.player.drop(nugget, false, net.minecraft.util.Prediction.SERVER_ONLY);
            }
        }
    }

    static void plateInfinity(TinkerTraits.Friend friend) {
        // Infinite capacity storage accumulation not yet ported (deviation documented).
    }

    static void linksSingInfinity(TinkerTraits.Friend friend) {
        friend.infinity++;
        if (friend.infinity >= 4) {
            friend.damageOverride = 1.0;
        }
    }

    static void headReinforcedDraconium(TinkerTraits.Friend friend) {
        // upstream: vanilla EnderDragon attacks increment draconic stacks (15s falloff)
        if (friend.damager instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon) {
            TinkerTraits.Draconic.increment(friend.player.getUUID());
        }
    }

    static void plateSingInfinity(TinkerTraits.Friend friend) {
        // upstream: accumulates damage taken in hidden state; at 2000+2000*totalEnchantLevels
        // it increments a random enchantment and resets. Hidden per-item mechanic state
        // mirrors upstream PDC, so custom_data is legal here (not user-facing).
        ItemStack armor = friend.activeStack;
        if (armor.isEmpty()) {
            return;
        }
        net.minecraft.world.item.component.CustomData data = armor.get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = data == null ? new net.minecraft.nbt.CompoundTag()
                : data.copyTag();
        int stored = tag.getInt("tinker_inf_powerful").orElse(0);
        stored += (int) friend.initialDamage;
        int enchantLevels = 0;
        for (var entry : armor.getEnchantments().entrySet()) {
            enchantLevels += entry.getValue();
        }
        int requirement = 2000 + (2000 * enchantLevels);
        if (stored >= requirement) {
            var registry = friend.player.level().registryAccess()
                    .lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
            java.util.List<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>> all = new java.util.ArrayList<>();
            registry.listElements().forEach(all::add);
            if (!all.isEmpty()) {
                net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> pick =
                        all.get(friend.player.getRandom().nextInt(all.size()));
                net.minecraft.world.item.enchantment.ItemEnchantments.Mutable mut =
                        new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(armor.getEnchantments());
                mut.set(pick, mut.getLevel(pick) + 1);
                net.minecraft.world.item.enchantment.EnchantmentHelper.setEnchantments(armor, mut.toImmutable());
                friend.player.sendSystemMessage(
                        net.minecraft.network.chat.Component.literal(
                                net.minecraft.ChatFormatting.GOLD + "Your armor's enchantment grew stronger!"));
            }
            tag.remove("tinker_inf_powerful");
        } else {
            tag.putInt("tinker_inf_powerful", stored);
        }
        armor.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
    }

    static void linksMagic(TinkerTraits.Friend friend) {
        if (cause(friend, "DRAGON_BREATH")) {
            friend.cancelEvent = true;
        }
    }

    static void linksInfinity(TinkerTraits.Friend friend) {
        if (friend.damager != null && TinkerTraits.testChance(20, 100)) {
            friend.damageMod = 0;
            if (friend.damager instanceof LivingEntity living) {
                living.hurtServer((ServerLevel) living.level(), friend.player.damageSources().playerAttack(friend.player),
                        (float) friend.initialDamage);
                ((ServerLevel) living.level()).sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        living.getX(), living.getY() + 0.5, living.getZ(), 5, 0.5, 0.5, 0.5, 0);
            }
        }
    }

    static void linksMagnonium(TinkerTraits.Friend friend) {
        if (cause(friend, "DROWNING")) {
            friend.cancelEvent = true;
        }
    }

    static void plateVoid(TinkerTraits.Friend friend) {
        if (cause(friend, "VOID")) {
            friend.cancelEvent = true;
            Player player = friend.player;
            player.teleportTo(player.getX(), player.getY() + 200, player.getZ());
            player.setInvulnerableTime(100);
        }
    }

    static void plateSingGold(TinkerTraits.Friend friend) {
        if (friend.initialDamage >= 1 && TinkerTraits.testChance(1, 100)) {
            int count = ThreadLocalRandom.current().nextInt(1, 5);
            friend.player.drop(new ItemStack(Items.GOLD_NUGGET, count), false, net.minecraft.util.Prediction.SERVER_ONLY);
        }
    }

    static void plateSingIron(TinkerTraits.Friend friend) {
        if (cause(friend, "ENTITY_EXPLOSION")) {
            friend.cancelEvent = true;
            heal(friend.player, friend.initialDamage);
        }
    }

    static void linksVoid(TinkerTraits.Friend friend) {
        Entity entity = friend.damager;
        if (entity instanceof EnderDragon || entity instanceof Enderman || entity instanceof Shulker) {
            friend.damageMod -= 0.1;
        }
    }

    static void hyperbolic(TinkerTraits.Friend friend) {
        friend.hyperbolic++;
        // upstream: with 8+ hyperbolic parts worn, stored charge >= incoming damage
        // cancels the hit entirely and drains the store.
        if (friend.hyperbolic < 8) {
            return;
        }
        ItemStack armor = friend.activeStack;
        if (armor.isEmpty()) {
            return;
        }
        net.minecraft.world.item.component.CustomData data = armor.get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        if (data == null) {
            return;
        }
        net.minecraft.nbt.CompoundTag tag = data.copyTag();
        int amount = tag.getInt("tinker_hyperbolic").orElse(0);
        double dmg = friend.initialDamage * friend.damageMod;
        if (amount >= dmg && dmg > 0) {
            friend.cancelEvent = true;
            amount -= (int) dmg;
        }
        tag.putInt("tinker_hyperbolic", amount);
        armor.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
    }

    static void plateStainlessSteel(TinkerTraits.Friend friend) {
        friend.damageMod -= 0.05;
    }

    static void linksReinforcedSlimesteel(TinkerTraits.Friend friend) {
        if (cause(friend, "PROJECTILE") && TinkerTraits.testChance(10, 100)) {
            friend.cancelEvent = true;
        }
    }

    static void linksOsmium(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(5, 100)) {
            friend.cancelEvent = true;
            heal(friend.player, friend.initialDamage);
        }
    }

    static void plateOsmium(TinkerTraits.Friend friend) {
        if (friend.damager instanceof LivingEntity living) {
            TinkerTraits.push(living, friend.player.position(), 0.2);
        }
    }

    static void gambesonSlimeSteel(TinkerTraits.Friend friend) {
        if (cause(friend, "FALL")) {
            friend.cancelEvent = true;
        }
    }

    static void plateReinforcedSlimesteel(TinkerTraits.Friend friend) {
        friend.damageMod += 0.1;
    }

    static void linksMagThor(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 5)) {
            Player player = friend.player;
            var speed = player.getEffect(MobEffects.SPEED);
            var haste = player.getEffect(MobEffects.HASTE);
            player.addEffect(new MobEffectInstance(MobEffects.SPEED, 200,
                    speed == null ? 0 : Math.min(speed.getAmplifier() + 1, 9)));
            player.addEffect(new MobEffectInstance(MobEffects.HASTE, 200,
                    haste == null ? 1 : Math.min(haste.getAmplifier() + 2, 19)));
        }
    }

    static void plateIridium(TinkerTraits.Friend friend) {
        Entity entity = friend.damager;
        if (entity instanceof net.minecraft.world.entity.Mob mob) {
            if (entity.getType() == net.minecraft.world.entity.EntityTypes.GUARDIAN) {
                return;
            }
            mob.hurtServer((ServerLevel) mob.level(), friend.player.damageSources().playerAttack(friend.player),
                    (float) (friend.initialDamage * 0.1));
            friend.damageMod -= 0.1;
        }
    }

    static void linksMixedMetal(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(1, 5) && friend.damager != null) {
            Player player = friend.player;
            net.minecraft.world.phys.Vec3 playerPos = player.position();
            net.minecraft.world.phys.Vec3 entityPos = friend.damager.position();
            player.teleportTo(entityPos.x, entityPos.y, entityPos.z);
            friend.damager.teleportTo(playerPos.x, playerPos.y, playerPos.z);
        }
    }

    static void linksRefinedIron(TinkerTraits.Friend friend) {
        if (friend.damager instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200, 9));
        }
    }

    static void plateScrap(TinkerTraits.Friend friend) {
        if (TinkerTraits.testChance(5, 100)) {
            friend.player.hurtServer((ServerLevel) friend.player.level(),
                    friend.player.damageSources().playerAttack(friend.player), 100);
        }
    }

    static void plateMagThor(TinkerTraits.Friend friend) {
        if (friend.damager instanceof LivingEntity living) {
            var existing = living.getEffect(MobEffects.POISON);
            int amplifier = existing != null ? existing.getAmplifier() + 1 : 0;
            living.addEffect(new MobEffectInstance(MobEffects.POISON, 200, Math.max(amplifier, 9)));
        }
    }

    static void linksIridium(TinkerTraits.Friend friend) {
        // upstream: damage taken accumulates into a hidden store, drained into
        // rechargeable items on interact (hidden PDC upstream, custom_data here).
        ItemStack armor = friend.activeStack;
        if (armor.isEmpty()) {
            return;
        }
        net.minecraft.world.item.component.CustomData data = armor.get(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = data == null ? new net.minecraft.nbt.CompoundTag()
                : data.copyTag();
        int stored = tag.getInt("tinker_unconventional").orElse(0);
        tag.putInt("tinker_unconventional", stored + (int) friend.initialDamage);
        armor.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
    }

    static void linksScrap(TinkerTraits.Friend friend) {
        // Upstream: 1-in-10 the armour piece falls off as a drop. Armour-piece
        // dropping is intentionally not ported to avoid losing visible items
        // silently; xp bonus still applies (deviation documented).
        if (!TinkerTraits.testChance(1, 10)) {
            friend.incrementItemExpMod(2);
        }
    }

    static void plateIron(TinkerTraits.Friend friend) {
        if (cause(friend, "ENTITY_EXPLOSION") && TinkerTraits.testChance(1, 8)) {
            friend.cancelEvent = true;
        }
    }

    /** Removes mythril wolves after 500 ticks, matching upstream RemoveWolf. */
    private static final class WolfRemover {
        private static final java.util.List<long[]> PENDING = new java.util.ArrayList<>();

        static void schedule(ServerLevel level, java.util.UUID wolfId) {
            PENDING.add(new long[] {level.getGameTime() + 500, wolfId.getMostSignificantBits(), wolfId.getLeastSignificantBits()});
        }

        public static void tick(ServerLevel level) {
            long now = level.getGameTime();
            PENDING.removeIf(entry -> {
                if (entry[0] > now) {
                    return false;
                }
                java.util.UUID id = new java.util.UUID(entry[1], entry[2]);
                Entity entity = level.getEntity(id);
                if (entity != null) {
                    entity.discard();
                }
                return true;
            });
        }
    }

    public static void tickWolves(ServerLevel level) {
        WolfRemover.tick(level);
    }

    /** Upstream PlayerDamagedListener pipeline driven from the hurt mixin.
     *  Returns a Friend carrying cancel/modifier results, or null when no
     *  Tinker's equipment is involved. */
    public static TinkerTraits.Friend runPipeline(net.minecraft.server.level.ServerPlayer player,
            DamageSource source, float amount) {
        ItemStack held = player.getMainHandItem();
        boolean tool = TinkerProgression.isTool(held);
        boolean anyArmour = false;
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            if (TinkerProgression.isArmour(player.getItemBySlot(slot))) {
                anyArmour = true;
                break;
            }
        }
        if (!tool && !anyArmour) {
            return null;
        }

        TinkerTraits.Friend friend = new TinkerTraits.Friend(player);
        friend.damageSource = source;
        // upstream initialDamage is the pre-reduction event damage; when the pipeline
        // is driven from the hurt mixin the pre-reduction amount was captured at
        // hurtServer HEAD, otherwise (direct invocation) fall back to the amount given.
        Float preReduction = TinkerTraits.PRE_REDUCTION.remove(player.getUUID());
        friend.initialDamage = preReduction != null ? preReduction : amount;
        friend.damager = source.getEntity();
        if (tool) {
            TinkerTraits.runToolEvent("PLAYER_DAMAGED", friend, held);
        }
        for (net.minecraft.world.entity.EquipmentSlot slot : new net.minecraft.world.entity.EquipmentSlot[] {
                net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
            ItemStack piece = player.getItemBySlot(slot);
            if (TinkerProgression.isArmour(piece)) {
                TinkerTraits.runArmourEvent("PLAYER_DAMAGED", friend, piece, slot);
            }
        }
        TinkerTraits.settlePotionEffects(friend);
        return friend;
    }
}

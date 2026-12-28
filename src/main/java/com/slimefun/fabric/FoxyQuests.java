package com.slimefun.fabric;

import java.util.ArrayDeque;
import java.util.List;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;

final class FoxyQuests {
    private static final List<String> MOBS = List.of("bat", "bee", "blaze", "cat", "chicken", "cave_spider",
            "cod", "cow", "creeper", "dolphin", "donkey", "drowned", "enderman", "ghast", "guardian", "hoglin",
            "husk", "horse", "iron_golem", "llama", "magma_cube", "mooshroom", "ocelot", "panda", "parrot",
            "phantom", "pig", "piglin", "piglin_brute", "pillager", "polar_bear", "pufferfish", "rabbit",
            "salmon", "sheep", "silverfish", "skeleton", "slime", "snow_golem", "spider", "squid", "stray",
            "strider", "turtle", "tropical_fish", "witch", "wither_skeleton", "wolf", "zoglin", "zombie",
            "zombified_piglin", "fox");
    private enum Sword {
        CURSED("CURSED_SWORD", "CURSED_SHARD", "The Cursed Sword", ChatFormatting.RED,
                List.of("I would love to kill a {entity}, so tasty!", "Give me a {entity}, now!",
                        "Surely you can help me slay a {entity}.", "I want blood....  {entity} blood.",
                        "I need a {entity} liver.", "I've heard that {entity} blood is tasty...",
                        "{entity} heart, hmmm...", "I would slay God himself for some {entity} flesh.",
                        "I could be devouring a {entity} whole day.",
                        "I've been waiting for too long. Too long or a day to kill a {entity}.",
                        "{entity}'s blood shall be spilled", "My curse shall devour {entity}'s soul")),
        CELESTIAL("CELESTIAL_SWORD", "CELESTIAL_SHARD", "The Celestial Sword", ChatFormatting.YELLOW,
                List.of("I love all beings... except {entity}, I hate those.",
                        "All life must be in balance, what's why I need to kill a {entity}.",
                        "I am celestial, but I am also a sword. Now get me a {entity}.",
                        "I'm sorry, but please get me some {entity}. No questions.",
                        "Celestial sword requires a celestial sacrifice. A {entity}.",
                        "My next victim should be {entity}, just as God intended.",
                        "And the next in line is ... {entity}!", "The God wants a {entity} dead.",
                        "For God and honour, go slay a {entity}.", "Go, get that {entity}! For justice!",
                        "The stars have aligned. I can clearly see the {entity} that shall die by my blade"));

        final String item;
        final String shard;
        final String label;
        final ChatFormatting color;
        final List<String> lines;

        Sword(String item, String shard, String label, ChatFormatting color, List<String> lines) {
            this.item = item;
            this.shard = shard;
            this.label = label;
            this.color = color;
            this.lines = lines;
        }
    }

    private record Pending(int due, ServerPlayer player, Sword sword, ItemEntity shard) {}
    private static final ArrayDeque<Pending> PENDING = new ArrayDeque<>();

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> {
            dispatcher.register(Commands.literal("quest")
                    .requires(source -> Addons.isEnabled("foxymachines"))
                    .executes(context -> {
                        var player = context.getSource().getPlayerOrException();
                        var sword = heldSword(player);
                        if (sword == null) {
                            player.sendSystemMessage(Component.literal(
                                    "You need to be holding the Cursed Sword or the Celestial Sword to view your quest."));
                            return 0;
                        }
                        announce(player, sword);
                        return 1;
                    }));
            dispatcher.register(Commands.literal("foxy")
                    .requires(source -> Addons.isEnabled("foxymachines"))
                    .then(Commands.literal("quest").executes(context -> {
                        var player = context.getSource().getPlayerOrException();
                        var sword = heldSword(player);
                        if (sword == null) {
                            player.sendSystemMessage(Component.literal(
                                    "You need to be holding the Cursed Sword or the Celestial Sword to view your quest."));
                            return 0;
                        }
                        announce(player, sword);
                        return 1;
                    })));
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> onDeath(entity));
        ServerEntityEvents.ENTITY_LOAD.register(FoxyQuests::onLoad);
        ServerTickEvents.END_SERVER_TICK.register(FoxyQuests::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    private static Sword heldSword(ServerPlayer player) {
        String id = SlimefunItems.idOf(player.getMainHandItem());
        for (var sword : Sword.values()) {
            if (sword.item.equals(id) && FoxyMachinesMechanics.enabled(player, id)) return sword;
        }
        return null;
    }

    private static SlimefunStorage storage(ServerPlayer player) {
        return SlimefunStorage.get(player.level().getServer());
    }

    private static String next(ServerPlayer player) {
        String target = MOBS.get(player.getRandom().nextInt(MOBS.size()));
        storage(player).setFoxyQuest(player.getUUID(), target);
        return target;
    }

    private static void announce(ServerPlayer player, Sword sword) {
        String target = storage(player).foxyQuest(player.getUUID());
        if (!MOBS.contains(target)) target = next(player);
        var name = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace(target)).getDescription();
        var line = sword.lines.get(player.getRandom().nextInt(sword.lines.size())).split("\\{entity}", 2);
        player.sendSystemMessage(Component.literal(line[0]).append(name).append(line[1]).withStyle(sword.color));
    }

    private static void onDeath(LivingEntity entity) {
        if (!Addons.isEnabled("foxymachines") || !(entity.getKillCredit() instanceof ServerPlayer player)) return;
        var key = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        if (!"minecraft".equals(key.getNamespace()) || !key.getPath().equals(storage(player).foxyQuest(player.getUUID()))) return;
        next(player);
        Sword sword = heldSword(player);
        if (sword == null) return;
        player.getInventory().add(SlimefunItems.stack(sword.shard));
        player.sendSystemMessage(Component.literal(sword.label + " is pleased.").withStyle(sword.color));
        PENDING.add(new Pending(player.level().getServer().getTickCount() + 20, player, sword, null));
    }

    private static void onLoad(net.minecraft.world.entity.Entity entity, ServerLevel level) {
        if (!Addons.isEnabled("foxymachines") || !(entity instanceof ItemEntity item)
                || item.getAge() != 0 || !(item.getOwner() instanceof ServerPlayer player)) return;
        String id = SlimefunItems.idOf(item.getItem());
        for (var sword : Sword.values()) {
            if (sword.shard.equals(id)) PENDING.add(new Pending(level.getServer().getTickCount() + 20, player, sword, item));
        }
    }

    private static void tick(MinecraftServer server) {
        if (!Addons.isEnabled("foxymachines")) {
            PENDING.clear();
            return;
        }
        int now = server.getTickCount();
        while (!PENDING.isEmpty() && PENDING.getFirst().due() <= now) {
            var action = PENDING.remove();
            if (action.player().isRemoved()) continue;
            if (action.shard() == null) announce(action.player(), action.sword());
            else reset(action.player(), action.sword(), action.shard());
        }
        if (now < 240 || now % 10 != 0 || server.overworld().getRandom().nextInt(120) != 66) return;
        for (var player : server.getPlayerList().getPlayers()) {
            for (var sword : Sword.values()) {
                if (FoxyMachinesMechanics.enabled(player, sword.item)
                        && player.getInventory().contains(stack -> sword.item.equals(SlimefunItems.idOf(stack)))) {
                    announce(player, sword);
                    break;
                }
            }
        }
    }

    private static void reset(ServerPlayer player, Sword sword, ItemEntity shard) {
        if (!shard.isAlive() || !sword.shard.equals(SlimefunItems.idOf(shard.getItem()))) return;
        if (storage(player).foxyQuest(player.getUUID()).isEmpty()) {
            player.sendSystemMessage(Component.literal("You should check your quest with /quest first!").withStyle(sword.color));
            return;
        }
        if (!(shard.level() instanceof ServerLevel level) || FoxyAltar.findAltar(shard.blockPosition(), level) == null) return;
        storage(player).setFoxyQuest(player.getUUID(), "");
        player.sendSystemMessage(Component.literal("Reset active quest!").withStyle(sword.color));
        FoxyAltar.particles(level, shard.position());
        if (shard.getItem().getCount() == 1) shard.discard();
        else shard.setItem(shard.getItem().copyWithCount(shard.getItem().getCount() - 1));
    }
}

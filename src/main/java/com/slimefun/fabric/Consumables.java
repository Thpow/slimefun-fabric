package com.slimefun.fabric;

import com.google.gson.JsonObject;
import com.slimefun.fabric.item.Backpacks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Consumable &amp; entity-interaction behaviors: juice/food potion effects,
 * {@code MEDICINE}, the {@code COOLER} auto-feed backpack, Magical Zombie
 * Pills, Strange Nether Goo, Pickaxe of Containment spawner drops and
 * broken/repaired spawner placement. Faithful port of the corresponding
 * Slimefun4 handlers.
 */
public final class Consumables {

    /** STRANGE_NETHER_GOO's "barter-chance" setting (default 7%). */
    private static final int BARTER_CHANCE = 7;
    private static final String ENTITY_KEY = "spawner_entity";
    private static final Set<String> CURED_EFFECTS = Set.of(
            "poison", "wither", "slowness", "mining_fatigue", "weakness", "nausea",
            "blindness", "bad_omen");

    private record PendingSpawnerDrop(String dropId, String entity) {}

    private static final Map<UUID, Integer> lastFood = new HashMap<>();
    private static final Map<UUID, PendingSpawnerDrop> PENDING_SPAWNER_DROPS = new HashMap<>();
    private static final Random RANDOM = new Random();

    private Consumables() {}

    public static void register() {
        UseEntityCallback.EVENT.register(Consumables::onUseEntity);
        PlayerBlockBreakEvents.BEFORE.register(Consumables::onBreakStart);
        PlayerBlockBreakEvents.AFTER.register(Consumables::onBreakDone);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                FoodData food = p.getFoodData();
                Integer last = lastFood.put(p.getUUID(), food.getFoodLevel());
                if (last != null && food.getFoodLevel() < last) {
                    feedFromCooler(p);
                }
            }
        });
    }

    // ---------------- consumption (ItemStack.finishUsingItem TAIL) ----------------

    /** Called from ConsumeItemMixin after a stack is consumed. */
    public static void onFinishUsing(ItemStack stack, Level level, LivingEntity entity) {
        String id = SlimefunItems.idOf(stack);
        if (id == null || level.isClientSide()) {
            return;
        }
        if (id.equals("MONSTER_JERKY") && entity instanceof net.minecraft.world.entity.player.Player pl) {
            pl.removeEffect(net.minecraft.world.effect.MobEffects.HUNGER);
            pl.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.SATURATION, 5, 0));
            return;
        }
        if (id.endsWith("_JERKY") && entity instanceof net.minecraft.world.entity.player.Player pl) {
            // MeatJerky: extra saturation on top of the vanilla food values
            pl.getFoodData().setSaturation(pl.getFoodData().getSaturationLevel() + 6);
            return;
        }
        if (id.equals("DIET_COOKIE") && entity instanceof net.minecraft.world.entity.player.Player pl) {
            pl.removeEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
            pl.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.LEVITATION, 60, 1));
            return;
        }
        if (id.equals("FORTUNE_COOKIE") && entity instanceof net.minecraft.world.entity.player.Player pl) {
            pl.sendSystemMessage(net.minecraft.network.chat.Component.literal(
                    FORTUNES[level.getRandom().nextInt(FORTUNES.length)]));
            return;
        }
        if (id.equals("MEDICINE") || id.equals("VITAMINS")) {
            if (entity instanceof net.minecraft.world.entity.player.Player pl) {
                SlimefunStorage.get(level.getServer()).setExposure(pl.getUUID(), 0);
            }
            entity.setRemainingFireTicks(0);
            for (String cured : CURED_EFFECTS) {
                var type = BuiltInRegistries.MOB_EFFECT
                        .get(Identifier.withDefaultNamespace(cured)).orElse(null);
                if (type != null && entity.hasEffect(type)) {
                    entity.removeEffect(type);
                }
            }
            if (entity.getAttributes().hasAttribute(
                    net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH)) {
                entity.setHealth(Math.min(entity.getHealth() + 8.0f, entity.getMaxHealth()));
            }
            return;
        }
        SlimefunItems.SfItem def = SlimefunItems.get(id);
        if (def == null) {
            return;
        }
        // Potion-family bases carry their effects as potion_contents, which
        // vanilla applies on finish — applying them again would double up.
        if (stack.is(net.minecraft.world.item.Items.POTION)
                || stack.is(net.minecraft.world.item.Items.SPLASH_POTION)
                || stack.is(net.minecraft.world.item.Items.LINGERING_POTION)) {
            return;
        }
        int teaFactor = com.slimefun.fabric.still.StillSiddhi.teaDurationFactor(entity, id);
        applyItemEffects(def, entity, teaFactor);
    }

    /** Applies the data-defined consumption effects of one slimefun item.
     *  Shared by normal drinking and the Still Path tea-service ability. */
    public static int applyItemEffects(SlimefunItems.SfItem def, LivingEntity entity, int durationFactor) {
        int applied = 0;
        for (var eff : def.effects()) {
            var type = BuiltInRegistries.MOB_EFFECT
                    .get(Identifier.withDefaultNamespace(eff.id())).orElse(null);
            if (type != null) {
                entity.addEffect(new MobEffectInstance(type,
                        eff.duration() * durationFactor, eff.level() - 1));
                applied++;
            }
        }
        return applied;
    }

    // ---------------- Cooler auto-feed ----------------

    private static void feedFromCooler(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack stack = p.getInventory().getItem(i);
            if (!"COOLER".equals(SlimefunItems.idOf(stack))) {
                continue;
            }
            if (!Researches.isUnlocked(p, "COOLER")) {
                return;
            }
            var storage = Backpacks.storage(p, stack);
            if (storage == null) {
                continue;
            }
            for (int s = 0; s < storage.getContainerSize(); s++) {
                ItemStack juice = storage.getItem(s);
                String jid = SlimefunItems.idOf(juice);
                SlimefunItems.SfItem def = jid == null ? null : SlimefunItems.get(jid);
                if (def == null || !"Juice".equals(def.itemClass())) {
                    continue;
                }
                juice.shrink(1);
                Backpacks.saveBackpack(p, stack, storage);
                for (var eff : def.effects()) {
                    var type = BuiltInRegistries.MOB_EFFECT
                            .get(Identifier.withDefaultNamespace(eff.id())).orElse(null);
                    if (type != null) {
                        p.addEffect(new MobEffectInstance(type, eff.duration(), eff.level() - 1));
                    }
                }
                p.sendSystemMessage(net.minecraft.network.chat.Component
                        .literal("Cooler fed you with ").append(def.name()), true);
                return;
            }
        }
    }

    // ---------------- entity interactions ----------------

    private static InteractionResult onUseEntity(Player player, Level level,
            InteractionHand hand, Entity entity, net.minecraft.world.phys.EntityHitResult hit) {
        if (level.isClientSide() || !(player instanceof ServerPlayer)) {
            return InteractionResult.PASS;
        }
        ItemStack stack = player.getItemInHand(hand);
        String id = SlimefunItems.idOf(stack);
        if (id == null) {
            return InteractionResult.PASS;
        }
        switch (id) {
            case "MAGICAL_ZOMBIE_PILLS" -> {
                if (entity instanceof ZombieVillager zombie) {
                    consume(player, stack);
                    zombie.setVillagerConversionTime(1);
                    level.playSound(null, zombie.blockPosition(),
                            SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.NEUTRAL, 1.0f, 1.0f);
                    return InteractionResult.SUCCESS_SERVER;
                }
                if (entity instanceof ZombifiedPiglin zombified) {
                    consume(player, stack);
                    var piglinType = BuiltInRegistries.ENTITY_TYPE
                            .getValue(Identifier.withDefaultNamespace("piglin"));
                    if (piglinType != null) {
                        Entity piglin = piglinType.spawn((ServerLevel) level,
                                zombified.blockPosition(), EntitySpawnReason.TRIGGERED);
                        if (piglin != null) {
                            level.addFreshEntity(piglin);
                        }
                    }
                    zombified.remove(Entity.RemovalReason.DISCARDED);
                    level.playSound(null, zombified.blockPosition(),
                            SoundEvents.ZOMBIE_VILLAGER_CONVERTED, SoundSource.NEUTRAL, 1.0f, 1.0f);
                    return InteractionResult.SUCCESS_SERVER;
                }
            }
            case "STRANGE_NETHER_GOO" -> {
                if (entity instanceof Sheep sheep) {
                    consume(player, stack);
                    sheep.setColor(DyeColor.PINK);
                    return InteractionResult.SUCCESS_SERVER;
                }
            }
            default -> {
            }
        }
        return InteractionResult.PASS;
    }

    private static void consume(Player p, ItemStack stack) {
        if (!p.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    // ---------------- pickaxe of containment + spawner drops ----------------

    private static boolean onBreakStart(Level level, Player player,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (level.isClientSide() || !state.is(Blocks.SPAWNER)) {
            return true;
        }
        if (!"PICKAXE_OF_CONTAINMENT".equals(
                SlimefunItems.idOf(player.getMainHandItem()))) {
            return true;
        }
        String sfId = SlimefunBlocks.idAt(level, pos);
        String dropId;
        if (sfId == null) {
            dropId = "BROKEN_SPAWNER";
        } else if ("REINFORCED_SPAWNER".equals(sfId)) {
            dropId = "REINFORCED_SPAWNER";
        } else {
            dropId = null;
        }
        if (dropId != null) {
            // Capture the type before the block entity is removed; drop only
            // from AFTER so a cancelled break never fabricates a spawner.
            PENDING_SPAWNER_DROPS.put(player.getUUID(), new PendingSpawnerDrop(
                    dropId, spawnerEntity(level, pos, blockEntity)));
        }
        return true;
    }

    private static void onBreakDone(Level level, Player player,
            net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        PendingSpawnerDrop pending = PENDING_SPAWNER_DROPS.remove(player.getUUID());
        if (pending == null || level.isClientSide()) {
            return;
        }
        ItemStack drop = SlimefunItems.stack(pending.dropId());
        applySpawnerEntity(drop, pending.entity());
        ItemEntity itemEntity = new ItemEntity(level,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, drop);
        itemEntity.setDefaultPickUpDelay();
        level.addFreshEntity(itemEntity);
    }

    /** Resolve the entity type of a spawner block while its block entity exists. */
    public static String spawnerEntity(Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity) {
        if (blockEntity instanceof SpawnerBlockEntity spawner) {
            Entity display = spawner.getSpawner().getOrCreateDisplayEntity(level, pos);
            if (display != null) {
                return BuiltInRegistries.ENTITY_TYPE.getKey(display.getType()).toString();
            }
        }
        return "minecraft:pig";
    }

    /**
     * Entity type represented by a spawner item. The visible Type lore is the
     * authoritative user-facing state (as upstream); the hidden key is only a
     * compatibility copy for items already produced by earlier builds.
     */
    public static String spawnerEntity(ItemStack stack) {
        for (Component line : stack.getOrDefault(
                net.minecraft.core.component.DataComponents.LORE, ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (!text.startsWith("Type: ")) {
                continue;
            }
            String human = text.substring("Type: ".length()).trim();
            if (!human.isEmpty() && !human.equals("<Type>")) {
                for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
                    if (humanizeEntity(type).equalsIgnoreCase(human)) {
                        return BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
                    }
                }
            }
        }
        CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains(ENTITY_KEY)
                ? data.copyTag().getString(ENTITY_KEY).orElse(null) : null;
    }

    /**
     * Apply an entity type to a Broken/Reinforced Spawner stack, preserving its
     * Slimefun identity and making the type visible in lore exactly as upstream.
     */
    public static ItemStack applySpawnerEntity(ItemStack stack, String entityId) {
        EntityType<?> type = EntityLookup.byId(entityId);
        String human = type != null ? humanizeEntity(type) : humanizeId(entityId);
        List<Component> lines = new ArrayList<>(stack.getOrDefault(
                net.minecraft.core.component.DataComponents.LORE, ItemLore.EMPTY).lines());
        Component typeLine = Component.literal("Type: ")
                .setStyle(Style.EMPTY.withItalic(false).withColor(TextColor.fromRgb(0xAAAAAA)))
                .append(Component.literal(human).setStyle(
                        Style.EMPTY.withItalic(false).withColor(TextColor.fromRgb(0x55FFFF))));
        boolean replaced = false;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).getString().startsWith("Type: ")) {
                lines.set(i, typeLine);
                replaced = true;
            }
        }
        if (!replaced) {
            lines.add(0, typeLine);
        }
        stack.set(net.minecraft.core.component.DataComponents.LORE, new ItemLore(lines));

        // New-style spawner state is intentionally visible lore only. Older
        // items may still carry ENTITY_KEY in custom_data; spawnerEntity(stack)
        // reads that as a legacy fallback, but we do not write hidden state.
        return stack;
    }

    private static String humanizeEntity(EntityType<?> type) {
        return humanizeId(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath());
    }

    private static String humanizeId(String id) {
        String path = Identifier.parse(id).getPath();
        String[] words = path.split("_");
        StringBuilder out = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if (out.length() > 0) {
                out.append(' ');
            }
            out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out.toString();
    }


    /** messages.fortune-cookie (English). */
    private static final String[] FORTUNES = {
            "Help me, I am trapped in a Fortune Cookie Factory!",
            "You will die tomorrow...     by a Creeper",
            "At some point in your Life something bad will happen!!!",
            "Next week you will notice that this is not the real world, you are in a computer game",
            "This cookie will taste good in a few seconds",
            "The last word you will hear is gonna be \"EXTERMINATE!!!\"",
            "Whatever you do, do not hug a Creeper... I tried it. It feels good, but it's not worth it.",
            "42. The answer is 42.",
            "A Walshy a day will keep the troubles away.",
            "Never dig straight down!",
            "Tis but a flesh wound!",
            "Always look on the bright side of life!",
    };

}

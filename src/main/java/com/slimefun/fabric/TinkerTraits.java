package com.slimefun.fabric;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;

/**
 * SlimeTinker material-trait runtime, ported from upstream Events friend/dispatch
 * architecture. Trait-to-event bindings are extracted verbatim from upstream
 * Traits.java into slimefun/tinker_trait_events.json; handler implementations
 * live in TinkerTraitTick/TinkerTraitBlockBreak/... matching the upstream
 * events classes one-to-one.
 */
public final class TinkerTraits {

    /** Pre-reduction incoming damage by player, captured at hurtServer HEAD:
     *  upstream EventFriend.initialDamage is the pre-reduction event damage. */
    public static final java.util.Map<java.util.UUID, Float> PRE_REDUCTION =
            new java.util.concurrent.ConcurrentHashMap<>();


    /** Upstream draconic stacks: per-player hit count with a 15s falloff
     *  (upstream stores these in player PDC; in-memory here, deviation: reset
     *  on restart/relog). */
    public static final class Draconic {
        private static final java.util.Map<java.util.UUID, int[]> STACKS = new java.util.concurrent.ConcurrentHashMap<>();
        private static final java.util.Map<java.util.UUID, Long> FALLOFF = new java.util.concurrent.ConcurrentHashMap<>();

        public static void increment(java.util.UUID player) {
            int[] box = STACKS.computeIfAbsent(player, k -> new int[1]);
            box[0]++;
            FALLOFF.put(player, System.currentTimeMillis() + 15_000);
        }

        public static int activeStacks(java.util.UUID player) {
            Long falloff = FALLOFF.get(player);
            if (falloff == null || falloff < System.currentTimeMillis()) {
                return 0;
            }
            int[] box = STACKS.get(player);
            return box == null ? 0 : box[0];
        }
    }


    public static final int TICK_RATE = 40; // upstream RUNNABLE_TICK_RATE

    public enum Interaction { RIGHT, LEFT_BLOCK, LEFT_AIR }

    /** Upstream EventFriend: mutable per-event context shared by all trait handlers. */
    public static final class Friend {
        public final ServerPlayer player;
        public ItemStack tool;
        /** The tool or armour piece currently being processed (upstream getActiveStack). */
        public ItemStack activeStack;
        public net.minecraft.world.level.block.state.BlockState blockState;
        public net.minecraft.core.BlockPos blockPos;
        public Interaction interaction = Interaction.RIGHT;
        public List<ItemStack> drops = new ArrayList<>();
        public List<ItemStack> addDrops = new ArrayList<>();
        public List<ItemStack> removeDrops = new ArrayList<>();
        public final Map<Holder<MobEffect>, Integer> potionEffects = new HashMap<>();
        public boolean cancelEvent;
        public boolean blocksIntoInv;
        public boolean metalCheck;
        public boolean actionTaken;
        public double toolExpMod = 1.0;
        public double durabilityMod = 1.0;
        /** Upstream per-piece experience modifiers, keyed tool/head/chest/legs/feet. */
        public final Map<String, Double> pieceExpMods = new HashMap<>();
        public String activeElement = "tool";
        // upstream accumulators
        public int brightBurn;
        public int compounding;
        public int negativity;
        public int positivity;
        public int hyperbolic;
        public int gravity;
        public int anniversary;
        public int daxiPlatesSeen;
        public int infinity;
        public int hypercube;
        public int manners;
        public int kingsman;
        // entity event data
        public net.minecraft.world.entity.LivingEntity damagedEntity;
        public net.minecraft.world.entity.Entity damager;
        public float damage;
        public net.minecraft.world.damagesource.DamageSource damageSource;
        // upstream damage-pipeline fields
        public double initialDamage;
        public double damageMod = 1.0;
        public double playerExpMod = 1.0;
        public Double damageOverride;
        public int charged;
        public int segganesson;
        public double segganessonDamage;

        public Friend(ServerPlayer player) {
            this.player = player;
        }

        public void incrementItemExpMod(double amount) {
            if ("tool".equals(activeElement)) {
                toolExpMod += amount;
            } else {
                pieceExpMods.merge(activeElement, amount, Double::sum);
            }
            return;
        }

        public double pieceExpMod(String element) {
            return pieceExpMods.getOrDefault(element, 0.0) + 1.0;
        }

    }

    @FunctionalInterface
    public interface TraitHandler {
        void run(Friend friend);
    }

    private static final Map<String, List<Binding>> BINDINGS = new HashMap<>();
    private static final Map<String, TraitHandler> HANDLERS = new HashMap<>();

    private record Binding(String event, String handler) {}

    static {
        try (var in = TinkerTraits.class.getResourceAsStream("/slimefun/tinker_trait_events.json")) {
            if (in == null) {
                throw new IllegalStateException("missing slimefun/tinker_trait_events.json");
            }
            JsonObject root = com.google.gson.JsonParser.parseReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                List<Binding> bindings = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    JsonObject obj = element.getAsJsonObject();
                    bindings.add(new Binding(obj.get("event").getAsString(), obj.get("handler").getAsString()));
                }
                BINDINGS.put(entry.getKey(), bindings);
            }
        } catch (java.io.IOException | IllegalStateException exception) {
            throw new ExceptionInInitializerError(exception);
        }
        TinkerTraitTick.register(HANDLERS);
        TinkerTraitEntityDamage.register(HANDLERS);
        TinkerTraitPlayerDamaged.register(HANDLERS);
        TinkerTraitBlockBreak.register(HANDLERS);
        TinkerTraitDurability.register(HANDLERS);
        TinkerTraitInteract.register(HANDLERS);
    }

    private TinkerTraits() {}

    /** Referential integrity for DataLint: every bound handler must be implemented. */
    public static List<String> validate() {
        List<String> errors = new ArrayList<>();
        for (Map.Entry<String, List<Binding>> entry : BINDINGS.entrySet()) {
            for (Binding binding : entry.getValue()) {
                if (!HANDLERS.containsKey(binding.handler())) {
                    errors.add("tinker trait " + entry.getKey() + " binds unimplemented handler "
                            + binding.handler());
                }
            }
        }
        return errors;
    }

    public static int unimplementedCount() {
        int count = 0;
        for (List<Binding> bindings : BINDINGS.values()) {
            for (Binding binding : bindings) {
                if (!HANDLERS.containsKey(binding.handler())) {
                    count++;
                }
            }
        }
        return count;
    }

    /** Run all handlers of one event type for the material trait of one part. */
    private static void runTrait(String traitId, String event, Friend friend) {
        List<Binding> bindings = BINDINGS.get(traitId);
        if (bindings == null) {
            return;
        }
        for (Binding binding : bindings) {
            if (!binding.event().equals(event)) {
                continue;
            }
            TraitHandler handler = HANDLERS.get(binding.handler());
            if (handler != null) {
                handler.run(friend);
            }
        }
    }

    /** Upstream EventChannels.checkTool: head/binder/rod traits of the held tool. */
    public static void runToolEvent(String event, Friend friend, ItemStack tool) {
        friend.actionTaken = true;
        friend.activeElement = "tool";
        friend.tool = tool;
        friend.activeStack = tool;
        runPartTrait(event, friend, tool, 'H', "head");
        runPartTrait(event, friend, tool, 'B', "binder");
        runPartTrait(event, friend, tool, 'R', "rod");
    }

    /** Upstream armour check: plates/gambeson/links traits of one armour piece. */
    public static void runArmourEvent(String event, Friend friend, ItemStack piece) {
        runArmourEvent(event, friend, piece, null);
    }

    /** Slot-aware variant: tracks the active element for per-piece exp mods. */
    public static void runArmourEvent(String event, Friend friend, ItemStack piece,
            net.minecraft.world.entity.EquipmentSlot slot) {
        friend.actionTaken = true;
        friend.activeElement = slot == null ? "tool" : switch (slot) {
            case HEAD -> "head";
            case CHEST -> "chest";
            case LEGS -> "legs";
            case FEET -> "feet";
            default -> "tool";
        };
        friend.activeStack = piece;
        runPartTrait(event, friend, piece, 'P', "plates");
        runPartTrait(event, friend, piece, 'G', "gambeson");
        runPartTrait(event, friend, piece, 'L', "links");
    }

    private static void runPartTrait(String event, Friend friend, ItemStack stack, char slot, String part) {
        String material = TinkerTools.materialFromVisibleLore(stack, slot);
        if (material == null) {
            return;
        }
        TinkerMaterials.MaterialInfo info = TinkerMaterials.materialInfo(material);
        if (info == null) {
            return;
        }
        String traitId = info.traits().get(part);
        if (traitId != null) {
            runTrait(traitId, event, friend);
        }
    }

    private static final String INFINITY_CHARGE = "Infinite Capacity: ";

    static double infinityCharge(ItemStack armour) {
        var lore = armour.getOrDefault(net.minecraft.core.component.DataComponents.LORE,
                net.minecraft.world.item.component.ItemLore.EMPTY);
        for (var line : lore.lines()) {
            String value = line.getString();
            if (value.startsWith(INFINITY_CHARGE)) {
                try {
                    return Double.parseDouble(value.substring(INFINITY_CHARGE.length()));
                } catch (NumberFormatException ignored) {
                    return 0;
                }
            }
        }
        return 0;
    }

    static void setInfinityCharge(ItemStack armour, double amount) {
        var lore = armour.getOrDefault(net.minecraft.core.component.DataComponents.LORE,
                net.minecraft.world.item.component.ItemLore.EMPTY);
        var lines = new ArrayList<>(lore.lines());
        lines.removeIf(line -> line.getString().startsWith(INFINITY_CHARGE));
        if (amount > 0) {
            lines.add(net.minecraft.network.chat.Component.literal(INFINITY_CHARGE + amount)
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
        armour.set(net.minecraft.core.component.DataComponents.LORE,
                new net.minecraft.world.item.component.ItemLore(lines));
    }

    /** Upstream EntityUtils.increaseEffect (default +1). */
    public static void effect(Friend friend, Holder<MobEffect> type) {
        effect(friend, type, 1);
    }

    public static void effect(Friend friend, Holder<MobEffect> type, int amount) {
        friend.potionEffects.merge(type, amount, Integer::sum);
    }

    /** Upstream EventChannels.settlePotionEffects: duration RUNNABLE_TICK_RATE
     *  plus a per-effect bonus, amplifier = level - 1. */
    public static void settlePotionEffects(Friend friend) {
        ServerPlayer player = friend.player;
        for (Map.Entry<Holder<MobEffect>, Integer> entry : friend.potionEffects.entrySet()) {
            Holder<MobEffect> type = entry.getKey();
            boolean resetHealth = type == net.minecraft.world.effect.MobEffects.HEALTH_BOOST;
            double health = resetHealth ? player.getHealth() : 0;
            int bonus = 20;
            if (type == net.minecraft.world.effect.MobEffects.NAUSEA) {
                bonus = 70;
            } else if (type == net.minecraft.world.effect.MobEffects.NIGHT_VISION) {
                bonus = 210;
            }
            player.addEffect(new MobEffectInstance(type, TICK_RATE + bonus, entry.getValue() - 1, false, false, true));
            if (resetHealth) {
                double maxHealth = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                player.setHealth((float) Math.min(health, maxHealth));
            }
        }
    }

    /** Upstream GeneralUtils.day. */
    public static boolean day(net.minecraft.world.level.Level level) {
        long time = level.getDefaultClockTime() % 24000;
        return time > 0 && time < 12300;
    }

    /** Upstream GeneralUtils.testChance: roll 1..upper inclusive, true if <= chance. */
    public static boolean testChance(int chance, int upper) {
        return java.util.concurrent.ThreadLocalRandom.current().nextInt(1, upper + 1) <= chance;
    }

    /** Upstream ItemUtils.incrementRepair. */
    public static void incrementRepair(ItemStack stack) {
        stack.setDamageValue(Math.max(stack.getDamageValue() - 1, 0));
    }

    /** Upstream ItemUtils.damageTinkersItem: never breaks, caps at max - 1. */
    public static void damageTinkersItem(ItemStack stack, int amount) {
        int max = stack.getMaxDamage();
        if (max <= 0) {
            return;
        }
        if (stack.getDamageValue() + amount >= max) {
            stack.setDamageValue(max - 1);
        } else {
            stack.setDamageValue(stack.getDamageValue() + amount);
        }
    }

    /** Item cooldowns stored in hidden custom_data: internal mechanic state,
     *  never user-facing, matching upstream PersistentDataContainer use. */
    public static boolean onCooldown(ItemStack stack, String name) {
        long until = cooldownTag(stack).getLong("cd_" + name).orElse(0L);
        return until > System.currentTimeMillis();
    }

    public static void setCooldown(ItemStack stack, String name, long durationMillis) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        net.minecraft.nbt.CompoundTag tag = data != null ? data.copyTag().copy() : new net.minecraft.nbt.CompoundTag();
        tag.putLong("cd_" + name, System.currentTimeMillis() + durationMillis);
        stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.of(tag));
    }

    private static net.minecraft.nbt.CompoundTag cooldownTag(ItemStack stack) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data != null ? data.copyTag() : new net.minecraft.nbt.CompoundTag();
    }

    /** Upstream EntityUtils.push: velocity away from a location scaled by power. */
    public static void push(net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.phys.Vec3 from, double power) {
        net.minecraft.world.phys.Vec3 vec = entity.position().subtract(from);
        if (vec.lengthSqr() < 1.0E-6) {
            return;
        }
        vec = vec.normalize().scale(power);
        entity.push(vec.x, Math.max(vec.y, 0.1), vec.z);
    }

    /** Midpoint teleport target used by several attraction traits. */
    public static net.minecraft.world.phys.Vec3 mid(net.minecraft.world.phys.Vec3 a, net.minecraft.world.phys.Vec3 b) {
        return new net.minecraft.world.phys.Vec3((a.x + b.x) / 2, (a.y + b.y) / 2, (a.z + b.z) / 2);
    }

    /** Upstream EventFriend.getActiveLevel: level of the active tool/armour piece. */
    public static int activeLevel(Friend friend) {
        if (friend.activeStack == null || friend.activeStack.isEmpty()) {
            return 0;
        }
        return TinkerProgression.progress(friend.activeStack).level();
    }

    public static void teleport(net.minecraft.world.entity.Entity entity, net.minecraft.world.phys.Vec3 pos) {
        entity.teleportTo(pos.x, pos.y, pos.z);
    }
}

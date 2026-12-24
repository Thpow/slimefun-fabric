package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.MachineContainer;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.*;

public final class SupremeMechanics {
    private SupremeMechanics() {}

    private static final Map<EquipmentSlot, List<Holder<MobEffect>>> EFFECTS = Map.of(
            EquipmentSlot.HEAD, List.of(MobEffects.NIGHT_VISION, MobEffects.CONDUIT_POWER, MobEffects.WATER_BREATHING),
            EquipmentSlot.CHEST, List.of(MobEffects.RESISTANCE, MobEffects.STRENGTH, MobEffects.SATURATION),
            EquipmentSlot.LEGS, List.of(MobEffects.SPEED, MobEffects.HASTE, MobEffects.REGENERATION),
            EquipmentSlot.FEET, List.of(MobEffects.DOLPHINS_GRACE, MobEffects.FIRE_RESISTANCE));

    public static void register() {
        SupremeGear.register();
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // throttled: per-tick armor rescans cost equipment NBT reads + effect
            // add/remove churn per player; 10 ticks matches upstream task cadence
            if (server.getTickCount() % 10 != 0) return;
            for (ServerPlayer player : server.getPlayerList().getPlayers()) applyArmor(player);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player && (source.is(DamageTypes.FLY_INTO_WALL)
                        || source.is(DamageTypes.STING)) && protectedByArmor(player)));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer p && !p.isSpectator() && !p.isShiftKeyDown()
                    && SupremeFabricators.interact(p, hit.getBlockPos())) return InteractionResult.SUCCESS;
            return InteractionResult.PASS;
        });
    }

    private static String armor(ServerPlayer player, EquipmentSlot slot) {
        String id = SlimefunItems.idOf(player.getItemBySlot(slot));
        return id != null && id.startsWith("SUPREME_") && SlimefunItems.get(id) != null && !Addons.disabled(id)
                && "SlimefunArmorPiece".equals(SlimefunItems.get(id).itemClass()) && Researches.isUnlocked(player, id)
                ? id : "";
    }

    public static boolean protectedByArmor(ServerPlayer player) {
        for (var slot : EFFECTS.keySet()) if (!armor(player, slot).isEmpty()) return true;
        return false;
    }

    static void applyArmor(ServerPlayer player) {
        EFFECTS.forEach((slot, effects) -> {
            String id = armor(player, slot);
            int amp = switch (id.substring(id.lastIndexOf('_') + 1)) {
                case "THORNIUM", "MAGIC" -> 0;
                case "RARE", "EPIC" -> 1;
                case "LEGENDARY", "SUPREME" -> 2;
                default -> -1;
            };
            if (amp >= 0) for (var effect : effects)
                player.addEffect(new MobEffectInstance(effect, 600, amp, false, false, false));
        });
    }

    // Called by Electric.tickMachine after power, addon and freeze checks. Null delegates to core.
    public static Boolean tick(SlimefunStorage storage, ServerLevel level, String key, String id) {
        if (!id.startsWith("SUPREME_") && !id.equals("MOB_TECH_COLLECTOR_MACHINE")) return null;
        if (!QUARRIES.containsKey(id) && !id.startsWith("SUPREME_TECH_") && !id.contains("MOB_TECH_COLLECTOR_MACHINE")
                && !id.startsWith("SUPREME_ELECTRIC_CORE_") && !id.startsWith("SUPREME_ELECTRIC_GEAR_")
                && !id.startsWith("SUPREME_ELECTRIC_MAGICAL_")) return null;
        storage.touchMachines();
        var inv = new MachineContainer(storage, key);
        var state = storage.machineState(key);
        BlockPos pos = Electric.blockPos(key);
        if (isQuarry(id)) return quarry(level, pos, id, state);
        if (id.equals("SUPREME_TECH_GENERATOR") || id.startsWith("SUPREME_TECH_ROBOTIC"))
            return SupremeMobTechCards.tickTechMachine(id, state, true);
        if (id.startsWith("SUPREME_TECH_MUTATION_")
                || id.contains("MOB_TECH_COLLECTOR_MACHINE")) return SupremeTech.process(inv, state, level, pos, id);
        if (id.startsWith("SUPREME_ELECTRIC_CORE_") || id.startsWith("SUPREME_ELECTRIC_GEAR_")
                || id.startsWith("SUPREME_ELECTRIC_MAGICAL_"))
            return SupremeFabricators.tick(inv, state, level, pos, id);
        return null;
    }

    static boolean advance(CompoundTag state, int step, int total) {
        int progress = state.getIntOr("progress", 0) + step;
        state.putInt("progress_max", total);
        state.putInt("progress", progress >= total ? 0 : progress);
        return progress >= total;
    }

    public static boolean isQuarry(String id) {
        return QUARRIES.containsKey(id);
    }

    // Preflight the whole batch, including products with a vanilla stack limit below 64.
    static boolean insert(Container inv, int first, ItemStack product, int amount, boolean commit) {
        int left = amount;
        for (int i = first; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack old = inv.getItem(i);
            if (!old.isEmpty() && !ItemStack.isSameItemSameComponents(old, product)) continue;
            int n = Math.min(left, product.getMaxStackSize() - old.getCount());
            if (n <= 0) continue;
            if (commit) inv.setItem(i, product.copyWithCount(old.getCount() + n));
            left -= n;
        }
        if (commit) inv.setChanged();
        return left == 0;
    }

    // config.yml quarry-custom-output, cumulative upper bounds in percent.
    private record Drop(int end, Item item, String sf) {
        Drop(int end, Item item) { this(end, item, null); }
        Drop(int end, String sf) { this(end, null, sf); }
        ItemStack stack() { return sf == null ? new ItemStack(item) : SlimefunItems.stack(sf); }
    }

    private static final Map<String, List<Drop>> QUARRIES = Map.of(
            "SUPREME_STONE_QUARRY", List.of(new Drop(80, Items.COBBLESTONE), new Drop(100, Items.STONE)),
            "SUPREME_COAL_QUARRY", List.of(new Drop(20, Items.COAL), new Drop(30, Items.MYCELIUM),
                    new Drop(50, Items.GRAVEL), new Drop(60, Items.SAND), new Drop(80, Items.CLAY_BALL), new Drop(100, Items.SNOWBALL)),
            "SUPREME_IRON_QUARRY", List.of(new Drop(20, Items.IRON_INGOT), new Drop(30, Items.COPPER_INGOT),
                    new Drop(40, Items.ICE), new Drop(60, Items.GRANITE), new Drop(80, Items.ANDESITE), new Drop(100, Items.DIORITE)),
            "SUPREME_GOLD_QUARRY", List.of(new Drop(20, Items.GOLD_INGOT), new Drop(25, Items.GLOWSTONE_DUST),
                    new Drop(45, Items.LAPIS_LAZULI), new Drop(65, Items.REDSTONE), new Drop(75, "SULFATE"),
                    new Drop(80, "BUCKET_OF_OIL"), new Drop(90, Items.CLAY), new Drop(100, Items.SNOWBALL)),
            "SUPREME_DIAMOND_QUARRY", List.of(new Drop(20, Items.DIAMOND), new Drop(40, Items.EMERALD),
                    new Drop(60, Items.QUARTZ), new Drop(65, Items.OBSIDIAN), new Drop(70, Items.CRYING_OBSIDIAN),
                    new Drop(90, Items.END_STONE), new Drop(95, Items.SEA_LANTERN), new Drop(100, Items.BLACKSTONE)),
            "SUPREME_THORNIUM_QUARRY", List.of(new Drop(5, "SUPREME_THORNIUM_BIT"), new Drop(10, Items.NETHERITE_INGOT),
                    new Drop(25, Items.IRON_BLOCK), new Drop(40, Items.COAL_BLOCK), new Drop(55, Items.LAPIS_BLOCK),
                    new Drop(70, Items.QUARTZ_BLOCK), new Drop(85, Items.REDSTONE_BLOCK), new Drop(100, Items.GOLD_BLOCK)),
            "SUPREME_SUPREME_NUGGETS_QUARRY", List.of(new Drop(5, "SUPREME_SUPREME_NUGGET"), new Drop(10, Items.NETHERITE_BLOCK),
                    new Drop(20, Items.EMERALD_BLOCK), new Drop(30, Items.DIAMOND_BLOCK), new Drop(40, "SUPREME_THORNIUM_BIT"),
                    new Drop(60, Items.COAL_BLOCK), new Drop(80, Items.IRON_BLOCK), new Drop(100, Items.GOLD_BLOCK)));

    private static boolean quarry(ServerLevel level, BlockPos pos, String id, CompoundTag state) {
        var target = pos.below();
        var block = level.getBlockEntity(target);
        if (!(block instanceof ChestBlockEntity || block instanceof BarrelBlockEntity || block instanceof ShulkerBoxBlockEntity)
                || !advance(state, 1, 3)) return false;
        var targetState = level.getBlockState(target);
        Container inv = targetState.getBlock() instanceof ChestBlock chest
                ? ChestBlock.getContainer(chest, targetState, level, target, true) : (Container) block;
        if (inv == null) return false;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (!inv.getItem(i).isEmpty()) continue;
            int roll = level.getRandom().nextInt(100);
            for (Drop drop : QUARRIES.get(id)) if (roll < drop.end()) return insert(inv, 0, drop.stack(), 1, true);
        }
        return false;
    }
}

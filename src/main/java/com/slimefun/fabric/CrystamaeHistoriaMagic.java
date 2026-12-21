package com.slimefun.fabric;

import java.util.ArrayList;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Right-click Heal plate, following InstancePlate and tier1/Heal. */
public final class CrystamaeHistoriaMagic implements ModInitializer {
    static final String SLOT = "Right Click / Heal / Crysta: ";
    @Override public void onInitialize() {
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND || !Addons.isEnabled("crystamaehistoria")) return InteractionResult.PASS;
            return useMachine(sp, hit.getBlockPos());
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(player instanceof ServerPlayer sp) || hand != InteractionHand.MAIN_HAND
                    || player.isShiftKeyDown() || !Addons.isEnabled("crystamaehistoria")) return InteractionResult.PASS;
            ItemStack stave = player.getMainHandItem();
            String id = SlimefunItems.idOf(stave);
            int tier = switch (id == null ? "" : id) {
                case "CRY_STAVE_1" -> 1; case "CRY_STAVE_2" -> 2; case "CRY_STAVE_3" -> 3; default -> 0;
            };
            if (tier == 0 || stave.getCount() != 1) return InteractionResult.PASS;
            var lines = new ArrayList<>(stave.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i).getString();
                if (!line.startsWith(SLOT)) continue;
                int charge;
                try { charge = Integer.parseInt(line.substring(SLOT.length())); }
                catch (NumberFormatException ex) { return InteractionResult.FAIL; }
                long now = System.currentTimeMillis();
                var data = stave.get(DataComponents.CUSTOM_DATA);
                if (charge < 10 * tier || data.copyTag().getLongOr("cry_right_ready", 0L) > now) return InteractionResult.FAIL;
                sp.heal(2 * tier);
                sp.level().sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, sp.getX(), sp.getY()+1, sp.getZ(), 10, .4,.4,.4,0);
                lines.set(i, Component.literal(SLOT + (charge - 10 * tier)));
                stave.set(DataComponents.LORE, new ItemLore(lines));
                stave.set(DataComponents.CUSTOM_DATA, data.update(tag -> tag.putLong("cry_right_ready", now + 10000L / tier)));
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
    }

    private static final String PLATE = "Heal / Crysta: ";
    private static final java.util.Map<String,Integer> VALUES = java.util.Map.of(
            "COMMON",1,"UNCOMMON",3,"RARE",10,"EPIC",25,"MYTHICAL",50,"UNIQUE",2);
    private static final java.util.List<String> ELEMENTS = java.util.List.of("ELEMENTAL","MECHANICAL","ALCHEMICAL","HISTORICAL","HUMAN","ANIMAL","CELESTIAL","VOID","PHILOSOPHICAL");

    static InteractionResult useMachine(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        var level = player.level();
        String machine = SlimefunBlocks.idAt(level, pos);
        ItemStack held = player.getMainHandItem();
        String id = SlimefunItems.idOf(held);
        if ("CRY_STAVE_CONFIGURATOR".equals(machine) && id != null && id.matches("CRY_STAVE_[123]") && held.getCount() == 1) {
            ItemStack plate = player.getOffhandItem();
            var lines = new ArrayList<>(held.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
            if (lines.stream().anyMatch(l -> l.getString().startsWith(SLOT))) return InteractionResult.FAIL;
            if (!"CRY_CHARGED_PLATE_1".equals(SlimefunItems.idOf(plate))) return InteractionResult.FAIL;
            int charge = plateCharge(plate);
            if (charge < 0) return InteractionResult.FAIL;
            lines.add(Component.literal(SLOT + charge));
            held.set(DataComponents.LORE, new ItemLore(lines));
            plate.shrink(1);
            return InteractionResult.SUCCESS;
        }
        if (machine == null || !machine.matches("CRY_LIQUEFACTION_BASIN_[1-5]")) return InteractionResult.PASS;
        var storage = SlimefunStorage.get(level.getServer());
        String key = basinKey(level, pos);
        var contents = storage.machineState(key);
        int total = ELEMENTS.stream().mapToInt(e -> contents.getIntOr(e,0)).sum();
        if (held.isEmpty()) {
            player.sendSystemMessage(Component.literal("Basin: " + total + " crysta. " + contents));
            return InteractionResult.SUCCESS;
        }
        if (id == null) return InteractionResult.PASS;
        String[] parts = id.split("_");
        if (parts.length == 4 && parts[0].equals("CRY") && parts[1].equals("CRYSTAL") && VALUES.containsKey(parts[2]) && ELEMENTS.contains(parts[3])) {
            int volume = VALUES.get(parts[2]) * held.getCount();
            int cap = new int[]{500,1250,2500,5000,10000}[machine.charAt(machine.length()-1)-'1'];
            if (total + volume > cap) return InteractionResult.FAIL;
            contents.putInt(parts[3], contents.getIntOr(parts[3],0) + volume);
            storage.touchMachines();
            held.shrink(held.getCount());
            return InteractionResult.SUCCESS;
        }
        boolean recharge = id.equals("CRY_CHARGED_PLATE_1");
        if (!recharge && !id.equals("CRY_SPELL_PLATE_1")) return InteractionResult.PASS;
        var top = ELEMENTS.stream().filter(contents::contains).sorted(java.util.Comparator.comparingInt((String e) -> contents.getIntOr(e,0)).reversed()).limit(3).toList();
        if (top.size() < 3) return InteractionResult.FAIL;
        int previous = recharge ? plateCharge(held) : 0;
        if (!top.containsAll(java.util.List.of("HUMAN","CELESTIAL","PHILOSOPHICAL")) || previous < 0 || previous > Integer.MAX_VALUE-total) return InteractionResult.FAIL;
        // Upstream consumes basin contents only when its recipe inputs match.
        // Validate first so a failed plate recipe cannot destroy stored crysta.
        storage.clearMachineState(key);
        storage.touchMachines();
        var output = SlimefunItems.stack("CRY_CHARGED_PLATE_1");
        var lore = new ArrayList<>(output.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines());
        lore.add(Component.literal(PLATE + (previous + total)));
        output.set(DataComponents.LORE,new ItemLore(lore));
        held.shrink(1);
        if (held.isEmpty()) player.setItemInHand(InteractionHand.MAIN_HAND,output);
        else if (!player.getInventory().add(output)) player.drop(output,false,net.minecraft.util.Prediction.SERVER_ONLY);
        return InteractionResult.SUCCESS;
    }

    static String basinKey(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        return "cry_basin:" + level.dimension().identifier() + ";" + pos.asLong();
    }

    private static int plateCharge(ItemStack plate) {
        for (var line : plate.getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines()) {
            String text = line.getString();
            if (text.startsWith(PLATE)) try { return Integer.parseInt(text.substring(PLATE.length())); }
            catch (NumberFormatException ignored) { return -1; }
        }
        return -1;
    }
}

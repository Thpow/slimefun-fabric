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
}

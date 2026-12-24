package com.slimefun.fabric;

import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

final class CultivationBreedingDocuments {
    static final String ID = "CLT_RECIPE_UNLOCK";
    private static final String CHILD = "cultivation_breeding_child";
    private static final List<String> CHILDREN = CultivationMechanics.breedingChildren();

    private CultivationBreedingDocuments() {}

    static void register() {
        UseItemCallback.EVENT.register((player, level, hand) -> use(player, hand));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> use(player, hand));
    }

    static ItemStack randomDocument(RandomSource random) {
        String child = CHILDREN.get(random.nextInt(CHILDREN.size()));
        ItemStack document = SlimefunItems.stack(ID);
        CustomData.update(DataComponents.CUSTOM_DATA, document, tag -> tag.putString(CHILD, child));
        Component childName = SlimefunItems.get(child).name();
        var lore = document.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
        document.set(DataComponents.LORE, new ItemLore(lore.lines().stream().map(line -> {
            String text = line.getString();
            int placeholder = text.indexOf("{0}");
            return placeholder < 0 ? line : Component.literal(text.substring(0, placeholder))
                    .setStyle(line.getStyle()).append(childName).append(text.substring(placeholder + 3));
        }).toList()));
        return document;
    }

    static String childOf(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr(CHILD, "");
    }

    private static InteractionResult use(Player player, InteractionHand hand) {
        ItemStack document = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer serverPlayer) || player.isSpectator()
                || !ID.equals(SlimefunItems.idOf(document))) {
            return InteractionResult.PASS;
        }
        var server = serverPlayer.level().getServer();
        String child = childOf(document);
        if (SlimefunItems.disabledFor(server, ID) || !CHILDREN.contains(child)) {
            return InteractionResult.FAIL;
        }
        SlimefunStorage.get(server).recordCultivationDiscovery(player.getUUID(), child);
        document.setCount(0);
        player.sendSystemMessage(Component.literal("You have successfully learned how to breed: ")
                .append(SlimefunItems.get(child).name()));
        return InteractionResult.SUCCESS_SERVER;
    }
}

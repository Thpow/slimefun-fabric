package com.slimefun.fabric;

import com.google.gson.JsonElement;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

public final class CultivationTrades {
    private CultivationTrades() {}

    private static final class Pools {
        private static final List<String> BUSHES = recipeOutputs("cultivation_bushes");
        private static final List<String> SAPLINGS = recipeOutputs("cultivation_trees");
        private static final List<String> BYPRODUCTS = recipeOutputs("cultivation_by_products");
    }

    public static void appendOffers(AbstractVillager merchant, MerchantOffers offers) {
        if (!(merchant.level() instanceof ServerLevel level)) {
            return;
        }
        var server = level.getServer();
        offers.removeIf(offer -> isDisabledResult(server, offer.getResult()));
        var random = merchant.getRandom();
        if (merchant instanceof WanderingTrader) {
            String document = CultivationBreedingDocuments.ID;
            if (!SlimefunItems.disabledFor(server, document)
                    && offers.stream().noneMatch(offer -> document.equals(SlimefunItems.idOf(offer.getResult())))) {
                offers.add(offer(Items.EMERALD, 64, CultivationBreedingDocuments.randomDocument(random), 1));
            }
            appendRandom(offers, server, random, Pools.BUSHES, Items.DIAMOND, 20, 1, 1);
        } else if (merchant instanceof Villager villager) {
            var profession = villager.getVillagerData().profession();
            if (profession.is(VillagerProfession.FARMER)) {
                appendRandom(offers, server, random, Pools.BUSHES, Items.DIAMOND, 20, 1, 1);
            } else if (profession.is(VillagerProfession.FLETCHER)) {
                appendRandom(offers, server, random, Pools.SAPLINGS, Items.GOLD_INGOT, 64, 1, 1);
            } else if (profession.is(VillagerProfession.CLERIC)) {
                appendRandom(offers, server, random, Pools.BYPRODUCTS, Items.EMERALD, 1, 4, 3);
            }
        }
    }

    public static boolean isDisabledResult(MinecraftServer server, ItemStack stack) {
        String id = SlimefunItems.idOf(stack);
        return id != null && id.startsWith("CLT_") && SlimefunItems.disabledFor(server, id);
    }

    private static void appendRandom(MerchantOffers offers, MinecraftServer server, RandomSource random,
            List<String> pool, Item payment, int price, int maxUses, int count) {
        if (offers.stream().map(offer -> SlimefunItems.idOf(offer.getResult())).filter(Objects::nonNull)
                .anyMatch(pool::contains)) {
            return;
        }
        List<String> available = pool.stream().filter(id -> !SlimefunItems.disabledFor(server, id)).toList();
        if (available.isEmpty()) {
            return;
        }
        for (int i = 0; i < count; i++) {
            String id = available.get(random.nextInt(available.size()));
            offers.add(offer(payment, price, SlimefunItems.stack(id), maxUses));
        }
    }

    private static MerchantOffer offer(Item payment, int price, ItemStack result, int maxUses) {
        return new MerchantOffer(new ItemCost(payment, price), result, maxUses, 0, 0);
    }

    private static List<String> recipeOutputs(String group) {
        return SlimefunData.recipes.asList().stream().map(JsonElement::getAsJsonObject)
                .filter(recipe -> recipe.has("group") && group.equals(recipe.get("group").getAsString()))
                .map(recipe -> recipe.get("out").getAsString()).distinct().toList();
    }
}

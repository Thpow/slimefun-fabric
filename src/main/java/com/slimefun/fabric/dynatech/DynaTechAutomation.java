package com.slimefun.fabric.dynatech;

import com.slimefun.fabric.SlimefunAddon;
import com.slimefun.fabric.crafting.Machines;
import com.slimefun.fabric.crafting.MachineRecipe;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.core.component.DataComponents;

import java.util.Map;

public class DynaTechAutomation implements SlimefunAddon {
    @Override
    public void onInitialize() {
        Machines.register("AUTO_DISENCHANTER", (inv, block) -> {
            ItemStack input = inv.getItem(0);
            if (input.isEmpty() || !input.isEnchanted()) return;

            Map<net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment>, Integer> enchants = EnchantmentHelper.getEnchantmentsForCrafting(input);
            if (enchants.isEmpty()) return;

            var entry = enchants.entrySet().iterator().next();
            ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
            EnchantmentHelper.setEnchantments(book, net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY.withAddedEnchantment(entry.getKey(), entry.getValue()));
            
            inv.setItem(0, ItemStack.EMPTY);
            inv.setItem(1, book);
        });

        Machines.register("AUTO_ENCHANTER", (inv, block) -> {
            ItemStack item = inv.getItem(0);
            ItemStack book = inv.getItem(1);
            if (item.isEmpty() || book.isEmpty() || book.getItem() != Items.ENCHANTED_BOOK) return;

            var enchants = EnchantmentHelper.getEnchantmentsForCrafting(book);
            if (enchants.isEmpty()) return;

            var entry = enchants.entrySet().iterator().next();
            ItemStack result = item.copy();
            EnchantmentHelper.setEnchantments(result, EnchantmentHelper.getEnchantmentsForCrafting(result).withAddedEnchantment(entry.getKey(), entry.getValue()));
            
            inv.setItem(0, ItemStack.EMPTY);
            inv.setItem(1, ItemStack.EMPTY);
            inv.setItem(2, result);
        });
    }
}
package com.slimefun.fabric;

import com.slimefun.fabric.crafting.Ingredient;
import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.MachineContainer;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Called by Electric after regulator, capacitor, frozen and addon checks. True bills one tick. */
public final class GalactifunMachines {
    private static final String ELECTROLYZER = "GF_ELECTROLYZER";
    private static final String REACTOR = "GF_CHEMICAL_REACTOR";
    private static final String FILLER = "GF_OXYGEN_FILLER";
    private static final String OXYGEN = "GF_ATMOSPHERIC_GAS_OXYGEN";

    private GalactifunMachines() {}

    public static boolean handles(String id) {
        return switch (id) {
            case GalactifunAssembly.TABLE, ELECTROLYZER, REACTOR, FILLER -> true;
            default -> false;
        };
    }

    public static boolean tick(SlimefunStorage storage, String key, String id) {
        if (GalactifunAssembly.TABLE.equals(id)) {
            int capacity = Electric.machine(id).capacity();
            if (storage.charge(key) >= capacity) return false;
            storage.setCharge(key, capacity);
            return true;
        }
        MachineContainer inventory = new MachineContainer(storage, key);
        if (FILLER.equals(id)) return fill(inventory);
        CompoundTag state = storage.machineState(key);
        boolean worked = process(inventory, state, REACTOR.equals(id));
        storage.touchMachines();
        return worked;
    }

    private static boolean fill(MachineContainer inv) {
        for (int slot = 0; slot < 2; slot++) {
            ItemStack suit = inv.getItem(slot);
            int capacity = GalactifunMechanics.oxygenCapacity(suit);
            if (capacity <= 0 || suit.getCount() != 1) continue;
            int current = GalactifunMechanics.oxygen(suit);
            if (current == capacity) {
                if (output(inv, List.of(suit))) inv.setItem(slot, ItemStack.EMPTY);
                return false;
            }
            if (!OXYGEN.equals(SlimefunItems.idOf(inv.getItem(1 - slot)))) continue;
            if (GalactifunMechanics.setOxygen(suit, current + 1) != current + 1) return false;
            inv.removeItem(1 - slot, 1);
            if (current + 1 == capacity && output(inv, List.of(suit))) suit = ItemStack.EMPTY;
            inv.setItem(slot, suit);
            return true;
        }
        return false;
    }

    // InfinityLib MachineBlock.addRecipe takes OUTPUT first. The seven synthesis recipes
    // in BaseItems are exactly the inverse of Electrolyzer's non-dust conversions.
    private static boolean process(MachineContainer inv, CompoundTag state, boolean reverse) {
        ItemStack first = inv.getItem(0), second = inv.getItem(1);
        if (!first.isEmpty() || !second.isEmpty()) {
            for (var recipe : Electric.recipesFor(ELECTROLYZER)) {
                String source = recipe.in().getFirst().sfId();
                if (reverse && ("GF_MOON_DUST".equals(source) || "GF_MARS_DUST".equals(source))) continue;
                List<Ingredient> inputs = reverse ? recipe.out() : recipe.in();
                int slot = match(inputs, first, second) ? 0 : match(inputs, second, first) ? 1 : -1;
                if (slot < 0) continue;
                String operation = source == null ? recipe.in().getFirst().item().toString() : source;
                int ticks = recipe.seconds() * 2;
                int progress = operation.equals(state.getStringOr("gf_operation", ""))
                        ? state.getIntOr("progress", 0) : 0;
                state.putString("gf_operation", operation);
                state.putInt("progress_max", ticks);
                if (progress + 1 < ticks) {
                    state.putInt("progress", progress + 1);
                    return true;
                }
                List<Ingredient> outputs = reverse ? recipe.in() : recipe.out();
                if (!output(inv, outputs.stream().map(Ingredient::stack).toList())) return false;
                inv.removeItem(slot, inputs.getFirst().count());
                if (inputs.size() == 2) inv.removeItem(1 - slot, inputs.getLast().count());
                state.putInt("progress", 0);
                return true;
            }
        }
        state.remove("gf_operation");
        state.putInt("progress", 0);
        return false;
    }

    private static boolean match(List<Ingredient> inputs, ItemStack a, ItemStack b) {
        return inputs.getFirst().matches(a) && (inputs.size() == 1 || inputs.getLast().matches(b));
    }

    /** Plan the complete batch on detached stacks before changing any inventory slot. */
    private static boolean output(MachineContainer inv, List<ItemStack> products) {
        ItemStack[] slots = new ItemStack[6];
        for (int i = 0; i < slots.length; i++) slots[i] = inv.getItem(i + 2);
        for (ItemStack product : products) {
            int remaining = product.getCount();
            for (ItemStack stack : slots) {
                if (!ItemStack.isSameItemSameComponents(stack, product)) continue;
                int n = Math.min(remaining, stack.getMaxStackSize() - stack.getCount());
                stack.grow(n);
                remaining -= n;
            }
            for (int i = 0; remaining > 0 && i < slots.length; i++) {
                if (!slots[i].isEmpty()) continue;
                int n = Math.min(remaining, product.getMaxStackSize());
                slots[i] = product.copyWithCount(n);
                remaining -= n;
            }
            if (remaining > 0) return false;
        }
        for (int i = 0; i < slots.length; i++) inv.setItem(i + 2, slots[i]);
        return true;
    }
}

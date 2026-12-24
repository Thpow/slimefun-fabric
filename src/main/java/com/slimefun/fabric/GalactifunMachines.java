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
    private static final int REACTOR_OUTPUT_TICKS = 20;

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
        boolean worked = REACTOR.equals(id) ? react(inventory, state) : electrolyze(inventory, state);
        storage.touchMachines();
        return worked;
    }

    // upstream OxygenFiller.addOxygen: energy-only — NO canister is consumed;
    // each slimefun tick adds processingSpeed oxygen to the suit and full suits
    // are pushed to the output. (The port previously invented a canister cost
    // of one OXYGEN item per oxygen unit, making a full suit cost 3600 items.)
    private static boolean fill(MachineContainer inv) {
        int speed = Math.max(1, Electric.machine(FILLER).speed());
        for (int slot = 0; slot < 2; slot++) {
            ItemStack suit = inv.getItem(slot);
            int capacity = GalactifunMechanics.oxygenCapacity(suit);
            if (capacity <= 0 || suit.getCount() != 1) continue;
            int current = GalactifunMechanics.oxygen(suit);
            if (current >= capacity) {
                if (output(inv, List.of(suit))) inv.setItem(slot, ItemStack.EMPTY);
                return false;
            }
            int next = GalactifunMechanics.setOxygen(suit, current + speed);
            if (next <= current) return false;
            if (next >= capacity && output(inv, List.of(suit))) suit = ItemStack.EMPTY;
            inv.setItem(slot, suit);
            return true;
        }
        return false;
    }

    private static boolean electrolyze(MachineContainer inv, CompoundTag state) {
        var recipes = Electric.recipesFor(ELECTROLYZER);
        int active = state.getIntOr("gf_recipe", -1);
        if (active >= 0) {
            if (active >= recipes.size()) {
                clearOperation(state);
                return false;
            }
            Electric.MRecipe recipe = recipes.get(active);
            int ticks = recipe.seconds() * 2;
            int progress = state.getIntOr("progress", 0) + 1;
            state.putInt("progress_max", ticks);
            if (progress < ticks) {
                state.putInt("progress", progress);
                return true;
            }
            state.putInt("progress", ticks);
            // upstream AContainer.findNextRecipe: inputs are consumed when the
            // operation STARTS, so completion only pushes the pre-validated
            // outputs (retried each tick while output slots are blocked)
            if (!output(inv, recipe.out().stream().map(Ingredient::stack).toList())) return false;
            clearOperation(state);
            return true;
        }

        for (int i = 0; i < recipes.size(); i++) {
            Electric.MRecipe recipe = recipes.get(i);
            if (recipe.in().size() != 1) continue;
            Ingredient input = recipe.in().getFirst();
            int slot = inputSlot(inv, input);
            if (slot < 0) continue;
            List<ItemStack> products = recipe.out().stream().map(Ingredient::stack).toList();
            // upstream AContainer.findNextRecipe: output fit is checked before
            // starting and inputs are consumed immediately (consumeItem)
            inv.removeItem(slot, input.count());
            state.putInt("gf_recipe", i);
            state.putInt("progress", 1);
            state.putInt("progress_max", recipe.seconds() * 2);
            return true;
        }
        clearOperation(state);
        return false;
    }

    // InfinityLib MachineBlock.addRecipe takes OUTPUT first. The seven synthesis recipes
    // in BaseItems are exactly the inverse of Electrolyzer's non-dust conversions.
    private static boolean react(MachineContainer inv, CompoundTag state) {
        clearOperation(state);
        // upstream MachineBlock: no valid inputs means the machine does not even
        // start its busy phase — invalid input must return false immediately.
        Electric.MRecipe matched = null;
        for (var recipe : Electric.recipesFor(ELECTROLYZER)) {
            String source = recipe.in().getFirst().sfId();
            if ("GF_MOON_DUST".equals(source) || "GF_MARS_DUST".equals(source)) continue;
            if (hasAll(inv, recipe.out())) {
                matched = recipe;
                break;
            }
        }
        if (matched == null) {
            state.putInt("gf_reactor_phase", 0);
            return false;
        }
        int phase = state.getIntOr("gf_reactor_phase", 0) + 1;
        if (phase < REACTOR_OUTPUT_TICKS) {
            state.putInt("gf_reactor_phase", phase);
            return true;
        }
        state.putInt("gf_reactor_phase", 0);
        ItemStack product = matched.in().getFirst().stack();
        if (!pushPartial(inv, product)) return false;
        for (Ingredient input : matched.out()) consume(inv, input);
        return true;
    }

    private static void clearOperation(CompoundTag state) {
        state.remove("gf_recipe");
        state.remove("gf_operation");
        state.remove("progress");
        state.remove("progress_max");
    }

    private static int inputSlot(MachineContainer inv, Ingredient input) {
        for (int slot = 0; slot < 2; slot++) {
            if (input.matches(inv.getItem(slot))) return slot;
        }
        return -1;
    }

    private static boolean hasAll(MachineContainer inv, List<Ingredient> inputs) {
        for (Ingredient input : inputs) {
            int available = 0;
            for (int slot = 0; slot < 2; slot++) {
                ItemStack stack = inv.getItem(slot);
                if (input.matchesIgnoreCount(stack)) available += stack.getCount();
            }
            if (available < input.count()) return false;
        }
        return true;
    }

    private static void consume(MachineContainer inv, Ingredient input) {
        int remaining = input.count();
        for (int slot = 0; slot < 2 && remaining > 0; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (!input.matchesIgnoreCount(stack)) continue;
            int amount = Math.min(remaining, stack.getCount());
            inv.removeItem(slot, amount);
            remaining -= amount;
        }
    }

    private static boolean pushPartial(MachineContainer inv, ItemStack product) {
        ItemStack remaining = product.copy();
        for (int slot = 2; slot < 8 && !remaining.isEmpty(); slot++) {
            ItemStack current = inv.getItem(slot);
            if (current.isEmpty() || !ItemStack.isSameItemSameComponents(current, remaining)) continue;
            int amount = Math.min(remaining.getCount(), current.getMaxStackSize() - current.getCount());
            if (amount <= 0) continue;
            current.grow(amount);
            inv.setItem(slot, current);
            remaining.shrink(amount);
        }
        for (int slot = 2; slot < 8 && !remaining.isEmpty(); slot++) {
            if (!inv.getItem(slot).isEmpty()) continue;
            int amount = Math.min(remaining.getCount(), remaining.getMaxStackSize());
            inv.setItem(slot, remaining.copyWithCount(amount));
            remaining.shrink(amount);
        }
        return remaining.getCount() < product.getCount();
    }

    private static boolean canOutput(MachineContainer inv, List<ItemStack> products) {
        return planOutput(inv, products) != null;
    }

    /** Plan the complete batch on detached stacks before changing any inventory slot. */
    private static boolean output(MachineContainer inv, List<ItemStack> products) {
        ItemStack[] slots = planOutput(inv, products);
        if (slots == null) return false;
        for (int i = 0; i < slots.length; i++) inv.setItem(i + 2, slots[i]);
        return true;
    }

    private static ItemStack[] planOutput(MachineContainer inv, List<ItemStack> products) {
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
            if (remaining > 0) return null;
        }
        return slots;
    }
}

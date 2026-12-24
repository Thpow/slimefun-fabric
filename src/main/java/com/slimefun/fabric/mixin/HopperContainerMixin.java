package com.slimefun.fabric.mixin;

import com.slimefun.fabric.FluffyMachinesMechanics;
import com.slimefun.fabric.SlimefunBlocks;
import com.slimefun.fabric.SlimefunStorage;
import com.slimefun.fabric.electric.AutoCrafters;
import com.slimefun.fabric.electric.Electric;
import com.slimefun.fabric.electric.FluffyElectric;
import com.slimefun.fabric.electric.MachineContainer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Exposes slimefun machine inventories to hoppers/dispensers: vanilla's
 * container lookup misses state-backed blocks, so we substitute a
 * WorldlyContainer view over machineState (or the smart port's lists).
 */
@Mixin(HopperBlockEntity.class)
public abstract class HopperContainerMixin {

    @Inject(method = "getContainerAt", at = @At("RETURN"), cancellable = true)
    private static void slimefun$machineContainer(Level level, BlockPos pos,
            CallbackInfoReturnable<Container> cir) {
        String id = SlimefunBlocks.idAt(level, pos);
        boolean fluffyMachine = FluffyElectric.owns(id) || FluffyMachinesMechanics.isBarrel(id);
        // FluffyMachines carriers such as smoker and blast furnace are vanilla containers
        if (id == null || cir.getReturnValue() != null && !fluffyMachine) {
            return;
        }
        SlimefunStorage st = SlimefunStorage.get(level.getServer());
        String key = level.dimension().identifier().toString() + ";" + pos.getX()
                + ";" + pos.getY() + ";" + pos.getZ();
        if ("CRAFTER_SMART_PORT".equals(id)) {
            cir.setReturnValue(new AutoCrafters.PortContainer(st, key));
        } else if (Electric.machine(id) != null || fluffyMachine) {
            // SF4 NotHopperable: these machines refuse hopper inserts
            boolean insertable = switch (id) {
                case "AUTO_BREWER", "AUTO_DRIER", "ELECTRIC_INGOT_PULVERIZER",
                        "ELECTRIC_FURNACE", "ELECTRIC_FURNACE_2", "ELECTRIC_FURNACE_3",
                        "ELECTRIC_ORE_GRINDER", "ELECTRIC_ORE_GRINDER_2",
                        "ELECTRIC_ORE_GRINDER_3", "ELECTRIC_SMELTERY",
                        "ELECTRIC_SMELTERY_2" -> false;
                default -> true;
            };
            cir.setReturnValue(new MachineContainer(st, key, insertable));
        }
    }

    // hoppers pull through getSourceContainer, which skips the public getContainerAt
    @Inject(method = "getSourceContainer", at = @At("RETURN"), cancellable = true)
    private static void slimefun$fluffySource(Level level, Hopper hopper, BlockPos pos,
            BlockState blockState, CallbackInfoReturnable<Container> cir) {
        String id = SlimefunBlocks.idAt(level, pos);
        if (id != null && (FluffyElectric.owns(id) || FluffyMachinesMechanics.isBarrel(id)
                || "ADVANCED_CHARGING_BENCH".equals(id)
                || "ELECTRIC_DUST_FABRICATOR".equals(id) || "ELECTRIC_DUST_RECYCLER".equals(id))) {
            String key = level.dimension().identifier().toString() + ";" + pos.getX()
                    + ";" + pos.getY() + ";" + pos.getZ();
            cir.setReturnValue(MachineContainer.forHopperSource(
                    SlimefunStorage.get(level.getServer()), key));
        }
    }
}

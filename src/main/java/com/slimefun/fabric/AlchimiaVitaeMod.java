package com.slimefun.fabric;

import com.slimepowered.slimefun4.api.Slimefun;
import com.slimepowered.slimefun4.api.init.BlockInit;
import com.slimepowered.slimefun4.api.init.ItemInit;
import com.slimepowered.slimefun4.api.managers.RecipeManager;
import com.slimepowered.slimefun4.fabric.FabricModInitializer;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLInterModCommsEvent;
import net.minecraftforge.registries.RegistryEvent;

@Mod(AlchimiaVitaeMod.MOD_ID)
public class AlchimiaVitaeMod implements ModInitializer {
    public static final String MOD_ID = "alchimiavitae";

    @Override
    public void onInitializeMod() {
        BlockInit.init();
        ItemInit.init();
        RecipeManager.registerRecipes();
    }

    @Override
    public void onInitializePost(FMLCommonSetupEvent event) {
        // Post-initialization code
    }
}
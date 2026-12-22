package com.slimefun.fabric.addons.claytech;

import com.slimefun.fabric.SlimefunAddon;
import com.slimefun.fabric.mechanics.Mechanics;
import com.slimefun.fabric.utils.SlimefunUtils;
import net.fabricmc.api.ModInitializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public class ClayTechRocketsAddon implements ModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClayTechRocketsAddon.class);
    
    public static final String ADDON_ID = "claytech";
    
    // Rocket launch mechanic key
    public static final String ROCKET_LAUNCH_MECHANIC = "rocket_launch";
    
    // Oxygen tank NBT key
    private static final String OXYGEN_KEY = "Oxygen";
    private static final int MAX_OXYGEN = 1000;
    private static final int OXYGEN_CONSUMPTION_PER_SECOND = 1;
    
    // Space dimension keys
    public static final ResourceKey<Level> SPACE_STATION_DIM = ResourceKey.create(
        net.minecraft.core.registries.Registries.DIMENSION, 
        new ResourceLocation("claytech", "space_station")
    );
    public static final ResourceKey<Level> MOON_DIM = ResourceKey.create(
        net.minecraft.core.registries.Registries.DIMENSION, 
        new ResourceLocation("claytech", "moon")
    );
    public static final ResourceKey<Level> MARS_DIM = ResourceKey.create(
        net.minecraft.core.registries.Registries.DIMENSION, 
        new ResourceLocation("claytech", "mars")
    );
    
    // Track players in space for oxygen consumption
    private static final Map<UUID, Long> lastOxygenTick = new HashMap<>();
    
    @Override
    public void onInitialize() {
        LOGGER.info("Initializing ClayTech Rockets addon");
        
        // Register custom rocket launch mechanic
        Mechanics.registerCustomMechanic(ROCKET_LAUNCH_MECHANIC, this::handleRocketLaunch);
        
        // Register oxygen consumption tick handler
        // Note: In production, this would use a server tick event listener
        // For now, we register the mechanic that handles armor tick
        Mechanics.registerArmorTickHandler(this::handleSpaceArmorTick);
    }
    
    private InteractionResult handleRocketLaunch(ServerPlayer player, InteractionHand hand, BlockHitResult hitResult) {
        ItemStack heldItem = player.getItemInHand(hand);
        BlockPos controllerPos = hitResult.getBlockPos();
        Level level = player.level();
        
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.PASS;
        }
        
        // Check if held item is a rocket
        String rocketId = SlimefunUtils.getSlimefunId(heldItem);
        if (rocketId == null || !rocketId.startsWith("claytech:rocket_")) {
            player.sendSystemMessage(Component.literal("§cYou must hold a valid rocket!"));
            return InteractionResult.FAIL;
        }
        
        // Verify launch pad structure
        if (!verifyLaunchPad(serverLevel, controllerPos)) {
            player.sendSystemMessage(Component.literal("§cInvalid launch pad structure! Requires 3x3 launch pads with controller at center."));
            return InteractionResult.FAIL;
        }
        
        // Check fuel in controller block entity (simplified - would use block entity in full impl)
        // For now, check player inventory for fuel
        int fuelAmount = countItem(player, "claytech:rocket_fuel");
        int requiredFuel = getRequiredFuel(rocketId);
        if (fuelAmount < requiredFuel) {
            player.sendSystemMessage(Component.literal("§cInsufficient rocket fuel! Required: " + requiredFuel));
            return InteractionResult.FAIL;
        }
        
        // Check oxygen tank
        ItemStack oxygenTank = findItem(player, "claytech:oxygen_tank");
        if (oxygenTank.isEmpty()) {
            player.sendSystemMessage(Component.literal("§cNo oxygen tank found in inventory!"));
            return InteractionResult.FAIL;
        }
        int oxygen = getOxygen(oxygenTank);
        if (oxygen < 500) {
            player.sendSystemMessage(Component.literal("§cOxygen tank too low! Minimum 500 required."));
            return InteractionResult.FAIL;
        }
        
        // Consume resources
        consumeItem(player, "claytech:rocket_fuel", requiredFuel);
        consumeOxygen(oxygenTank, 100); // Launch consumes 100 oxygen
        
        // Determine destination
        ResourceKey<Level> destinationDim = getDestinationDimension(rocketId);
        if (destinationDim == null) {
            player.sendSystemMessage(Component.literal("§cUnknown rocket tier!"));
            return InteractionResult.FAIL;
        }
        
        // Launch sequence
        player.sendSystemMessage(Component.literal("§aLaunch sequence initiated... 3"));
        playLaunchSound(serverLevel, controllerPos);
        
        // Schedule teleport after countdown (simplified - would use proper scheduler)
        serverLevel.getServer().execute(() -> {
            try {
                Thread.sleep(3000); // 3 second countdown
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            
            // Teleport player to destination dimension
            teleportToDimension(player, destinationDim);
            
            // Consume rocket (single use)
            heldItem.shrink(1);
        });
        
        return InteractionResult.SUCCESS;
    }
    
    private boolean verifyLaunchPad(ServerLevel level, BlockPos controllerPos) {
        // Check 3x3 pattern: launch pads around controller
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x == 0 && z == 0) continue; // Center is controller
                BlockPos pos = controllerPos.offset(x, 0, z);
                BlockState state = level.getBlockState(pos);
                String blockId = SlimefunUtils.getSlimefunId(state.getBlock().asItem().getDefaultInstance());
                if (!"claytech:launch_pad".equals(blockId)) {
                    return false;
                }
            }
        }
        // Check controller block
        BlockState centerState = level.getBlockState(controllerPos);
        String centerId = SlimefunUtils.getSlimefunId(centerState.getBlock().asItem().getDefaultInstance());
        return "claytech:rocket_launch_controller".equals(centerId);
    }
    
    private int getRequiredFuel(String rocketId) {
        return switch (rocketId) {
            case "claytech:rocket_tier1" -> 10;
            case "claytech:rocket_tier2" -> 20;
            case "claytech:rocket_tier3" -> 50;
            default -> 10;
        };
    }
    
    private ResourceKey<Level> getDestinationDimension(String rocketId) {
        return switch (rocketId) {
            case "claytech:rocket_tier1" -> SPACE_STATION_DIM;
            case "claytech:rocket_tier2" -> MOON_DIM;
            case "claytech:rocket_tier3" -> MARS_DIM;
            default -> null;
        };
    }
    
    private void teleportToDimension(ServerPlayer player, ResourceKey<Level> dimension) {
        ServerLevel targetLevel = player.getServer().getLevel(dimension);
        if (targetLevel == null) {
            player.sendSystemMessage(Component.literal("§cDestination dimension not found!"));
            return;
        }
        
        // Find safe spawn position (simplified - would use dimension-specific logic)
        BlockPos spawnPos = targetLevel.getSharedSpawnPos();
        player.teleportTo(targetLevel, spawnPos.getX(), spawnPos.getY() + 2, spawnPos.getZ(), 
            player.getYRot(), player.getXRot());
        
        player.sendSystemMessage(Component.literal("§aWelcome to " + dimension.location().getPath() + "!"));
        
        // Apply space effects (would add potion effects for gravity, etc.)
    }
    
    private void playLaunchSound(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos.getX(), pos.getY(), pos.getZ(), 
            SoundEvents.ROCKET_LAUNCH, SoundSource.BLOCKS, 2.0f, 1.0f);
    }
    
    private int countItem(Player player, String itemId) {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            String id = SlimefunUtils.getSlimefunId(stack);
            if (itemId.equals(id)) {
                count += stack.getCount();
            }
        }
        return count;
    }
    
    private ItemStack findItem(Player player, String itemId) {
        for (ItemStack stack : player.getInventory().items) {
            String id = SlimefunUtils.getSlimefunId(stack);
            if (itemId.equals(id)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
    
    private void consumeItem(Player player, String itemId, int amount) {
        int remaining = amount;
        for (int i = 0; i < player.getInventory().getContainerSize() && remaining > 0; i++) {
            ItemStack stack = player.getInventory().getItem(i);
            String id = SlimefunUtils.getSlimefunId(stack);
            if (itemId.equals(id)) {
                int toRemove = Math.min(stack.getCount(), remaining);
                stack.shrink(toRemove);
                remaining -= toRemove;
            }
        }
    }
    
    private int getOxygen(ItemStack tank) {
        CompoundTag tag = tank.getOrCreateTag();
        return tag.getInt(OXYGEN_KEY);
    }
    
    private void consumeOxygen(ItemStack tank, int amount) {
        CompoundTag tag = tank.getOrCreateTag();
        int current = tag.getInt(OXYGEN_KEY);
        tag.putInt(OXYGEN_KEY, Math.max(0, current - amount));
    }
    
    private void handleSpaceArmorTick(ServerPlayer player) {
        // Check if player is in a space dimension
        ResourceKey<Level> dim = player.level().dimension();
        boolean inSpace = dim.equals(SPACE_STATION_DIM) || dim.equals(MOON_DIM) || dim.equals(MARS_DIM);
        
        if (!inSpace) {
            return;
        }
        
        // Check for full space suit
        boolean hasHelmet = isSpaceArmor(player.getItemBySlot(EquipmentSlot.HEAD), "claytech:space_helmet");
        boolean hasChestplate = isSpaceArmor(player.getItemBySlot(EquipmentSlot.CHEST), "claytech:space_chestplate");
        boolean hasLeggings = isSpaceArmor(player.getItemBySlot(EquipmentSlot.LEGS), "claytech:space_leggings");
        boolean hasBoots = isSpaceArmor(player.getItemBySlot(EquipmentSlot.FEET), "claytech:space_boots");
        
        if (!(hasHelmet && hasChestplate && hasLeggings && hasBoots)) {
            // Player not wearing full suit - apply damage
            player.hurt(player.level().damageSources().generic(), 2.0f);
            player.sendSystemMessage(Component.literal("§cSpace suit incomplete! Taking vacuum damage."));
            return;
        }
        
        // Consume oxygen from tank in inventory
        ItemStack oxygenTank = findItem(player, "claytech:oxygen_tank");
        if (oxygenTank.isEmpty()) {
            player.hurt(player.level().damageSources().generic(), 4.0f);
            player.sendSystemMessage(Component.literal("§cNo oxygen tank! Suffocating..."));
            return;
        }
        
        UUID playerId = player.getUUID();
        long now = System.currentTimeMillis();
        Long lastTick = lastOxygenTick.get(playerId);
        
        if (lastTick == null || now - lastTick >= 1000) { // Once per second
            lastOxygenTick.put(playerId, now);
            int oxygen = getOxygen(oxygenTank);
            if (oxygen <= 0) {
                player.hurt(player.level().damageSources().generic(), 4.0f);
                player.sendSystemMessage(Component.literal("§cOxygen depleted! Suffocating..."));
            } else {
                consumeOxygen(oxygenTank, OXYGEN_CONSUMPTION_PER_SECOND);
                // Update tank display (would refresh tooltip in real impl)
            }
        }
        
        // Grant benefits: no fall damage, slow falling in space
        player.getAbilities().mayfly = true; // Creative-like flight in zero-g
    }
    
    private boolean isSpaceArmor(ItemStack stack, String expectedId) {
        if (stack.isEmpty()) return false;
        String id = SlimefunUtils.getSlimefunId(stack);
        return expectedId.equals(id);
    }
}
package com.slimefun.fabric.item;

import com.slimefun.fabric.SlimefunItems;
import com.slimefun.fabric.SlimefunMod;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;

public final class ItemStackNbt {
    private ItemStackNbt() {}

    private static RegistryOps<Tag> ops() {
        return Objects.requireNonNull(SlimefunItems.registryAccess, "Server registries are not initialized")
                .createSerializationContext(NbtOps.INSTANCE);
    }

    public static Optional<CompoundTag> encode(ItemStack stack) {
        return ItemStack.OPTIONAL_CODEC.encodeStart(ops(), stack)
                .ifError(error -> SlimefunMod.LOGGER.warn("Could not encode stored item: {}", error.message()))
                .result()
                .flatMap(Tag::asCompound);
    }

    public static Optional<ItemStack> decode(Tag tag) {
        return ItemStack.OPTIONAL_CODEC.parse(ops(), tag)
                .ifError(error -> SlimefunMod.LOGGER.warn("Could not decode stored item: {}", error.message()))
                .result();
    }
}

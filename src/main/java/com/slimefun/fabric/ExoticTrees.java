package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * ExoticGarden fruit trees (upstream Tree.java / PlantsListener.java /
 * schematics/Schematic.java).
 *
 * <p>Bonemealing an exotic sapling pastes the tree's schematic instead of
 * vanilla oak growth: legacy format parsed exactly like upstream parseId
 * (17=logs, 18=leaves, 144/-112=skull fruit positions). Only replaceable or
 * air blocks are overwritten. 25% of leaf positions are tagged with the
 * sapling id; skull positions receive the fruit item's texture and are tagged
 * with the fruit id. Right-clicking a tagged fruit skull harvests it: the
 * fruit item drops and the skull is removed.
 *
 * <p>Deviations: (1) growth triggers on bonemeal use only — fabric has no
 * StructureGrowEvent and a sapling mixin is not yet wired, so natural growth
 * still produces a vanilla oak tree; (2) leaf decay does not drop fruit —
 * breaking a tagged leaf simply breaks.
 */
public final class ExoticTrees implements ModInitializer {

    private static final Map<String, Schematic> SCHEMATICS = new HashMap<>();

    private record Schematic(short width, short height, short length, byte[] blocks, byte[] data) {
        static Schematic load(String fruitId) {
            String path = "/slimefun/schematics/" + fruitId + "_TREE.schematic";
            try (InputStream in = ExoticTrees.class.getResourceAsStream(path)) {
                if (in == null) {
                    return null;
                }
                CompoundTag nbt = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
                return new Schematic(
                        nbt.getShortOr("Width", (short) 0),
                        nbt.getShortOr("Height", (short) 0),
                        nbt.getShortOr("Length", (short) 0),
                        nbt.getByteArray("Blocks").orElse(new byte[0]),
                        nbt.getByteArray("Data").orElse(new byte[0]));
            } catch (Exception e) {
                return null;
            }
        }
    }

    /** upstream parseId: legacy numeric block ids. */
    private static net.minecraft.world.level.block.Block parseId(int blockId, int blockData) {
        switch (blockId) {
            case 6 -> {
                return switch (blockData) {
                    case 1 -> Blocks.SPRUCE_SAPLING;
                    case 2 -> Blocks.BIRCH_SAPLING;
                    case 3 -> Blocks.JUNGLE_SAPLING;
                    case 4 -> Blocks.ACACIA_SAPLING;
                    case 5 -> Blocks.DARK_OAK_SAPLING;
                    default -> Blocks.OAK_SAPLING;
                };
            }
            case 17 -> {
                return switch (blockData % 4) {
                    case 1 -> Blocks.SPRUCE_LOG;
                    case 2 -> Blocks.BIRCH_LOG;
                    case 3 -> Blocks.JUNGLE_LOG;
                    default -> Blocks.OAK_LOG;
                };
            }
            case 18 -> {
                return switch (blockData % 4) {
                    case 1 -> Blocks.SPRUCE_LEAVES;
                    case 2 -> Blocks.BIRCH_LEAVES;
                    case 3 -> Blocks.JUNGLE_LEAVES;
                    default -> Blocks.OAK_LEAVES;
                };
            }
            case 161 -> {
                return blockData % 4 == 1 ? Blocks.DARK_OAK_LEAVES : Blocks.ACACIA_LEAVES;
            }
            case 162 -> {
                return blockData % 4 == 1 ? Blocks.DARK_OAK_LOG : Blocks.ACACIA_LOG;
            }
            case 144 -> {
                return Blocks.PLAYER_HEAD;
            }
            default -> {
                return null;
            }
        }
    }

    /** fruit id from a tracked sapling id (X_SAPLING -> X). */
    private static String fruitFor(String saplingId) {
        if (saplingId == null || !saplingId.endsWith("_SAPLING")) {
            return null;
        }
        String fruit = saplingId.substring(0, saplingId.length() - "_SAPLING".length());
        return SCHEMATICS.containsKey(fruit) || Schematic.load(fruit) != null ? fruit : null;
    }

    /** upstream Schematic.pasteSchematic. */
    static boolean paste(ServerLevel level, BlockPos origin, String fruitId) {
        Schematic schem = SCHEMATICS.computeIfAbsent(fruitId, f -> {
            Schematic loaded = Schematic.load(f);
            return loaded == null ? new Schematic((short) -1, (short) 0, (short) 0, new byte[0], new byte[0]) : loaded;
        });
        if (schem.width() <= 0) {
            return false;
        }
        SlimefunStorage storage = SlimefunStorage.get(level.getServer());
        String dim = level.dimension().identifier().toString();
        String saplingId = fruitId + "_SAPLING";
        for (int x = 0; x < schem.width(); x++) {
            for (int y = 0; y < schem.height(); y++) {
                for (int z = 0; z < schem.length(); z++) {
                    int index = y * schem.width() * schem.length() + z * schem.width() + x;
                    if (index >= schem.blocks().length) {
                        continue;
                    }
                    int rawId = schem.blocks()[index] & 0xFF;
                    if (rawId == 0) {
                        continue;
                    }
                    int blockX = x + origin.getX() - schem.length() / 2;
                    int blockY = y + origin.getY();
                    int blockZ = z + origin.getZ() - schem.width() / 2;
                    BlockPos pos = new BlockPos(blockX, blockY, blockZ);
                    var existing = level.getBlockState(pos);
                    // upstream: only overwrite non-solid non-interactable blocks,
                    // air, or saplings
                    boolean replaceable = existing.isAir()
                            || existing.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock
                            || (!existing.isSolidRender()
                                && existing.getDestroySpeed(level, pos) >= 0
                                && existing.getDestroySpeed(level, pos) < 0.5F);
                    if (!replaceable) {
                        continue;
                    }
                    var material = parseId(rawId, schem.data()[index]);
                    if (material == null) {
                        continue;
                    }
                    level.setBlock(pos, material.defaultBlockState(), 3);
                    if (material == Blocks.PLAYER_HEAD) {
                        // fruit position: fruit-textured head tagged with the fruit id
                        ItemStack fruitStack = SlimefunItems.stack(fruitId);
                        BlockEntity be = level.getBlockEntity(pos);
                        if (be != null && !fruitStack.isEmpty()) {
                            be.applyComponentsFromItemStack(fruitStack);
                            be.setChanged();
                        }
                        storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), fruitId);
                    } else if (material.defaultBlockState().is(
                            net.minecraft.tags.BlockTags.LEAVES)) {
                        if (ThreadLocalRandom.current().nextInt(100) < 25) {
                            storage.putBlock(dim, pos.getX(), pos.getY(), pos.getZ(), saplingId);
                        }
                    }
                }
            }
        }
        return true;
    }

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            BlockPos pos = hit.getBlockPos();
            ServerLevel serverLevel = (ServerLevel) level;
            SlimefunStorage storage = SlimefunStorage.get(serverLevel.getServer());
            String dim = level.dimension().identifier().toString();
            String tracked = storage.blockId(dim, pos.getX(), pos.getY(), pos.getZ());
            if (tracked.isEmpty()) {
                return InteractionResult.PASS;
            }
            ItemStack held = player.getItemInHand(hand);

            // harvest: clicking a fruit skull drops the fruit and clears the block
            if (!tracked.endsWith("_SAPLING") && SlimefunItems.get(tracked) != null
                    && !tracked.isEmpty() && isFruitHead(tracked)) {
                if (held.is(Items.BONE_MEAL)) {
                    return InteractionResult.PASS;
                }
                serverLevel.removeBlock(pos, false);
                storage.removeBlock(dim, pos.getX(), pos.getY(), pos.getZ());
                storage.removeBlockOwner(dim, pos.getX(), pos.getY(), pos.getZ());
                net.minecraft.world.level.block.Block.popResource(serverLevel, pos,
                        SlimefunItems.stack(tracked));
                return InteractionResult.SUCCESS;
            }

            // growth: bonemeal on a tracked exotic sapling pastes the tree —
            // only when the clicked block is still an actual sapling (tree leaves
            // share the sapling tag for drop identity)
            if (tracked.endsWith("_SAPLING") && held.is(Items.BONE_MEAL)
                    && level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.SaplingBlock) {
                String fruitId = fruitFor(tracked);
                if (fruitId == null) {
                    return InteractionResult.PASS;
                }
                if (paste(serverLevel, pos, fruitId)) {
                    if (!serverPlayer.isCreative()) {
                        held.shrink(1);
                    }
                    serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                            pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 20, 1.5, 2, 1.5, 0.0);
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        });
    }

    /** fruit heads are tracked player-head items that are not saplings/bushes. */
    private static boolean isFruitHead(String id) {
        var def = SlimefunItems.get(id);
        return def != null && def.base() == Items.PLAYER_HEAD
                && !id.endsWith("_SAPLING") && !id.endsWith("_BUSH");
    }
}

package com.slimefun.fabric;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket;
import net.minecraft.network.protocol.game.ServerboundSignUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.storage.TagValueOutput;

/** Opens a private sign editor without placing a sign in the world. */
public final class SignInput {

    private record Pending(ServerLevel level, BlockPos pos, Consumer<String> callback) {}

    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private SignInput() {}

    public static void open(ServerPlayer player, String prompt, Consumer<String> callback) {
        ServerLevel level = player.level();
        BlockPos feet = player.blockPosition();
        int y = Mth.clamp(feet.getY() - 3, level.getMinY(), level.getMaxY() - 1);
        if (y >= feet.getY() - 1) {
            y = Mth.clamp(feet.getY() + 4, level.getMinY(), level.getMaxY() - 1);
        }
        BlockPos pos = new BlockPos(feet.getX(), y, feet.getZ());
        var state = Blocks.OAK_SIGN.defaultBlockState();
        var sign = new SignBlockEntity(pos, state);
        sign.setLevel(level);
        List<Component> lines = List.of(Component.empty(), Component.empty(),
                Component.literal("^^^^^^^^^^^^^^^"), Component.literal(prompt));
        SignText text = new SignText(lines, lines, DyeColor.BLACK, false);
        var data = ClientboundBlockEntityDataPacket.create(sign, (blockEntity, registries) -> {
            var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
            output.store("front_text", SignText.CODEC, text);
            return output.buildResult();
        });

        Pending previous = PENDING.put(player.getUUID(), new Pending(level, pos, callback));
        if (previous != null && !previous.pos().equals(pos)) {
            restore(player, previous);
        }
        player.connection.send(new ClientboundBlockUpdatePacket(pos, state));
        player.connection.send(data);
        player.connection.send(new ClientboundOpenSignEditorPacket(pos, SignTextSlot.FRONT));
    }

    public static boolean handleUpdate(ServerPlayer player, ServerboundSignUpdatePacket packet) {
        UUID id = player.getUUID();
        Pending pending = PENDING.get(id);
        if (pending == null || !pending.pos().equals(packet.pos()) || packet.slot() != SignTextSlot.FRONT
                || !PENDING.remove(id, pending)) {
            return false;
        }

        restore(player, pending);
        String first = packet.lines().get(0).strip();
        String second = packet.lines().get(1).strip();
        String query = first.isEmpty() ? second : second.isEmpty() ? first : first + " " + second;
        if (player.level() == pending.level() && !query.isEmpty()) {
            pending.callback().accept(query);
        }
        return true;
    }

    public static void clear(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }

    private static void restore(ServerPlayer player, Pending pending) {
        ServerLevel level = pending.level();
        BlockPos pos = pending.pos();
        if (player.level() != level || !level.hasChunkAt(pos)) {
            return;
        }
        player.connection.send(new ClientboundBlockUpdatePacket(pos, level.getBlockState(pos)));
        var blockEntity = level.getBlockEntity(pos);
        if (blockEntity != null) {
            var update = blockEntity.getUpdatePacket();
            if (update != null) {
                player.connection.send(update);
            }
        }
    }
}

package com.slimefun.fabric;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Waits for a player's next chat message (SF4 ChatInput.waitForPlayer): the
 * message is suppressed from broadcast and handed to the callback. Registered
 * from {@link SlimefunMod}.
 */
public final class ChatInput {

    private static final Map<UUID, Consumer<String>> PENDING = new ConcurrentHashMap<>();

    private ChatInput() {}

    /** Consume the player's next chat message. */
    public static void await(ServerPlayer player, Consumer<String> callback) {
        PENDING.put(player.getUUID(), callback);
    }

    public static boolean handleMessage(ServerPlayer player, String message) {
        Consumer<String> cb = PENDING.remove(player.getUUID());
        if (cb == null) {
            return true; // no pending input — let the message broadcast
        }
        String text = message.trim();
        player.level().getServer().execute(() -> {
            try {
                cb.accept(text);
            } catch (Exception e) {
                SlimefunMod.LOGGER.error("Failed to handle private chat input for {}", player.getUUID(), e);
            }
        });
        return false; // swallow the chat message
    }

    public static void drop(ServerPlayer player) {
        PENDING.remove(player.getUUID());
    }
}

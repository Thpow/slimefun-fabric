package com.slimefun.fabric.mixin;

import com.slimefun.fabric.SoundMufflerMechanics;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * SoundMuffler port of the upstream ProtocolLib packet listener
 * (SoundMufflerListener): every outgoing sound packet is checked against
 * enabled muffler blocks whose 8-block cube contains the sound's position.
 * A muffler volume of 0 cancels the packet; 1-100 re-sends it with the
 * volume overwritten to volume/100 (upstream replaces the packet volume
 * rather than scaling it).
 *
 * <p>Both packet types upstream intercepted are covered:
 * {@link ClientboundSoundPacket} (NAMED_SOUND_EFFECT, positioned sounds) and
 * {@link ClientboundSoundEntityPacket} (ENTITY_SOUND, resolved via the
 * receiving player's level).
 *
 * <p>Injected into {@code send(Packet, ChannelFutureListener)} because the
 * one-arg {@code send(Packet)} delegates to it, so this single injection
 * covers every outgoing packet on the game (and configuration) listener.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class SoundPacketMixin {

    /**
     * Muffling a partial volume cancels the original packet and sends a
     * rewritten replacement through the same {@code send} method; this guard
     * keeps the replacement from being muffled again (infinite recursion).
     */
    private static final ThreadLocal<Boolean> RESENDING = new ThreadLocal<>();

    @Inject(
            method = "send(Lnet/minecraft/network/protocol/Packet;"
                    + "Lio/netty/channel/ChannelFutureListener;)V",
            at = @At("HEAD"),
            cancellable = true)
    private void slimefun$muffleSoundPacket(Packet<?> packet,
            ChannelFutureListener listener, CallbackInfo ci) {
        if (Boolean.TRUE.equals(RESENDING.get())
                || !((Object) this instanceof ServerGamePacketListenerImpl game)
                || game.player == null) {
            return;
        }
        ServerPlayer player = game.player;
        if (packet instanceof ClientboundSoundPacket sound) {
            float volume = SoundMufflerMechanics.muffledVolume(
                    player, sound.getX(), sound.getY(), sound.getZ());
            if (volume < 0) {
                return;
            }
            ci.cancel();
            if (volume > 0) {
                resend(game, new ClientboundSoundPacket(sound.getSound(),
                        sound.getSource(), sound.getX(), sound.getY(), sound.getZ(),
                        volume, sound.getPitch(), sound.getSeed()), listener);
            }
        } else if (packet instanceof ClientboundSoundEntityPacket entitySound) {
            Entity entity = entityAt(player, entitySound.getId());
            if (entity == null) {
                return;
            }
            float volume = SoundMufflerMechanics.muffledVolume(
                    player, entity.getX(), entity.getY(), entity.getZ());
            if (volume < 0) {
                return;
            }
            ci.cancel();
            if (volume > 0) {
                resend(game, new ClientboundSoundEntityPacket(entitySound.getSound(),
                        entitySound.getSource(), entity, volume,
                        entitySound.getPitch(), entitySound.getSeed()), listener);
            }
        }
    }

    private static Entity entityAt(ServerPlayer player, int entityId) {
        try {
            ServerLevel level = player.level();
            return level == null ? null : level.getEntity(entityId);
        } catch (RuntimeException e) {
            // Entity lookups can race when send() runs off the server thread;
            // an unresolvable entity sound is left unmuffled (upstream's
            // "loc == null -> return" path).
            return null;
        }
    }

    private static void resend(ServerGamePacketListenerImpl game,
            Packet<?> replacement, ChannelFutureListener listener) {
        RESENDING.set(Boolean.TRUE);
        try {
            game.send(replacement, listener);
        } finally {
            RESENDING.remove();
        }
    }
}

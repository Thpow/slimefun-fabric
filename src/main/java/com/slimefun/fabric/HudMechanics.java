package com.slimefun.fabric;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Actionbar HUD: looking at a slimefun machine shows a live status line —
 * icon glyph (pack-supplied font bitmap, plain-text fallback otherwise),
 * machine name, and stored charge for electric machines. Raycast-only, no
 * scans, every 10 ticks per player not inside a menu.
 */
public class HudMechanics implements ModInitializer {

    private static final net.minecraft.network.chat.Style FONT =
            net.minecraft.network.chat.Style.EMPTY.withFont(
                    new net.minecraft.network.chat.FontDescription.Resource(
                            net.minecraft.resources.Identifier.parse("slimefun:gui")));

    // icon glyphs in generator order: bolt=E100, rad=E101, drop=E102, gear=E103
    private static final String BOLT = "\uE100";
    private static final String GEAR = "\uE103";

    private static int tick = 0;
    private static final Map<ServerPlayer, CachedLook> LOOKS = new WeakHashMap<>();

    private record CachedLook(String dim, Vec3 eye, Vec3 look, double range, int playerTick,
            BlockPos hit) {
    }

    @Override
    public void onInitialize() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++tick % 10 != 0) {
                return;
            }
            SlimefunStorage storage = SlimefunStorage.get(server);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                if (player.containerMenu != player.inventoryMenu) {
                    continue; // inside a GUI — the menu itself carries the info
                }
                show(storage, player);
            }
        });
    }

    private static void show(SlimefunStorage storage, ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        // rank-8 keepers read machine status at 16 blocks instead of 6
        double range = 6.0;
        try {
            if (com.slimefun.fabric.still.StillSiddhi.effectiveRank(player, storage) >= 8) {
                range = 16.0;
            }
        } catch (Throwable ignored) {
        }
        String dim = player.level().dimension().identifier().toString();
        CachedLook cached = LOOKS.get(player);
        BlockPos pos;
        if (cached != null && cached.dim().equals(dim) && cached.eye().equals(eye)
                && cached.look().equals(look) && cached.range() == range
                && player.tickCount - cached.playerTick() < 50) {
            // most players — and every leaked finished-test player — do not move
            // or turn between HUD passes. The raycast is the expensive part;
            // charge/progress below is re-read every pass so the HUD stays live;
            // after fifty ticks the raycast is refreshed in case the world changed.
            if (cached.hit() == null) {
                return;
            }
            pos = cached.hit();
        } else {
            Vec3 end = eye.add(look.scale(range));
            var hit = player.level().clip(new ClipContext(eye, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            pos = hit.getType() == HitResult.Type.BLOCK
                    ? ((net.minecraft.world.phys.BlockHitResult) hit).getBlockPos()
                    : null;
            LOOKS.put(player, new CachedLook(dim, eye, look, range, player.tickCount, pos));
            if (pos == null) {
                return;
            }
        }
        String id = storage.blockId(dim, pos.getX(), pos.getY(), pos.getZ());
        if (id == null) {
            return;
        }
        var def = SlimefunItems.get(id);
if (def == null) {
    return;
}
        String name = id;
        if (def != null) {
            try {
                name = def.name().getString();
            } catch (Throwable ignored) {
            }
        }

        var out = Component.empty();
        var cfg = com.slimefun.fabric.electric.Electric.machine(id);
        var gen = com.slimefun.fabric.electric.Electric.generator(id);
        Long cap = com.slimefun.fabric.electric.Electric.capacitorCapacity(id);
        if (cfg != null || gen != null || cap != null) {
            String key = dim + ";" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
            long charge = storage.charge(key);
            long capacity = cfg != null ? cfg.capacity() : gen != null ? gen.capacity() : cap != null ? cap : 0;
            int pct = capacity > 0 ? Math.min(100, (int) (charge * 100L / capacity)) : 0;
            out.append(Component.literal(BOLT).setStyle(FONT)).append(Component.literal(" "))
               .append(Component.literal(fmt(charge) + " / " + fmt(capacity) + " J")
                       .setStyle(net.minecraft.network.chat.Style.EMPTY.withColor(0xFFD23C)))
               .append(Component.literal("  §8·  §f" + pct + "%  §8·  §7" + name));
            // active craft: segmented progress bar (pipe chars — guaranteed in
            // the vanilla font, unlike unicode blocks)
            var st = storage.machineStateOrNull(key);
            if (st != null) {
                int prog = st.getIntOr("progress", 0);
                int progMax = st.getIntOr("progress_max", 0);
                if (prog > 0 && progMax > 0) {
                    int segs = Math.min(10, (int) (prog * 10L / progMax));
                    int ppct = Math.min(100, (int) (prog * 100L / progMax));
                    var bar = Component.literal("  §8[");
                    bar.append(Component.literal("|".repeat(segs))
                            .setStyle(net.minecraft.network.chat.Style.EMPTY.withColor(0x55FF55)));
                    bar.append(Component.literal("|".repeat(10 - segs))
                            .setStyle(net.minecraft.network.chat.Style.EMPTY.withColor(0x2A2F38)));
                    bar.append(Component.literal("§8] §a" + ppct + "%"));
                    out.append(bar);
                }
            }
        } else {
            out.append(Component.literal(GEAR).setStyle(FONT)).append(Component.literal(" "))
               .append(Component.literal("§7" + name));
        }
        player.sendSystemMessage(out, true);
    }

    private static String fmt(long v) {
        return EnergyFormat.format(v);
    }
}

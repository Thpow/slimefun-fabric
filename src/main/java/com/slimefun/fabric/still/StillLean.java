package com.slimefun.fabric.still;

import com.mojang.math.Transformation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Cosmetic layer for the rank-3 Tend flourish (design: "plants in the garden
 * lean toward the player — display rotation"). A real successful tend briefly
 * tilts the tended plant and a few of its neighbours toward the keeper.
 *
 * <p>Vanilla clients cannot rotate a placed blockstate, and the vanilla-client
 * rule forbids touching the world, so the lean is the honest overlay
 * approximation: each leaning plant gets one non-persistent
 * {@link Display.BlockDisplay} carrying a copy of its own blockstate, rotated
 * about the plant's base toward the keeper. The real block stays upright
 * underneath, so the overlay reads as a double exposure lean rather than the
 * whole plant bending — the documented deviation. The lean is a flourish
 * only: growth, drops and block state are untouched, and the siddhi switch
 * hides it without changing what tend does.
 *
 * <p>Budget: at most {@link #MAX_PER_TEND} displays spawn per tend, at most
 * {@link #MAX_ACTIVE} live per keeper, and each lives {@link #LEAN_TICKS}
 * ticks (about three seconds). Lifecycle runs inside {@link #poll}, wired
 * from StillPath's END_SERVER_TICK beside {@code StillLotus.poll} — never a
 * parallel timer. Displays override {@code shouldBeSaved()} to false, are
 * tagged to their keeper, and are discarded on expiry, switch-off, logout
 * and dimension change. Tending the same plant again refreshes its lean in
 * place rather than stacking copies.
 */
final class StillLean {

    private StillLean() {}

    static final String TAG = "sf_still_lean";
    static final String OWNER_TAG = "sf_still_lean_owner;";
    /** about three seconds — subtle, shorter than the lotus bloom is not */
    private static final int LEAN_TICKS = 60;
    /** plant scan radius around the tended block */
    private static final int SCAN_RADIUS = 3;
    /** displays spawned by one tend */
    private static final int MAX_PER_TEND = 8;
    /** total live leans one keeper may hold */
    private static final int MAX_ACTIVE = 24;
    /** the lean angle: enough to read, never a fallen crop */
    private static final float LEAN_ANGLE = (float) Math.toRadians(14.0);
    /** client-side interpolation into the lean */
    private static final int SETTLE_TICKS = 10;

    /** One leaning plant: its overlay display, home block, live tilt and age. */
    private static final class Lean {
        Display.BlockDisplay display;
        final BlockPos pos;
        Quaternionf tilt = new Quaternionf();
        int age;

        Lean(Display.BlockDisplay display, BlockPos pos) {
            this.display = display;
            this.pos = pos;
        }
    }

    private static final class Garden {
        String dim;
        final List<Lean> leans = new ArrayList<>();
    }

    private static final Map<UUID, Garden> GARDENS = new HashMap<>();

    /** The tend flourish: called from {@link StillSiddhi#tend} after a real
     *  growth tick only — never on a refused, capped or bloom click. */
    static void onTended(ServerPlayer player, ServerLevel level, BlockPos tended) {
        if (!StillVisuals.on(player, StillVisuals.Visual.LEAN)) {
            return;
        }
        // the design's petal flourish beside tend's happy-villager puff —
        // cosmetic, so it rides the same visual switch
        if (!Boolean.getBoolean("slimefun.gametest")) {
            level.sendParticles(ParticleTypes.CHERRY_LEAVES,
                    tended.getX() + 0.5, tended.getY() + 0.9, tended.getZ() + 0.5,
                    4, 0.3, 0.2, 0.3, 0.02);
        }
        String dim = level.dimension().identifier().toString();
        Garden garden = GARDENS.computeIfAbsent(player.getUUID(), id -> new Garden());
        if (garden.dim != null && !dim.equals(garden.dim)) {
            discardAll(garden);
        }
        garden.dim = dim;
        List<BlockPos> plants = new ArrayList<>();
        plants.add(tended.immutable());
        for (BlockPos p : BlockPos.betweenClosed(
                tended.offset(-SCAN_RADIUS, -1, -SCAN_RADIUS),
                tended.offset(SCAN_RADIUS, 1, SCAN_RADIUS))) {
            if (plants.size() >= MAX_PER_TEND) {
                break;
            }
            if (p.equals(tended) || !isPlant(level, p)) {
                continue;
            }
            plants.add(p.immutable());
        }
        for (BlockPos plant : plants) {
            leanOne(player, level, garden, plant);
        }
    }

    /** The same plant test {@link StillSiddhi#tend} uses: a tracked slimefun
     *  bush/plant or a vanilla bonemealable block. */
    private static boolean isPlant(ServerLevel level, BlockPos pos) {
        String sfId = com.slimefun.fabric.SlimefunBlocks.idAt(level, pos);
        if (sfId != null && (sfId.endsWith("_BUSH") || sfId.endsWith("_PLANT"))) {
            return true;
        }
        return level.getBlockState(pos).getBlock() instanceof BonemealableBlock;
    }

    private static void leanOne(ServerPlayer player, ServerLevel level,
            Garden garden, BlockPos pos) {
        // a re-tend refreshes the existing lean rather than stacking overlays
        for (Lean lean : garden.leans) {
            if (lean.pos.equals(pos)) {
                lean.age = 0;
                lean.tilt = tiltToward(pos, player);
                if (!lean.display.isAlive()) {
                    lean.display = spawnLean(player, level, pos, lean.tilt);
                } else {
                    aimAt(lean.display, lean.tilt);
                }
                return;
            }
        }
        if (garden.leans.size() >= MAX_ACTIVE) {
            return;
        }
        Lean lean = new Lean(null, pos);
        lean.tilt = tiltToward(pos, player);
        lean.display = spawnLean(player, level, pos, lean.tilt);
        garden.leans.add(lean);
    }

    private static Display.BlockDisplay spawnLean(ServerPlayer player,
            ServerLevel level, BlockPos pos, Quaternionf tilt) {
        Display.BlockDisplay display = newDisplay(level, level.getBlockState(pos));
        display.addTag(TAG);
        display.addTag(OWNER_TAG + player.getUUID());
        display.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(display);
        // spawn upright, then interpolate into the lean so the client lerps
        aimAt(display, tilt);
        return display;
    }

    /** The rotation about the plant's base toward the keeper: the up vector
     *  tilts onto the horizontal plant→keeper direction. */
    private static Quaternionf tiltToward(BlockPos pos, ServerPlayer player) {
        double dx = player.getX() - (pos.getX() + 0.5);
        double dz = player.getZ() - (pos.getZ() + 0.5);
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4) {
            dx = 0.0;
            dz = 1.0;
            len = 1.0;
        }
        // rotation axis is the horizontal perpendicular of the lean direction
        return new Quaternionf().rotateAxis(LEAN_ANGLE,
                (float) (dz / len), 0.0f, (float) (-dx / len));
    }

    private static void aimAt(Display.BlockDisplay display, Quaternionf tilt) {
        display.setTransformationInterpolationDelay(0);
        display.setTransformationInterpolationDuration(SETTLE_TICKS);
        display.setTransformation(new Transformation(
                new Vector3f(-0.5f, 0.0f, -0.5f), tilt,
                new Vector3f(1.0f, 1.0f, 1.0f), new Quaternionf()));
    }

    @SuppressWarnings("unchecked")
    private static Display.BlockDisplay newDisplay(ServerLevel level, BlockState state) {
        EntityType<Display.BlockDisplay> type = (EntityType<Display.BlockDisplay>) (EntityType<?>)
                BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("block_display"));
        Display.BlockDisplay display = new Display.BlockDisplay(type, level) {
            @Override
            public boolean shouldBeSaved() {
                return false;
            }
        };
        display.setBlockState(state);
        display.setNoGravity(true);
        display.setBillboardConstraints(Display.BillboardConstraints.FIXED);
        display.setViewRange(0.5f);
        display.setTransformation(new Transformation(
                new Vector3f(-0.5f, 0.0f, -0.5f), new Quaternionf(),
                new Vector3f(1.0f, 1.0f, 1.0f), new Quaternionf()));
        return display;
    }

    /** Per-tick pass wired from StillPath's END_SERVER_TICK: expiry, plus
     *  logout and dimension-change reaping of the keeper's leans. */
    static void poll(MinecraftServer server) {
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            online.add(player.getUUID());
        }
        GARDENS.keySet().removeIf(id -> {
            if (online.contains(id)) {
                return false;
            }
            Garden gone = GARDENS.get(id);
            if (gone != null) {
                discardAll(gone);
            }
            return true;
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Garden garden = GARDENS.get(player.getUUID());
            if (garden == null || !(player.level() instanceof ServerLevel level)) {
                continue;
            }
            if (!level.dimension().identifier().toString().equals(garden.dim)) {
                discardAll(garden);
                GARDENS.remove(player.getUUID());
                continue;
            }
            garden.leans.removeIf(lean -> {
                if (!lean.display.isAlive() || ++lean.age >= LEAN_TICKS) {
                    lean.display.discard();
                    return true;
                }
                return false;
            });
        }
    }

    /** Switch-off teardown: hide the keeper's live leans immediately. */
    static void clearForSwitch(ServerPlayer player) {
        Garden garden = GARDENS.remove(player.getUUID());
        if (garden != null) {
            discardAll(garden);
        }
    }

    private static void discardAll(Garden garden) {
        for (Lean lean : garden.leans) {
            lean.display.discard();
        }
        garden.leans.clear();
    }

    /** Test hook: discard every cosmetic entity and wipe tracking state. */
    static void resetForTests() {
        for (Garden garden : GARDENS.values()) {
            discardAll(garden);
        }
        GARDENS.clear();
    }

    /** test-visible live lean displays for one keeper, never another player's */
    static List<Display.BlockDisplay> leansForTest(UUID player) {
        Garden garden = GARDENS.get(player);
        List<Display.BlockDisplay> out = new ArrayList<>();
        if (garden == null) {
            return out;
        }
        for (Lean lean : garden.leans) {
            if (lean.display.isAlive()) {
                out.add(lean.display);
            }
        }
        return out;
    }

    /** test-visible live lean count for one keeper */
    static int leanCount(UUID player) {
        return leansForTest(player).size();
    }

    /** test-visible tilt quaternions for one keeper, same order as
     *  {@link #leansForTest} — Display exposes no transformation getter. */
    static List<Quaternionf> leanTiltsForTest(UUID player) {
        Garden garden = GARDENS.get(player);
        List<Quaternionf> out = new ArrayList<>();
        if (garden == null) {
            return out;
        }
        for (Lean lean : garden.leans) {
            if (lean.display.isAlive()) {
                out.add(new Quaternionf(lean.tilt));
            }
        }
        return out;
    }
}

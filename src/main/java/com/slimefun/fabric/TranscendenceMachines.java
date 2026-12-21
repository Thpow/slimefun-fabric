package com.slimefun.fabric;

import com.slimefun.fabric.electric.Electric;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * TranscEndence's two non-AContainer machines, plus the upstream-exact pure
 * machine logic used by the data-driven Annihilator/Cycler/Stabilizer port.
 *
 * <p>The Oscillator and Zot Overloader intentionally are not registered in
 * {@code electric.machineConfig}: their guide display recipes use those item
 * ids as RecipeTypes, and the generic electric loader would otherwise mistake
 * those display entries for real input recipes. This class therefore performs
 * their own tick and capacitor-drain logic. It must be constructed from the
 * main initializer (see the class wiring note in the pack description).
 */
public final class TranscendenceMachines implements ModInitializer {
    public static final int OSCILLATOR_CHARGE = 128;
    public static final int OSCILLATOR_CAPACITY = 512;
    public static final int ANNIHILATOR_CHARGE = 256;
    public static final int ANNIHILATOR_CAPACITY = 1024;
    public static final int CYCLER_CHARGE = 256;
    public static final int CYCLER_CAPACITY = 1024;
    public static final int STABILIZER_CHARGE = 256;
    public static final int STABILIZER_CAPACITY = 1024;
    public static final int OVERLOADER_CHARGE = 1024;
    /** The upstream code uses 2048; its item lore erroneously says 1024. */
    public static final int OVERLOADER_CAPACITY = 2048;
    public static final int ZOT_CHARGE = 1000;
    public static final int POLARIZER_AFFINITY_CHANCE = 40;
    private static final int MAX_NETWORK_SIZE = 200;
    private static final Pattern ZOT_CHARGE_LINE = Pattern.compile("Charge: (\d+)/1000");
    private static final Identifier MENU_PHASE =
            Identifier.fromNamespaceAndPath(SlimefunMod.MOD_ID, "transcendence_machine_menu");

    /** Shared across every oscillator, like QuirpOscillator's instance field. */
    private static int oscillatorDecrement = 20;

    @Override
    public void onInitialize() {
        UseBlockCallback.EVENT.addPhaseOrdering(
                MENU_PHASE, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(MENU_PHASE, (player, level, hand, hit) -> {
            if (level.isClientSide()) {
                return InteractionResult.PASS;
            }
            String id = SlimefunBlocks.idAt(level, hit.getBlockPos());
            if (!"QUIRP_OSCILLATOR".equals(id) && !"ZOT_OVERLOADER".equals(id)) {
                return InteractionResult.PASS;
            }
            if (!Researches.isUnlocked(player, id)) {
                return InteractionResult.PASS; // let the central research gate deny it
            }
            if (SlimefunItems.disabledFor(level.getServer(), id)) {
                return InteractionResult.FAIL;
            }
            String key = Electric.posKey(level.dimension().identifier().toString(), hit.getBlockPos());
            var def = SlimefunItems.get(id);
            TranscendenceMachinesMenu.open(player, key, id,
                    def != null ? def.name().getString() : id);
            return InteractionResult.FAIL;
        });
        ServerTickEvents.END_SERVER_TICK.register(TranscendenceMachines::tick);
    }

    public static String key(ServerLevel level, BlockPos pos) {
        return Electric.posKey(level.dimension().identifier().toString(), pos);
    }

    // ---------------- upstream pure logic ----------------

    /** QuirpOscillator.uniqueTick: 1 wraps to 10, otherwise decrement by one. */
    public static int nextOscillatorDecrement(int current) {
        return current == 1 ? 10 : current - 1;
    }

    /** A block tick produces only when the shared decrement is exactly ten. */
    public static boolean oscillatorProduces(int decrementAfterUniqueTick) {
        return decrementAfterUniqueTick == 10;
    }

    /** Upstream default-config chances, ordered up/down/left/right. */
    public static int[] oscillatorChances(ItemStack polarizer) {
        String id = SlimefunItems.idOf(polarizer);
        int high = POLARIZER_AFFINITY_CHANCE;
        if ("VERTICAL_POLARIZER".equals(id)) {
            return new int[] {high, high, 50 - high, 50 - high};
        }
        if ("HORIZONTAL_POLARIZER".equals(id)) {
            return new int[] {50 - high, 50 - high, high, high};
        }
        return new int[] {25, 25, 25, 25};
    }

    /** Deterministic form of QuirpOscillator.getQuirp for a roll in [0,100). */
    public static ItemStack oscillatorOutput(int roll, ItemStack polarizer) {
        int[] chances = oscillatorChances(polarizer);
        String[] ids = {"QUIRP_UP", "QUIRP_DOWN", "QUIRP_LEFT", "QUIRP_RIGHT"};
        int accrued = 0;
        for (int i = 0; i < chances.length; i++) {
            accrued += chances[i];
            if (roll < accrued) {
                return SlimefunItems.stack(ids[i]);
            }
        }
        return ItemStack.EMPTY;
    }

    /** AContainer recipe result lookup shared by tests and data validation. */
    public static ItemStack process(String machine, ItemStack first, ItemStack second,
            int availableCharge) {
        int cost = switch (machine) {
            case "QUIRP_ANNIHILATOR" -> ANNIHILATOR_CHARGE;
            case "QUIRP_CYCLER" -> CYCLER_CHARGE;
            case "STABILIZER" -> STABILIZER_CHARGE;
            default -> throw new IllegalArgumentException("Unknown machine " + machine);
        };
        if (availableCharge < cost || first.isEmpty()) {
            return ItemStack.EMPTY;
        }
        String a = SlimefunItems.idOf(first);
        String b = SlimefunItems.idOf(second);
        String out = switch (machine) {
            case "QUIRP_ANNIHILATOR" -> (("QUIRP_UP".equals(a) && "QUIRP_DOWN".equals(b))
                    || ("QUIRP_DOWN".equals(a) && "QUIRP_UP".equals(b))
                    || ("QUIRP_LEFT".equals(a) && "QUIRP_RIGHT".equals(b))
                    || ("QUIRP_RIGHT".equals(a) && "QUIRP_LEFT".equals(b))) ? "QUIRPCONDENSATE" : null;
            case "QUIRP_CYCLER" -> switch (a) {
                case "QUIRP_UP" -> "QUIRP_RIGHT";
                case "QUIRP_RIGHT" -> "QUIRP_DOWN";
                case "QUIRP_DOWN" -> "QUIRP_LEFT";
                case "QUIRP_LEFT" -> "QUIRP_UP";
                default -> null;
            };
            case "STABILIZER" -> "QUIRPCONDENSATE".equals(b) ? switch (a) {
                case "UNSTABLEINGOT" -> "UNSTABLEINGOT2";
                case "UNSTABLEINGOT2" -> "UNSTABLEINGOT3";
                case "UNSTABLEINGOT3" -> "UNSTABLEINGOT4";
                case "UNSTABLEINGOT4" -> "STABLEINGOT";
                default -> null;
            } : null;
            default -> null;
        };
        return out == null ? ItemStack.EMPTY : SlimefunItems.stack(out);
    }

    /** 1 matching-spin quirp per zot charge, otherwise 16 (upstream inpRemoveCalc). */
    public static int overloaderInputCost(String inputSpin, String zotSpin) {
        return inputSpin != null && inputSpin.equals(zotSpin) ? 1 : 16;
    }

    public static String spin(String item) {
        if (item == null) {
            return null;
        }
        for (String s : List.of("UP", "DOWN", "LEFT",

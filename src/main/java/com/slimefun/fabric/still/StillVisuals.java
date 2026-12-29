package com.slimefun.fabric.still;

import com.slimefun.fabric.SlimefunStorage;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Player switches for the Still Path's personal siddhi visuals (design: every
 * siddhi with a visual has a switch in the path menu). Each choice is stored
 * in the player's persisted still state under the {@code siddhi} compound as
 * a visible boolean keyed by {@link Visual#key()} — never item custom_data —
 * so it survives relog and reads honestly from anywhere on the server.
 *
 * <p>A switch only ever gates cosmetic presentation: particles, per-client
 * outline packets and ephemeral display entities. Passives, abilities,
 * machine state and ledger records are never gated — the cloud-step's ghost
 * footholds, the toll's effect clear and the flawless tea itself all keep
 * working while their flourish is hidden.
 */
public final class StillVisuals {

    private StillVisuals() {}

    /** One switchable visual. {@code label} and {@code lore} are the
     *  player-facing menu text; {@code rank} is noted for the menu hint only —
     *  every visual gets a switch whether or not the keeper has unlocked it. */
    public enum Visual {
        LISTEN("listen", Items.SPYGLASS, "Listen outlines", 1,
                "The glowing outlines Listen draws", "around nearby presences."),
        SITTING_MOTES("sitting_motes", Items.END_ROD, "Sitting foot motes", 1,
                "The faint motes at the feet", "during a true sitting."),
        RAKE_GLOW("rake_glow", Items.BRUSH, "Raked-line glow", 2,
                "The brief glow following", "a correct rake stroke."),
        LEAN("lean", Items.WHEAT, "Garden lean", 3,
                "The plants that briefly bow toward", "the keeper after a tend."),
        WISPS("wisps", Items.SNOWBALL, "Tea steam wisps", 4,
                "The steam curl a flawless ceremony", "leaves above the tea table."),
        LANTERN("lantern", Items.LANTERN, "Shoulder lantern", 5,
                "The sanctuary-coloured light", "orbiting the calm keeper."),
        TOLL("toll", Items.BELL, "Toll ring", 6,
                "The expanding ground ring and chime", "of a successful toll."),
        CLOUD("cloud", Items.BANNER.white(), "Cloud-step ribbons", 7,
                "The shoulder ribbons and cloud puffs.", "The air-walk itself is not switched."),
        MIRROR("mirror", Items.GLASS_PANE, "Mirror flash", 8,
                "The thin mirror disc and brief eye motes.", "The reflection itself is not switched."),
        LOTUS("lotus", Items.PINK_PETALS, "Lotus bloom", 9,
                "The walking petals and lotus", "opening beneath each stop."),
        HALO("halo", Items.END_CRYSTAL, "Radiance halo", 10,
                "The halo and motes of the high ranks.", "Calm and the powers beneath stay."),
        GAZE("gaze", Items.ENDER_EYE, "Gaze third-eye", 11,
                "The brow mote, dimming beat and trail", "of a completed gaze."),
        UNBIND("unbind", Items.END_ROD, "Unbind light column", 12,
                "The column of motes standing", "where the body is set down."),
        QUIET_SUN("quiet_sun", Items.SUNFLOWER, "Quiet Sun halo", 13,
                "The halo, sun disc, motes and chord.", "The sun's lent passives are not switched.");

        private final String key;
        private final Item icon;
        private final String label;
        private final int rank;
        private final String[] lore;

        Visual(String key, Item icon, String label, int rank, String... lore) {
            this.key = key;
            this.icon = icon;
            this.label = label;
            this.rank = rank;
            this.lore = lore;
        }

        public String key() {
            return key;
        }

        public Item icon() {
            return icon;
        }

        public String label() {
            return label;
        }

        public int rank() {
            return rank;
        }

        public String[] lore() {
            return lore;
        }
    }

    /** True while the visual is shown for this player — unset means shown. */
    public static boolean on(SlimefunStorage storage, UUID player, Visual visual) {
        if (!storage.hasStillState(player)) {
            return true;
        }
        return storage.still(player).getCompoundOrEmpty("siddhi")
                .getBooleanOr(visual.key(), true);
    }

    /** Convenience form for callers that already have the player. */
    public static boolean on(ServerPlayer player, Visual visual) {
        return on(SlimefunStorage.get(player.level().getServer()), player.getUUID(), visual);
    }

    /** Flips the switch and returns the new state. */
    public static boolean toggle(SlimefunStorage storage, UUID player, Visual visual) {
        boolean next = !on(storage, player, visual);
        set(storage, player, visual, next);
        return next;
    }

    /** Writes the switch into the persisted {@code siddhi} compound. */
    public static void set(SlimefunStorage storage, UUID player, Visual visual, boolean enabled) {
        storage.stillUpdate(player, still -> {
            var siddhi = still.getCompoundOrEmpty("siddhi");
            siddhi.putBoolean(visual.key(), enabled);
            still.put("siddhi", siddhi);
        });
    }

    /** Promptly removes the live cosmetics a switch owns, called when a
     *  player turns it off. Transient visuals — toll rings, wisps, halo
     *  particles — fade on their own and need no teardown. */
    static void clearLive(ServerPlayer player, Visual visual) {
        switch (visual) {
            case LISTEN -> StillSiddhi.clearListenGlows(player);
            case RAKE_GLOW -> StillPracticeFx.clearForSwitch(player);
            case LEAN -> StillLean.clearForSwitch(player);
            case LANTERN -> StillLantern.clearForSwitch(player);
            case CLOUD -> StillCloudVisuals.end(player.getUUID());
            case MIRROR -> StillMirrorFx.clearForSwitch(player);
            case LOTUS -> StillLotus.clearForSwitch(player);
            case HALO -> StillSeatHalo.clearForSwitch(player);
            case GAZE -> StillGazeVisuals.clearForSwitch(player);
            case UNBIND -> StillUnbindVisuals.clearForSwitch(player);
            case QUIET_SUN -> StillQuietSun.clearForSwitch(player);
            default -> {
            }
        }
    }
}

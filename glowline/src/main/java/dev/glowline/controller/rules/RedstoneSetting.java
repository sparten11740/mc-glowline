package dev.glowline.controller.rules;

import dev.glowline.strip.rules.Glow;

/**
 * What redstone does to a controller's runs (docs/plan.md 5), each setting a picture on its face's redstone page: off,
 * it does nothing; a switch lights the run while powered, or (inverted) while not; a toggle flips it at each pulse, so
 * buttons at both ends of a hall work; a dimmer sets its brightness by the signal; scenes pick one of four saved
 * settings by bands of the signal; a gauge lights the share of the run the signal says, from the controller out; and
 * each pulse sends one bright pulse along the run. Saved by name.
 */
public enum RedstoneSetting {
    OFF,
    SWITCH,
    INVERTED,
    TOGGLE,
    DIMMER,
    SCENES,
    GAUGE,
    PULSE;

    /** How many scenes a controller keeps. */
    public static final int SCENES_KEPT = 4;
    /** The strongest signal redstone gives. */
    public static final int STRONGEST = 15;
    /** How many signal strengths each scene's band spans, from 1 up; the last band takes what is left. */
    private static final int SCENE_BAND = 4;
    /** The weakest signal each lit sun of a dimmer takes: low from 1, mid from 6, full from 11. */
    private static final int DIMMER_MID = 6;
    private static final int DIMMER_FULL = 11;

    /** The scene a signal picks: bands 1 to 4, 5 to 8, 9 to 12 and 13 to 15 for scenes 0 to 3; none without one. */
    public static int sceneOf(int signal) {
        return signal <= 0 ? -1 : Math.min(SCENES_KEPT - 1, (signal - 1) / SCENE_BAND);
    }

    /**
     * How brightly a dimmer's signal makes a run glow: dark at no signal, so the run's light goes; else one of the
     * three lit suns, so any signal keeps monsters away along it.
     */
    public static Glow dimmed(int signal) {
        if (signal <= 0) {
            return Glow.DARK;
        }
        if (signal < DIMMER_MID) {
            return Glow.LOW;
        }
        return signal < DIMMER_FULL ? Glow.MID : Glow.FULL;
    }
}

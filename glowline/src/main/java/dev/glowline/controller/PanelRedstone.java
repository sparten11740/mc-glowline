package dev.glowline.controller;

import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.rules.Glow;
import java.util.Arrays;
import javax.annotation.Nullable;

/**
 * A controller's redstone side (docs/plan.md 5), the same on the server, which hears the signal and tells its clients,
 * and on clients, which draw by what they are told: the signal as last told, at most four times a second, the latest
 * winning, so a fast clock never floods clients with changes; whether a toggle has the run lit; how many pulses have
 * come, so a client sends a pulse along the run for each new one; and the four scenes saved on it. What the run shows
 * follows from these and the controller's setting ({@link #shown}).
 */
final class PanelRedstone {
    /** How often what clients are told of the signal may change, in ticks: four times a second at most. */
    private static final long TELL_TICKS = 5;
    /** The keys its parts are saved and sent under; saved worlds hold them. */
    static final String SIGNAL = "signal";
    static final String TOGGLED = "toggled";
    static final String PULSES = "pulses";
    static final String SCENE = "scene";

    /**
     * The signal heard last tick, the one clients were last told, and when they were: long enough ago at first that the
     * first change is told at once, yet not so far that the time since overflows.
     */
    private int heard;
    private int told;
    private long toldAt = Long.MIN_VALUE / 2;
    private boolean toggledOn = true;
    private int pulses;
    private final LightSetting[] scenes = new LightSetting[RedstoneSetting.SCENES_KEPT];

    /**
     * Hears this tick's signal, at a time by the game's ticks, for a setting: a toggle flips at each rising edge and a
     * pulse is counted; what clients are told follows, at most four times a second. Whether that changed, so they are
     * to be told.
     */
    boolean hear(int signal, RedstoneSetting setting, long time) {
        boolean rising = heard == 0 && signal > 0;
        heard = signal;
        boolean flipped = rising && setting == RedstoneSetting.TOGGLE;
        if (flipped) {
            toggledOn = !toggledOn;
        }
        boolean pulsed = rising && setting == RedstoneSetting.PULSE;
        if (pulsed) {
            pulses++;
        }
        boolean tell = (told != heard && time - toldAt >= TELL_TICKS) || flipped || pulsed;
        if (tell) {
            told = heard;
            toldAt = time;
        }
        return tell;
    }

    /**
     * What a controller set so shows now, as redstone has it: a switch, an inverted switch or a toggle off makes it
     * dark; a dimmer glows by the signal; scenes show the scene the signal picks (or the setting, for no signal or a
     * scene never saved); the rest show the setting as it is, the gauge and the pulse drawn over it by clients.
     */
    LightSetting shown(LightSetting setting) {
        return switch (setting.redstone()) {
            case SWITCH -> told > 0 ? setting : setting.withGlow(Glow.DARK);
            case INVERTED -> told > 0 ? setting.withGlow(Glow.DARK) : setting;
            case TOGGLE -> toggledOn ? setting : setting.withGlow(Glow.DARK);
            case DIMMER -> setting.withGlow(RedstoneSetting.dimmed(told));
            case SCENES -> scene(setting);
            default -> setting;
        };
    }

    private LightSetting scene(LightSetting setting) {
        int picked = RedstoneSetting.sceneOf(told);
        return picked < 0 || scenes[picked] == null ? setting : scenes[picked].asScene(setting);
    }

    /** The signal as clients were last told it, 0 to 15. */
    int signal() {
        return told;
    }

    /** How many pulses have come. */
    int pulses() {
        return pulses;
    }

    /** A scene saved, or nothing. */
    @Nullable
    LightSetting scene(int index) {
        return scenes[index];
    }

    /** Saves a setting as a scene. */
    void save(int index, LightSetting setting) {
        scenes[index] = setting;
    }

    /** Its parts as saved and sent, each a string under its key. */
    void saveTo(java.util.Map<String, String> saved) {
        saved.put(SIGNAL, Integer.toString(told));
        saved.put(TOGGLED, Boolean.toString(toggledOn));
        saved.put(PULSES, Integer.toString(pulses));
        for (int index = 0; index < scenes.length; index++) {
            saved.put(SCENE + index, scenes[index] == null ? "" : scenes[index].sceneName());
        }
    }

    /** Its parts from their saved strings, each falling back to as it was first where missing or not understood. */
    void loadFrom(java.util.function.Function<String, String> saved) {
        told = number(saved.apply(SIGNAL));
        heard = told;
        toggledOn = !"false".equals(saved.apply(TOGGLED));
        pulses = number(saved.apply(PULSES));
        Arrays.setAll(scenes, index -> LightSetting.scene(saved.apply(SCENE + index)));
    }

    private static int number(String saved) {
        try {
            return saved.isEmpty() ? 0 : Integer.parseInt(saved);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}

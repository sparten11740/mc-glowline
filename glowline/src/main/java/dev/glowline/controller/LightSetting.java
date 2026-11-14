package dev.glowline.controller;

import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.rules.Glow;
import java.util.Arrays;
import java.util.Locale;
import javax.annotation.Nullable;

/**
 * What a controller sets its runs to: one colour for every strip, or the run's own colours (each strip in the colour it
 * was laid in, so a hand-laid pattern stays); how brightly they glow; how they move; what redstone does to them; and
 * whether the alarm is armed.
 * Saved with the controller by names, each read back with a fallback, so a name a later version drops still loads.
 *
 * @param colour the colour every strip shows, or nothing for the run's own colours
 */
public record LightSetting(@Nullable StripColour colour, Glow glow, Mode mode, RedstoneSetting redstone,
    boolean alarm) {
    /**
     * A controller as it is placed: the run's own colours, glowing full and still, so placing one changes nothing at
     * first.
     */
    public static final LightSetting PLACED = new LightSetting(null, Glow.FULL, Mode.STILL, RedstoneSetting.OFF,
        false);
    /** What parts a scene is saved in, one string: its colour's, glow's and mode's names, between these. */
    private static final String SCENE_PARTS = "|";
    /** The name the run's own colours are saved under, in place of a colour's. */
    public static final String OWN_COLOURS = "own";

    public LightSetting withColour(@Nullable StripColour colour) {
        return new LightSetting(colour, glow, mode, redstone, alarm);
    }

    public LightSetting withGlow(Glow glow) {
        return new LightSetting(colour, glow, mode, redstone, alarm);
    }

    public LightSetting withMode(Mode mode) {
        return new LightSetting(colour, glow, mode, redstone, alarm);
    }

    public LightSetting withRedstone(RedstoneSetting redstone) {
        return new LightSetting(colour, glow, mode, redstone, alarm);
    }

    /** It with the alarm armed or not. */
    public LightSetting withAlarm(boolean armed) {
        return new LightSetting(colour, glow, mode, redstone, armed);
    }

    /** It as a scene shows it: its colour, glow and mode, with what redstone does left to the controller. */
    public LightSetting asScene(LightSetting controller) {
        return new LightSetting(colour, glow, mode, controller.redstone(), controller.alarm());
    }

    /** The name its colour is saved under: the colour's, or {@link #OWN_COLOURS}. */
    public String colourName() {
        return colour == null ? OWN_COLOURS : colour.name();
    }

    /** The name its mode is saved under. */
    public String modeName() {
        return mode.name().toLowerCase(Locale.ROOT);
    }

    /** The name what redstone does to it is saved under. */
    public String redstoneName() {
        return redstone.name().toLowerCase(Locale.ROOT);
    }

    /** It saved as a scene, in one string: its colour, glow and mode. */
    public String sceneName() {
        return String.join(SCENE_PARTS, colourName(), glow.getSerializedName(), modeName());
    }

    /** A scene read back from its string; nothing for none saved. */
    @Nullable
    public static LightSetting scene(String saved) {
        String[] parts = saved.split(java.util.regex.Pattern.quote(SCENE_PARTS));
        return parts.length == 3 ? read(parts[0], parts[1], parts[2], "") : null;
    }

    /** A setting read back from its saved names; a name not known reads as it was when placed. */
    public static LightSetting read(String colourName, String glowName, String modeName, String redstoneName) {
        return read(colourName, glowName, modeName, redstoneName, false);
    }

    /** A setting read back from its saved names and whether its alarm is armed. */
    public static LightSetting read(String colourName, String glowName, String modeName, String redstoneName,
        boolean alarm) {
        StripColour colour = colourName.equals(OWN_COLOURS) || colourName.isEmpty() ? null
            : StripColours.named(colourName);
        Glow glow = Arrays.stream(Glow.values()).filter(each -> each.getSerializedName().equals(glowName)).findFirst()
            .orElse(PLACED.glow());
        Mode mode = Arrays.stream(Mode.values()).filter(each -> each.name().equalsIgnoreCase(modeName)).findFirst()
            .orElse(PLACED.mode());
        RedstoneSetting redstone = Arrays.stream(RedstoneSetting.values())
            .filter(each -> each.name().equalsIgnoreCase(redstoneName)).findFirst().orElse(PLACED.redstone());
        return new LightSetting(colour, glow, mode, redstone, alarm);
    }
}

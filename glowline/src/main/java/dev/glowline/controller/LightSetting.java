package dev.glowline.controller;

import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.StripColor;
import dev.glowline.strip.StripColors;
import dev.glowline.strip.rules.Glow;
import java.util.Arrays;
import java.util.Locale;
import javax.annotation.Nullable;

/**
 * What a controller sets its runs to: one color for every strip, or the run's own colors (each strip in the color it
 * was laid in, so a hand-laid pattern stays); how brightly they glow; how they move; what redstone does to them; and
 * whether the alarm is armed.
 * Saved with the controller by names, each read back with a fallback, so a name a later version drops still loads.
 *
 * @param color the color every strip shows, or nothing for the run's own colors
 */
public record LightSetting(@Nullable StripColor color, Glow glow, Mode mode, RedstoneSetting redstone,
    boolean alarm) {
    /**
     * A controller as it is placed: the run's own colors, glowing full and still, so placing one changes nothing at
     * first.
     */
    public static final LightSetting PLACED = new LightSetting(null, Glow.FULL, Mode.STILL, RedstoneSetting.OFF,
        false);
    /** What parts a scene is saved in, one string: its color's, glow's and mode's names, between these. */
    private static final String SCENE_PARTS = "|";
    /** The name the run's own colors are saved under, in place of a color's. */
    public static final String OWN_COLORS = "own";

    public LightSetting withColor(@Nullable StripColor color) {
        return new LightSetting(color, glow, mode, redstone, alarm);
    }

    public LightSetting withGlow(Glow glow) {
        return new LightSetting(color, glow, mode, redstone, alarm);
    }

    public LightSetting withMode(Mode mode) {
        return new LightSetting(color, glow, mode, redstone, alarm);
    }

    public LightSetting withRedstone(RedstoneSetting redstone) {
        return new LightSetting(color, glow, mode, redstone, alarm);
    }

    /** It with the alarm armed or not. */
    public LightSetting withAlarm(boolean armed) {
        return new LightSetting(color, glow, mode, redstone, armed);
    }

    /** It as a scene shows it: its color, glow and mode, with what redstone does left to the controller. */
    public LightSetting asScene(LightSetting controller) {
        return new LightSetting(color, glow, mode, controller.redstone(), controller.alarm());
    }

    /** The name its color is saved under: the color's, or {@link #OWN_COLORS}. */
    public String colorName() {
        return color == null ? OWN_COLORS : color.name();
    }

    /** The name its mode is saved under. */
    public String modeName() {
        return mode.name().toLowerCase(Locale.ROOT);
    }

    /** The name what redstone does to it is saved under. */
    public String redstoneName() {
        return redstone.name().toLowerCase(Locale.ROOT);
    }

    /** It saved as a scene, in one string: its color, glow and mode. */
    public String sceneName() {
        return String.join(SCENE_PARTS, colorName(), glow.getSerializedName(), modeName());
    }

    /** A scene read back from its string; nothing for none saved. */
    @Nullable
    public static LightSetting scene(String saved) {
        String[] parts = saved.split(java.util.regex.Pattern.quote(SCENE_PARTS));
        return parts.length == 3 ? read(parts[0], parts[1], parts[2], "") : null;
    }

    /** A setting read back from its saved names; a name not known reads as it was when placed. */
    public static LightSetting read(String colorName, String glowName, String modeName, String redstoneName) {
        return read(colorName, glowName, modeName, redstoneName, false);
    }

    /** A setting read back from its saved names and whether its alarm is armed. */
    public static LightSetting read(String colorName, String glowName, String modeName, String redstoneName,
        boolean alarm) {
        StripColor color = colorName.equals(OWN_COLORS) || colorName.isEmpty() ? null
            : StripColors.named(colorName);
        Glow glow = Arrays.stream(Glow.values()).filter(each -> each.getSerializedName().equals(glowName)).findFirst()
            .orElse(PLACED.glow());
        Mode mode = Arrays.stream(Mode.values()).filter(each -> each.name().equalsIgnoreCase(modeName)).findFirst()
            .orElse(PLACED.mode());
        RedstoneSetting redstone = Arrays.stream(RedstoneSetting.values())
            .filter(each -> each.name().equalsIgnoreCase(redstoneName)).findFirst().orElse(PLACED.redstone());
        return new LightSetting(color, glow, mode, redstone, alarm);
    }
}

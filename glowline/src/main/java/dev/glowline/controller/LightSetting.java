package dev.glowline.controller;

import dev.glowline.controller.rules.Mode;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.rules.Glow;
import java.util.Arrays;
import java.util.Locale;
import javax.annotation.Nullable;

/**
 * What a controller sets its runs to: one colour for every strip, or the run's own colours (each strip in the colour it
 * was laid in, so a hand-laid pattern stays); how brightly they glow; and how they move. Saved with the controller by
 * names, each read back with a fallback, so a name a later version drops still loads.
 *
 * @param colour the colour every strip shows, or nothing for the run's own colours
 */
public record LightSetting(@Nullable StripColour colour, Glow glow, Mode mode) {
    /**
     * A controller as it is placed: the run's own colours, glowing full and still, so placing one changes nothing at
     * first.
     */
    public static final LightSetting PLACED = new LightSetting(null, Glow.FULL, Mode.STILL);
    /** The name the run's own colours are saved under, in place of a colour's. */
    public static final String OWN_COLOURS = "own";

    public LightSetting withColour(@Nullable StripColour colour) {
        return new LightSetting(colour, glow, mode);
    }

    public LightSetting withGlow(Glow glow) {
        return new LightSetting(colour, glow, mode);
    }

    public LightSetting withMode(Mode mode) {
        return new LightSetting(colour, glow, mode);
    }

    /** The name its colour is saved under: the colour's, or {@link #OWN_COLOURS}. */
    public String colourName() {
        return colour == null ? OWN_COLOURS : colour.name();
    }

    /** The name its mode is saved under. */
    public String modeName() {
        return mode.name().toLowerCase(Locale.ROOT);
    }

    /** A setting read back from its saved names; a name not known reads as it was when placed. */
    public static LightSetting read(String colourName, String glowName, String modeName) {
        StripColour colour = colourName.equals(OWN_COLOURS) || colourName.isEmpty() ? null
            : StripColours.named(colourName);
        Glow glow = Arrays.stream(Glow.values()).filter(each -> each.getSerializedName().equals(glowName)).findFirst()
            .orElse(PLACED.glow());
        Mode mode = Arrays.stream(Mode.values()).filter(each -> each.name().equalsIgnoreCase(modeName)).findFirst()
            .orElse(PLACED.mode());
        return new LightSetting(colour, glow, mode);
    }
}

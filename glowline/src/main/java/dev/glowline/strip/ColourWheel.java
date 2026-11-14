package dev.glowline.strip;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The strip's colours in the order players meet them, on the LED Panel's swatches and in the creative menu: round the
 * colour wheel from red to pink, then deep colours (brown), then the whites and greys from brightest, the undyed warm
 * white first of equals. Worked out from the strip's colour table, so a colour added there finds its place.
 */
public final class ColourWheel {
    /**
     * How much colour a colour must have, as saturation from 0 to 1, and how bright its brightest part must be, 0 to
     * 255, to stand on the colour wheel; deep colours with less brightness (brown) follow it, then the whites and
     * greys.
     */
    private static final float WHEEL_SATURATION = 0.35F;
    private static final int WHEEL_BRIGHTNESS = 204;
    /** Where the wheel starts, as a hue from 0 to 1: a little before pure red, so reds a hair toward pink lead it. */
    private static final float WHEEL_START = 0.96F;

    /** The colours in that order. */
    private static final List<StripColour> IN_ORDER = ordered();

    private ColourWheel() {
    }

    /** Every strip colour in the order players meet them. */
    public static List<StripColour> inOrder() {
        return IN_ORDER;
    }

    private static List<StripColour> ordered() {
        Comparator<StripColour> byHue = Comparator.comparingDouble(colour -> (hue(colour.rgb()) - WHEEL_START + 1) % 1);
        Comparator<StripColour> byBrightness = Comparator.comparingInt(colour -> -brightest(colour.rgb()));
        List<StripColour> all = new ArrayList<>();
        all.addAll(StripColours.ALL.stream().filter(ColourWheel::onWheel).sorted(byHue).toList());
        all.addAll(StripColours.ALL.stream().filter(colour -> deep(colour) && !onWheel(colour)).sorted(byHue)
            .toList());
        all.addAll(StripColours.ALL.stream().filter(colour -> !deep(colour)).sorted(byBrightness).toList());
        return List.copyOf(all);
    }

    /** Whether a colour has colour enough to be more than a white or grey. */
    private static boolean deep(StripColour colour) {
        return saturation(colour.rgb()) >= WHEEL_SATURATION;
    }

    /** Whether a colour stands on the colour wheel: colourful and bright. */
    public static boolean onWheel(StripColour colour) {
        return deep(colour) && brightest(colour.rgb()) >= WHEEL_BRIGHTNESS;
    }

    /** A colour's brightest part, red, green or blue, 0 to 255. */
    private static int brightest(int rgb) {
        return Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF));
    }

    /** How much colour a colour has, from 0 (white or grey) to 1. */
    private static float saturation(int rgb) {
        int max = brightest(rgb);
        int min = Math.min(rgb >> 16 & 0xFF, Math.min(rgb >> 8 & 0xFF, rgb & 0xFF));
        return max == 0 ? 0 : (max - min) / (float) max;
    }

    /** A colour's hue, from 0 (red) round the colour wheel to 1. */
    private static float hue(int rgb) {
        float red = (rgb >> 16 & 0xFF) / 255F;
        float green = (rgb >> 8 & 0xFF) / 255F;
        float blue = (rgb & 0xFF) / 255F;
        float max = Math.max(red, Math.max(green, blue));
        float spread = max - Math.min(red, Math.min(green, blue));
        if (spread == 0) {
            return 0;
        }
        float sixths;
        if (max == red) {
            sixths = (green - blue) / spread;
        } else if (max == green) {
            sixths = 2 + (blue - red) / spread;
        } else {
            sixths = 4 + (red - green) / spread;
        }
        return (sixths / 6 + 1) % 1;
    }
}

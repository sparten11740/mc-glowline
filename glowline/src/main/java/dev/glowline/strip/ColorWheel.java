package dev.glowline.strip;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The strip's colors in the order players meet them, on the LED Panel's swatches and in the creative menu: round the
 * color wheel from red to pink, then deep colors (brown), then the whites and grays from brightest, the undyed warm
 * white first of equals. Worked out from the strip's color table, so a color added there finds its place.
 */
public final class ColorWheel {
    /**
     * How much color a color must have, as saturation from 0 to 1, and how bright its brightest part must be, 0 to
     * 255, to stand on the color wheel; deep colors with less brightness (brown) follow it, then the whites and
     * grays.
     */
    private static final float WHEEL_SATURATION = 0.35F;
    private static final int WHEEL_BRIGHTNESS = 204;
    /** Where the wheel starts, as a hue from 0 to 1: a little before pure red, so reds a hair toward pink lead it. */
    private static final float WHEEL_START = 0.96F;

    /** The colors in that order. */
    private static final List<StripColor> IN_ORDER = ordered();

    private ColorWheel() {
    }

    /** Every strip color in the order players meet them. */
    public static List<StripColor> inOrder() {
        return IN_ORDER;
    }

    private static List<StripColor> ordered() {
        Comparator<StripColor> byHue = Comparator.comparingDouble(color -> (hue(color.rgb()) - WHEEL_START + 1) % 1);
        Comparator<StripColor> byBrightness = Comparator.comparingInt(color -> -brightest(color.rgb()));
        List<StripColor> all = new ArrayList<>();
        all.addAll(StripColors.ALL.stream().filter(ColorWheel::onWheel).sorted(byHue).toList());
        all.addAll(StripColors.ALL.stream().filter(color -> deep(color) && !onWheel(color)).sorted(byHue)
            .toList());
        all.addAll(StripColors.ALL.stream().filter(color -> !deep(color)).sorted(byBrightness).toList());
        return List.copyOf(all);
    }

    /** Whether a color has color enough to be more than a white or gray. */
    private static boolean deep(StripColor color) {
        return saturation(color.rgb()) >= WHEEL_SATURATION;
    }

    /** Whether a color stands on the color wheel: colorful and bright. */
    public static boolean onWheel(StripColor color) {
        return deep(color) && brightest(color.rgb()) >= WHEEL_BRIGHTNESS;
    }

    /** A color's brightest part, red, green or blue, 0 to 255. */
    private static int brightest(int rgb) {
        return Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF));
    }

    /** How much color a color has, from 0 (white or gray) to 1. */
    private static float saturation(int rgb) {
        int max = brightest(rgb);
        int min = Math.min(rgb >> 16 & 0xFF, Math.min(rgb >> 8 & 0xFF, rgb & 0xFF));
        return max == 0 ? 0 : (max - min) / (float) max;
    }

    /** A color's hue, from 0 (red) round the color wheel to 1. */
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

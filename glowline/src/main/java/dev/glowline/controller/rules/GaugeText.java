package dev.glowline.controller.rules;

import java.util.OptionalDouble;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How full a gauge's text says something is (docs/plan.md 8), as Create's Display Links send it to a panel set to
 * gauge: a progress bar of full blocks and shaded blocks, its share the full ones' among them; or, with no bar, a
 * percentage. Anything else says nothing.
 */
public final class GaugeText {
    /** A full block, and a shaded one, as Create draws a progress bar. */
    private static final char FULL = '█';
    private static final char SHADED = '▒';
    /** A percentage: a number, maybe with a fraction, before a percent sign. */
    private static final Pattern PERCENT = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*%");
    private static final double WHOLE = 100;

    private GaugeText() {
    }

    /** The share, 0 to 1, a gauge's text says is full, or nothing. */
    public static OptionalDouble share(String text) {
        long full = text.chars().filter(c -> c == FULL).count();
        long shaded = text.chars().filter(c -> c == SHADED).count();
        if (full + shaded > 0) {
            return OptionalDouble.of(full / (double) (full + shaded));
        }
        Matcher percent = PERCENT.matcher(text);
        if (!percent.find()) {
            return OptionalDouble.empty();
        }
        double share = Double.parseDouble(percent.group(1).replace(',', '.')) / WHOLE;
        return OptionalDouble.of(Math.max(0, Math.min(1, share)));
    }
}

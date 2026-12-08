package dev.glowline.controller;

import dev.glowline.strip.StripColor;
import dev.glowline.strip.StripColors;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javax.annotation.Nullable;

/**
 * A run's own colors as a computer sets them (docs/plan.md 8, decision 11): a palette color for each strip by how
 * many joints it lies from the controller, or none, for the color the strip was laid in, past the last too. They
 * stand in for the strips' own colors wherever a controller shows its runs' own, so the modes move them as they do a
 * hand-dyed run, and a color chosen on the face replaces them. Saved and sent as the colors' names, "own" for none.
 */
public final class RunPixels {
    /** No colors set: every strip in its own. */
    public static final RunPixels NONE = new RunPixels(List.of());
    /** What parts the saved string is in: each strip's color's name, between these. */
    private static final String SEPARATOR = ",";

    private final List<StripColor> colors;

    private RunPixels(List<StripColor> colors) {
        this.colors = colors;
    }

    /** Colors for the strips from the controller out, each or none for the strip's own. */
    public static RunPixels of(List<StripColor> colors) {
        return colors.isEmpty() ? NONE : new RunPixels(Collections.unmodifiableList(new ArrayList<>(colors)));
    }

    /** The color of the strip so many joints from the controller, or none for its own. */
    @Nullable
    public StripColor color(int step) {
        return step >= 0 && step < colors.size() ? colors.get(step) : null;
    }

    /** The colors from the controller out, none for a strip's own. */
    public List<StripColor> colors() {
        return colors;
    }

    /** As saved: the colors' names, "own" for none; nothing for no colors. */
    String saved() {
        return colors.stream().map(color -> color == null ? LightSetting.OWN_COLORS : color.name())
            .collect(Collectors.joining(SEPARATOR));
    }

    /** From its saved string; a name not understood stands for a strip's own color. */
    static RunPixels read(String saved) {
        if (saved.isEmpty()) {
            return NONE;
        }
        return of(Arrays.stream(saved.split(SEPARATOR, -1)).map(RunPixels::named).toList());
    }

    @Nullable
    private static StripColor named(String name) {
        return StripColors.ALL.stream().filter(color -> color.name().equals(name)).findFirst().orElse(null);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RunPixels pixels && pixels.colors.equals(colors);
    }

    @Override
    public int hashCode() {
        return colors.hashCode();
    }
}

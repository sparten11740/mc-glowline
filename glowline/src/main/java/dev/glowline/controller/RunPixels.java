package dev.glowline.controller;

import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javax.annotation.Nullable;

/**
 * A run's own colours as a computer sets them (docs/plan.md 8, decision 11): a palette colour for each strip by how
 * many joints it lies from the controller, or none, for the colour the strip was laid in, past the last too. They
 * stand in for the strips' own colours wherever a controller shows its runs' own, so the modes move them as they do a
 * hand-dyed run, and a colour chosen on the face replaces them. Saved and sent as the colours' names, "own" for none.
 */
public final class RunPixels {
    /** No colours set: every strip in its own. */
    public static final RunPixels NONE = new RunPixels(List.of());
    /** What parts the saved string is in: each strip's colour's name, between these. */
    private static final String SEPARATOR = ",";

    private final List<StripColour> colours;

    private RunPixels(List<StripColour> colours) {
        this.colours = colours;
    }

    /** Colours for the strips from the controller out, each or none for the strip's own. */
    public static RunPixels of(List<StripColour> colours) {
        return colours.isEmpty() ? NONE : new RunPixels(Collections.unmodifiableList(new ArrayList<>(colours)));
    }

    /** The colour of the strip so many joints from the controller, or none for its own. */
    @Nullable
    public StripColour colour(int step) {
        return step >= 0 && step < colours.size() ? colours.get(step) : null;
    }

    /** The colours from the controller out, none for a strip's own. */
    public List<StripColour> colours() {
        return colours;
    }

    /** As saved: the colours' names, "own" for none; nothing for no colours. */
    String saved() {
        return colours.stream().map(colour -> colour == null ? LightSetting.OWN_COLOURS : colour.name())
            .collect(Collectors.joining(SEPARATOR));
    }

    /** From its saved string; a name not understood stands for a strip's own colour. */
    static RunPixels read(String saved) {
        if (saved.isEmpty()) {
            return NONE;
        }
        return of(Arrays.stream(saved.split(SEPARATOR, -1)).map(RunPixels::named).toList());
    }

    @Nullable
    private static StripColour named(String name) {
        return StripColours.ALL.stream().filter(colour -> colour.name().equals(name)).findFirst().orElse(null);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RunPixels pixels && pixels.colours.equals(colours);
    }

    @Override
    public int hashCode() {
        return colours.hashCode();
    }
}

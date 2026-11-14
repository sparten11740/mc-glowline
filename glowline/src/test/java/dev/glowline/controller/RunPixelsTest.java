package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.glowline.strip.StripColours;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** A run's own colours as a computer sets them: by each strip's place along the run, saved as names and read back. */
class RunPixelsTest {
    /** Each strip's colour by its joints from the controller; none, for a strip's own, outside them. */
    @Test
    void coloursByPlace() {
        RunPixels pixels = RunPixels.of(Arrays.asList(StripColours.named("red"), null, StripColours.named("blue")));
        assertEquals(StripColours.named("red"), pixels.colour(0));
        assertNull(pixels.colour(1));
        assertEquals(StripColours.named("blue"), pixels.colour(2));
        assertNull(pixels.colour(3));
        assertNull(pixels.colour(-1));
    }

    /** Saved as names, "own" for none, and read back; nothing saved is none set, and an unknown name a strip's own. */
    @Test
    void savesAndReads() {
        RunPixels pixels = RunPixels.of(Arrays.asList(StripColours.named("lime"), null, StripColours.named("cyan")));
        assertEquals("lime,own,cyan", pixels.saved());
        assertEquals(pixels, RunPixels.read(pixels.saved()));
        assertSame(RunPixels.NONE, RunPixels.read(""));
        assertNull(RunPixels.read("lime,neon").colour(1));
    }
}

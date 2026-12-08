package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.glowline.strip.StripColors;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** A run's own colors as a computer sets them: by each strip's place along the run, saved as names and read back. */
class RunPixelsTest {
    /** Each strip's color by its joints from the controller; none, for a strip's own, outside them. */
    @Test
    void colorsByPlace() {
        RunPixels pixels = RunPixels.of(Arrays.asList(StripColors.named("red"), null, StripColors.named("blue")));
        assertEquals(StripColors.named("red"), pixels.color(0));
        assertNull(pixels.color(1));
        assertEquals(StripColors.named("blue"), pixels.color(2));
        assertNull(pixels.color(3));
        assertNull(pixels.color(-1));
    }

    /** Saved as names, "own" for none, and read back; nothing saved is none set, and an unknown name a strip's own. */
    @Test
    void savesAndReads() {
        RunPixels pixels = RunPixels.of(Arrays.asList(StripColors.named("lime"), null, StripColors.named("cyan")));
        assertEquals("lime,own,cyan", pixels.saved());
        assertEquals(pixels, RunPixels.read(pixels.saved()));
        assertSame(RunPixels.NONE, RunPixels.read(""));
        assertNull(RunPixels.read("lime,neon").color(1));
    }
}

package dev.glowline.strip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The strip's color table: warm white and one color for each dye, each found again by the name a save keeps, and an
 * unknown name read as warm white, so an odd save still loads.
 */
class StripColorsTest {
    /** Warm white and the sixteen dyes. */
    private static final int COLORS = 17;

    @Test
    void everyColorIsFoundByItsSavedName() {
        assertEquals(COLORS, StripColors.ALL.size());
        StripColors.ALL.forEach(color -> assertSame(color, StripColors.named(color.name())));
    }

    @Test
    void namesAndItemsAreEachUsedOnce() {
        List<StripColor> all = StripColors.ALL;
        Set<String> names = new HashSet<>();
        Set<String> items = new HashSet<>();
        all.forEach(color -> names.add(color.name()));
        all.forEach(color -> items.add(color.item()));
        assertEquals(all.size(), names.size());
        assertEquals(all.size(), items.size());
    }

    @Test
    void anUnknownNameIsWarmWhite() {
        assertSame(StripColors.WARM_WHITE, StripColors.named("chartreuse"));
        assertSame(StripColors.WARM_WHITE, StripColors.named(null));
        assertEquals("led_strip", StripColors.WARM_WHITE.item());
    }
}

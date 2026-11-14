package dev.glowline.strip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The strip's colour table: warm white and one colour for each dye, each found again by the name a save keeps, and an
 * unknown name read as warm white, so an odd save still loads.
 */
class StripColoursTest {
    /** Warm white and the sixteen dyes. */
    private static final int COLOURS = 17;

    @Test
    void everyColourIsFoundByItsSavedName() {
        assertEquals(COLOURS, StripColours.ALL.size());
        StripColours.ALL.forEach(colour -> assertSame(colour, StripColours.named(colour.name())));
    }

    @Test
    void namesAndItemsAreEachUsedOnce() {
        List<StripColour> all = StripColours.ALL;
        Set<String> names = new HashSet<>();
        Set<String> items = new HashSet<>();
        all.forEach(colour -> names.add(colour.name()));
        all.forEach(colour -> items.add(colour.item()));
        assertEquals(all.size(), names.size());
        assertEquals(all.size(), items.size());
    }

    @Test
    void anUnknownNameIsWarmWhite() {
        assertSame(StripColours.WARM_WHITE, StripColours.named("chartreuse"));
        assertSame(StripColours.WARM_WHITE, StripColours.named(null));
        assertEquals("led_strip", StripColours.WARM_WHITE.item());
    }
}

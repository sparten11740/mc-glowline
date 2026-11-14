package dev.glowline.controller.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

/** How full a gauge's text says something is, as Create's Display Links send it. */
class GaugeTextTest {
    /** A progress bar's share is its full blocks' among its blocks, whatever label stands before it. */
    @Test
    void barsGiveTheFullShare() {
        assertEquals(OptionalDouble.of(0.25), GaugeText.share("█▒▒▒"));
        assertEquals(OptionalDouble.of(1.0), GaugeText.share("Tank ████"));
        assertEquals(OptionalDouble.of(0.0), GaugeText.share("▒▒"));
    }

    /** With no bar, a percentage, kept within 0 and 1. */
    @Test
    void percentagesGiveTheirShare() {
        assertEquals(OptionalDouble.of(0.42), GaugeText.share("42%"));
        assertEquals(OptionalDouble.of(0.125), GaugeText.share("Fill: 12,5 %"));
        assertEquals(OptionalDouble.of(1.0), GaugeText.share("250%"));
    }

    /** Anything else says nothing. */
    @Test
    void otherTextSaysNothing() {
        assertTrue(GaugeText.share("Hello").isEmpty());
        assertTrue(GaugeText.share("").isEmpty());
    }
}

package dev.glowline.strip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** A strip's glow: the light each gives off, and how the server's brightest allowed caps it. */
class GlowTest {
    /** Each glow gives off its light, dark none and full enough that monsters spawn nowhere along it. */
    @Test
    void lights() {
        assertEquals(0, Glow.DARK.light());
        assertEquals(5, Glow.LOW.light());
        assertEquals(9, Glow.MID.light());
        assertEquals(12, Glow.FULL.light());
    }

    /** A glow brighter than the brightest allowed is brought down to it; one no brighter stays as it is. */
    @Test
    void capped() {
        assertEquals(Glow.MID, Glow.FULL.capped(Glow.MID));
        assertEquals(Glow.LOW, Glow.LOW.capped(Glow.MID));
        assertEquals(Glow.DARK, Glow.MID.capped(Glow.DARK));
        assertEquals(Glow.FULL, Glow.FULL.capped(Glow.FULL));
    }
}

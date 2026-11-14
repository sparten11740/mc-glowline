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

    /**
     * A redstone signal lights a strip dark at none and at every strength in one of the three lit glows: low from 1,
     * mid from 6, full from 11.
     */
    @Test
    void forSignal() {
        assertEquals(Glow.DARK, Glow.forSignal(0));
        assertEquals(Glow.LOW, Glow.forSignal(1));
        assertEquals(Glow.LOW, Glow.forSignal(5));
        assertEquals(Glow.MID, Glow.forSignal(6));
        assertEquals(Glow.MID, Glow.forSignal(10));
        assertEquals(Glow.FULL, Glow.forSignal(11));
        assertEquals(Glow.FULL, Glow.forSignal(15));
    }
}

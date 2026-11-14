package dev.glowline.controller.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.glowline.strip.rules.Glow;
import org.junit.jupiter.api.Test;

/** How a signal maps onto the scenes and onto a dimmer's glow (docs/plan.md 5). */
class RedstoneSettingTest {
    /** No signal picks no scene; 1 to 4 the first, 5 to 8 the second, 9 to 12 the third, 13 to 15 the fourth. */
    @Test
    void signalBandsPickScenes() {
        assertEquals(-1, RedstoneSetting.sceneOf(0));
        int[] wanted = {0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3};
        for (int signal = 1; signal <= RedstoneSetting.STRONGEST; signal++) {
            assertEquals(wanted[signal - 1], RedstoneSetting.sceneOf(signal), "signal " + signal);
        }
    }

    /** A dimmer is dark at no signal and lit at any other, brighter as the signal is stronger. */
    @Test
    void dimmerGlowsByTheSignal() {
        assertEquals(Glow.DARK, RedstoneSetting.dimmed(0));
        assertEquals(Glow.LOW, RedstoneSetting.dimmed(1));
        assertEquals(Glow.LOW, RedstoneSetting.dimmed(5));
        assertEquals(Glow.MID, RedstoneSetting.dimmed(6));
        assertEquals(Glow.MID, RedstoneSetting.dimmed(10));
        assertEquals(Glow.FULL, RedstoneSetting.dimmed(11));
        assertEquals(Glow.FULL, RedstoneSetting.dimmed(15));
    }
}

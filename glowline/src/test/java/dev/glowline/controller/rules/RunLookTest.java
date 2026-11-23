package dev.glowline.controller.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.glowline.strip.rules.Glow;
import org.junit.jupiter.api.Test;

/**
 * A run a redstone dimmer lights is painted no dimmer while lit than the lowest glow a panel sets looks, and at no
 * signal no dimmer than a dark strip looks, while its light follows the signal all the way down (Jan, 23 Nov 2026); a
 * run a panel's glow lights is painted as bright as its light.
 */
class RunLookTest {
    private static final int RED = 0xFF0000;
    private static final int BLUE = 0x0000FF;
    /** A strip's place along a run of so many joints, and the moment asked, which a still run does not change with. */
    private static final int STEP = 0;
    private static final int LENGTH = 4;
    private static final double TIME = 0;

    @Test
    void aWeakDimmerSignalPaintsTheRunAsALowGlowLooksWhileItsLightFollowsTheSignal() {
        RunLook weak = dimmed(1);
        assertEquals(Mode.scaled(RED, Glow.LOW.looks()), weak.paint(TIME, STEP, LENGTH, RED),
            "a red run at signal 1 painted as a red run glowing low looks");
        assertEquals(Mode.scaled(RED, 1.0 / RedstoneSetting.STRONGEST), weak.light(TIME, STEP, LENGTH, RED),
            "its light a fifteenth of red");
    }

    @Test
    void aStrongDimmerSignalPaintsTheRunAsBrightAsItsLight() {
        RunLook strong = dimmed(RedstoneSetting.STRONGEST - 1);
        assertEquals(strong.light(TIME, STEP, LENGTH, RED), strong.paint(TIME, STEP, LENGTH, RED),
            "a red run at signal 14 painted as bright as its light, brighter than a low glow looks");
    }

    @Test
    void noDimmerSignalPaintsTheRunAsADarkStripLooks() {
        RunLook none = dimmed(0);
        assertEquals(Mode.scaled(RED, Glow.DARK.looks()), none.paint(TIME, STEP, LENGTH, RED),
            "a red run at no signal painted faintly, as a dark strip looks");
        assertEquals(0, none.light(TIME, STEP, LENGTH, RED), "and no light");
    }

    @Test
    void aPanelsGlowPaintsTheRunAsBrightAsItsLight() {
        for (Glow glow : Glow.values()) {
            RunLook look = new RunLook(RED, Mode.STILL, BLUE, glow, glow.looks(), RunLook.NO_GAUGE, false, false);
            assertEquals(look.light(TIME, STEP, LENGTH, RED), look.paint(TIME, STEP, LENGTH, RED),
                "a red run glowing " + glow.getSerializedName() + " painted as bright as its light");
        }
    }

    /** A still red run as bright as a dimmer's signal makes it. */
    private static RunLook dimmed(int signal) {
        return new RunLook(RED, Mode.STILL, BLUE, Glow.forSignal(signal), signal / (double) RedstoneSetting.STRONGEST,
            RunLook.NO_GAUGE, false, false);
    }
}

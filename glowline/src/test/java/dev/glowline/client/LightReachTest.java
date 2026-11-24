package dev.glowline.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.glowline.strip.rules.Glow;
import org.junit.jupiter.api.Test;

/**
 * How far a run's coloured light reaches by its player's setting (docs/plan.md 4.6): set as far as it goes, 12 blocks,
 * as far as its strips' own light at every glow; set shorter for a full glow, a dimmer glow shorter in proportion.
 */
class LightReachTest {
    @Test
    void asFarAsItGoesEachGlowReachesAsFarAsItsOwnLight() {
        for (Glow glow : new Glow[] {Glow.LOW, Glow.MID, Glow.FULL}) {
            assertEquals(glow.light(), LightReach.of(glow, LightReach.FARTHEST),
                glow.getSerializedName() + " reaching as far as its light, level " + glow.light());
        }
    }

    @Test
    void setShorterForAFullGlowADimmerOneReachesShorterInProportion() {
        assertEquals(6, LightReach.of(Glow.FULL, 6), "full reaching as set, 6 blocks");
        assertEquals(4.5F, LightReach.of(Glow.MID, 6), "mid, light level 9 of 12, reaching 4.5 blocks");
        assertEquals(2.5F, LightReach.of(Glow.LOW, 6), "low, light level 5 of 12, reaching 2.5 blocks");
    }
}

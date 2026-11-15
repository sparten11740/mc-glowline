package dev.glowline.controller.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.strip.rules.Glow;
import org.junit.jupiter.api.Test;

/** A controller's energy store (docs/plan.md 8, Energy): what its light costs, and when it is powered. */
class PowerStoreTest {
    /** What each strip costs a second in these tests, the default. */
    private static final int PER_STRIP = 4;

    /** Each strip lit costs the same a second, whatever its glow, but none while the run glows dark. */
    @Test
    void stripsCostOnlyWhileTheyGlow() {
        assertEquals(12, PowerStore.cost(3, Glow.FULL, PER_STRIP));
        assertEquals(12, PowerStore.cost(3, Glow.LOW, PER_STRIP));
        assertEquals(0, PowerStore.cost(3, Glow.DARK, PER_STRIP));
        assertEquals(0, PowerStore.cost(0, Glow.FULL, PER_STRIP));
        assertEquals(0, PowerStore.cost(3, Glow.FULL, 0));
    }

    /** A store holds a minute of a full run's light. */
    @Test
    void holdsAMinuteOfAFullRun() {
        assertEquals(60 * 256 * PER_STRIP, PowerStore.capacity(PER_STRIP));
        assertEquals(PowerStore.capacity(PER_STRIP), 60 * PowerStore.cost(256, Glow.FULL, PER_STRIP));
    }

    /** A powered store pays each second while it holds the cost, and is unpowered, keeping what it held, once not. */
    @Test
    void paysWhileItCan() {
        PowerStore store = new PowerStore(25, true).paid(12);
        assertEquals(new PowerStore(13, true), store);
        store = store.paid(12);
        assertEquals(new PowerStore(1, true), store);
        assertEquals(new PowerStore(1, false), store.paid(12));
    }

    /** An unpowered store lights again only once it holds two seconds' cost, paying the first second at once. */
    @Test
    void lightsAgainOnlyWithTwoSecondsInHand() {
        assertEquals(new PowerStore(23, false), new PowerStore(23, false).paid(12));
        assertEquals(new PowerStore(12, true), new PowerStore(24, false).paid(12));
    }

    /** A store lighting nothing, or a dark run, pays nothing and is powered, even empty. */
    @Test
    void darkCostsNothing() {
        assertTrue(PowerStore.EMPTY.paid(0).powered());
        assertTrue(new PowerStore(0, false).paid(0).powered());
        assertEquals(0, new PowerStore(0, false).paid(0).stored());
    }

    /** Whatever trickles in, a store that lights again stays lit two seconds at least, so its runs never flicker. */
    @Test
    void neverFlickers() {
        long cost = PowerStore.cost(256, Glow.FULL, PER_STRIP);
        for (long trickle = 0; trickle <= 2 * cost; trickle += cost / 16) {
            assertLitTwoSecondsAtLeast(cost, trickle);
        }
    }

    /** Offered energy fits up to what it holds at most, and none fits in a full store. */
    @Test
    void fillsNoFurtherThanFull() {
        assertEquals(40, new PowerStore(60, true).fits(100, 100));
        assertEquals(10, new PowerStore(60, true).fits(10, 100));
        assertEquals(0, new PowerStore(100, true).fits(10, 100));
        assertEquals(0, new PowerStore(120, true).fits(10, 100));
        assertEquals(new PowerStore(0, false), new PowerStore(5, false).holding(-3));
    }

    /**
     * Pays so much a second for ten minutes, so much more trickling in each second up to full, and fails if, once lit
     * again, it went dark within two seconds.
     */
    private static void assertLitTwoSecondsAtLeast(long cost, long trickle) {
        long capacity = PowerStore.capacity(PER_STRIP);
        PowerStore store = PowerStore.EMPTY;
        int secondsLit = PowerStore.RESUME_SECONDS;
        for (int second = 0; second < 600; second++) {
            PowerStore paid = store.holding(store.stored() + store.fits(trickle, capacity)).paid(cost);
            boolean wentDark = store.powered() && !paid.powered();
            assertFalse(wentDark && secondsLit < PowerStore.RESUME_SECONDS, "a trickle of " + trickle + " flickers");
            boolean relit = paid.powered() && !store.powered();
            secondsLit = relit ? 1 : Math.min(secondsLit + 1, PowerStore.RESUME_SECONDS);
            store = paid;
        }
    }
}

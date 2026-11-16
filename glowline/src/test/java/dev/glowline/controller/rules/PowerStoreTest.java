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
    /** Seconds between a lever's flips, for a lever never flipped in ten minutes' play. */
    private static final int LEVER_ALWAYS_ON = 600;
    /** The most seconds between a lever's flips played, from one up. */
    private static final int LONGEST_LEVER_SECONDS = 5;

    /** Each strip lit costs the same a second, whatever its glow. */
    @Test
    void eachStripCostsTheSame() {
        assertEquals(12, PowerStore.cost(3, PER_STRIP));
        assertEquals(0, PowerStore.cost(0, PER_STRIP));
        assertEquals(0, PowerStore.cost(3, 0));
    }

    /** A store holds a minute of a full run's light. */
    @Test
    void holdsAMinuteOfAFullRun() {
        assertEquals(60 * 256 * PER_STRIP, PowerStore.capacity(PER_STRIP));
        assertEquals(PowerStore.capacity(PER_STRIP), 60 * PowerStore.cost(256, PER_STRIP));
    }

    /** A powered store pays each second while it holds the cost, and is unpowered, keeping what it held, once not. */
    @Test
    void paysWhileItCan() {
        PowerStore store = new PowerStore(25, true).paid(12, Glow.FULL);
        assertEquals(new PowerStore(13, true), store);
        store = store.paid(12, Glow.LOW);
        assertEquals(new PowerStore(1, true), store);
        assertEquals(new PowerStore(1, false), store.paid(12, Glow.FULL));
    }

    /** An unpowered store lights again only once it holds two seconds' cost, paying the first second at once. */
    @Test
    void lightsAgainOnlyWithTwoSecondsInHand() {
        assertEquals(new PowerStore(23, false), new PowerStore(23, false).paid(12, Glow.FULL));
        assertEquals(new PowerStore(12, true), new PowerStore(24, false).paid(12, Glow.FULL));
    }

    /**
     * A dark run pays nothing, and its store is powered only while it holds two seconds of the run's cost, so it says
     * truly whether the run could light; a store lighting no strips is powered, even empty.
     */
    @Test
    void darkPaysNothingButMustBeAbleToLight() {
        assertEquals(new PowerStore(24, true), new PowerStore(24, false).paid(12, Glow.DARK));
        assertEquals(new PowerStore(23, false), new PowerStore(23, true).paid(12, Glow.DARK));
        assertEquals(new PowerStore(0, false), PowerStore.EMPTY.paid(12, Glow.DARK));
        assertTrue(PowerStore.EMPTY.paid(0, Glow.FULL).powered());
        assertTrue(new PowerStore(0, false).paid(0, Glow.DARK).powered());
    }

    /** Whatever trickles in, a store that lights again stays lit two seconds at least, so its runs never flicker. */
    @Test
    void neverFlickers() {
        long cost = PowerStore.cost(256, PER_STRIP);
        for (long trickle = 0; trickle <= 2 * cost; trickle += cost / 16) {
            assertLitTwoSecondsAtLeast(cost, trickle, LEVER_ALWAYS_ON);
        }
    }

    /**
     * Whatever trickles in, and however often a lever turns the run dark and back, a run that lights stays lit two
     * seconds at least unless the lever darkens it, so a lever never has it light for a moment only to go dark.
     */
    @Test
    void neverFlickersWhateverItsLeverDoes() {
        long cost = PowerStore.cost(256, PER_STRIP);
        for (int leverSeconds = 1; leverSeconds <= LONGEST_LEVER_SECONDS; leverSeconds++) {
            for (long trickle = 0; trickle <= 2 * cost; trickle += cost / 16) {
                assertLitTwoSecondsAtLeast(cost, trickle, leverSeconds);
            }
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
     * Plays ten minutes of a run costing so much a second, so much more trickling in each second up to full, its lever
     * flipped every so many seconds, and fails if power darkened the run within two seconds of its lighting. Each
     * second the run shows lit at once where the lever is on and the store powered, as a panel lights its run at once
     * on a lever, and the store pays at the second's end; the first second is no lighting, as a panel pays as soon as
     * it is placed.
     */
    private static void assertLitTwoSecondsAtLeast(long cost, long trickle, int leverSeconds) {
        long capacity = PowerStore.capacity(PER_STRIP);
        PowerStore store = PowerStore.EMPTY;
        int secondsLit = PowerStore.RESUME_SECONDS;
        for (int second = 0; second < 600; second++) {
            boolean leverOn = second / leverSeconds % 2 == 0;
            boolean lit = leverOn && store.powered();
            secondsLit = lit ? secondsLit + 1 : 0;
            PowerStore paid = store.holding(store.stored() + store.fits(trickle, capacity))
                .paid(cost, leverOn ? Glow.FULL : Glow.DARK);
            boolean darkenedByPower = lit && !paid.powered();
            assertFalse(darkenedByPower && secondsLit < PowerStore.RESUME_SECONDS, "a trickle of " + trickle
                + " with a lever flipped every " + leverSeconds + " seconds flickers");
            store = paid;
        }
    }
}

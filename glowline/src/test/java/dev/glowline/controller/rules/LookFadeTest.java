package dev.glowline.controller.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * What a client draws of a run goes from one look to the next by fades (docs/plan.md 4.5): a look seen first is shown
 * whole; a change fades in over a few ticks, more than the 3 every rise and fall takes; and a change asked too soon
 * after the last fade began waits its turn, the latest asked by then winning, each fade starting where the last ended.
 */
class LookFadeTest {
    /** Looks, told apart by name. */
    private static final String DARK = "dark";
    private static final String LIT = "lit";
    private static final String BLUE = "blue";
    /** A moment by the drawing clock, in ticks. */
    private static final double NOW = 100;

    /** The fade takes longer than the 3 ticks every rise and fall takes, and the gap is no shorter than a fade. */
    @Test
    void fadesTakeLongEnoughAndEndBeforeTheNext() {
        assertTrue(LookFade.FADE_TICKS >= 3, "a fade is a one-tick switch");
        assertTrue(LookFade.GAP_TICKS >= LookFade.FADE_TICKS, "a fade may begin before the last one ends");
        assertTrue(2 * LookFade.GAP_TICKS >= 20, "a change and back may take less than a second");
    }

    /** A look seen first is shown whole at once, long settled. */
    @Test
    void aLookSeenFirstShowsWhole() {
        LookFade<String> fade = LookFade.showing(LIT);
        assertEquals(1, fade.share(NOW));
        assertEquals(LIT, fade.to());
        assertTrue(fade.since(NOW) > 1000);
    }

    /** A change fades in over the fade's ticks, from the look shown to the one asked. */
    @Test
    void aChangeFadesIn() {
        LookFade<String> fade = LookFade.showing(DARK).asked(LIT, NOW);
        assertEquals(DARK, fade.from());
        assertEquals(LIT, fade.to());
        assertEquals(0, fade.share(NOW));
        assertEquals(0.5, fade.share(NOW + LookFade.FADE_TICKS / 2));
        assertEquals(1, fade.share(NOW + LookFade.FADE_TICKS));
        assertEquals(1, fade.share(NOW + 2 * LookFade.FADE_TICKS));
    }

    /** Asked the look it fades to, or asked again and again for it, it goes on as it was. */
    @Test
    void theSameLookChangesNothing() {
        LookFade<String> fade = LookFade.showing(DARK).asked(LIT, NOW);
        assertSame(fade, fade.asked(LIT, NOW + 1));
        assertSame(fade, fade.asked(LIT, NOW + 2 * LookFade.GAP_TICKS));
    }

    /**
     * A change asked before the gap since the last fade began is past waits, the latest asked by then winning; the
     * next fade starts from the look the last one ended on.
     */
    @Test
    void aChangeTooSoonWaitsItsTurn() {
        LookFade<String> fade = LookFade.showing(DARK).asked(LIT, NOW);
        LookFade<String> soon = fade.asked(DARK, NOW + 1).asked(BLUE, NOW + LookFade.GAP_TICKS - 1);
        assertSame(fade, soon);
        LookFade<String> due = soon.asked(BLUE, NOW + LookFade.GAP_TICKS);
        assertEquals(LIT, due.from());
        assertEquals(BLUE, due.to());
        assertEquals(0, due.share(NOW + LookFade.GAP_TICKS));
    }
}

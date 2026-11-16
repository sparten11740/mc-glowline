package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * What panels' renderers hand over in a frame is drawn once, at the frame's moment for it (docs/plan.md 4.6): a panel
 * handed over twice in a frame, as a shader pack's shadow pass and then the main pass draw it, is drawn as it was last
 * handed over; and what is handed over after that moment, as by a renderer called in a screen or a preview, is dropped
 * as the next frame begins, not drawn then, a frame late and out of place.
 */
class FrameHandOversTest {
    /** Two panels, told apart by name, and how many may wait at once. */
    private static final String FIRST = "first";
    private static final String SECOND = "second";
    private static final int MOST = 4;

    /** Each panel handed over in a frame is drawn at its moment, once, and none is kept for the next. */
    @Test
    void eachPanelHandedOverIsDrawnOnce() {
        FrameHandOvers<String, String> handOvers = new FrameHandOvers<>(MOST);
        handOvers.newFrame();
        handOvers.handOver(FIRST, "first, main pass");
        handOvers.handOver(SECOND, "second, main pass");
        assertEquals(List.of("first, main pass", "second, main pass"), handOvers.take());
        assertEquals(List.of(), handOvers.take());
    }

    /** A panel handed over again in the same frame is drawn as it was last handed over, not twice. */
    @Test
    void theLastHandOverInAFrameWins() {
        FrameHandOvers<String, String> handOvers = new FrameHandOvers<>(MOST);
        handOvers.newFrame();
        handOvers.handOver(FIRST, "first, shadow pass");
        handOvers.handOver(SECOND, "second, main pass");
        handOvers.handOver(FIRST, "first, main pass");
        assertEquals(List.of("first, main pass", "second, main pass"), handOvers.take());
    }

    /** What is handed over after the frame's moment is dropped as the next frame begins, not drawn in it. */
    @Test
    void whatComesAfterTheMomentIsDropped() {
        FrameHandOvers<String, String> handOvers = new FrameHandOvers<>(MOST);
        handOvers.newFrame();
        handOvers.handOver(FIRST, "first, main pass");
        handOvers.take();
        handOvers.handOver(SECOND, "second, in a screen");
        handOvers.newFrame();
        handOvers.handOver(FIRST, "first, next frame");
        assertEquals(List.of("first, next frame"), handOvers.take());
    }

    /** Should no frame come to drop them, no more than so many wait. */
    @Test
    void noMoreThanSoManyWait() {
        FrameHandOvers<String, Integer> handOvers = new FrameHandOvers<>(MOST);
        for (int panel = 0; panel < 3 * MOST; panel++) {
            handOvers.handOver("panel " + panel, panel);
        }
        assertTrue(handOvers.take().size() <= MOST, "more wait than may");
    }
}

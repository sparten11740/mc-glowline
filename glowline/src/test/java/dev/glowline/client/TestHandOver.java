package dev.glowline.client;

import java.util.function.Supplier;

/**
 * Hands over to {@link OverLight} as {@link OverLight#onFaces} and {@link OverLight#overlay} do, each into its own
 * batch, but gives back what the frame's pass is given for it each frame, which those two hand to each version's
 * drawing within the frame, where only the game can draw it: for the unit tests, in this package and outside it, to
 * read whether what is handed over waits for a light renderer's call or is drawn within the frame. In the unit tests
 * only, so no feature can hand over by it.
 */
public final class TestHandOver {
    private TestHandOver() {
    }

    /** Hands over what lies on the faces of blocks, as the halos do; what the frame's pass is given for it. */
    public static Supplier<LitQuads> onFaces(Supplier<? extends LitQuads> light) {
        return OverLight.orInFrame(OverLight.Batches::onFaces, light);
    }

    /** Hands over what stands over the world, as the laying ghost does; what the frame's pass is given for it. */
    public static Supplier<LitQuads> overlay(Supplier<? extends LitQuads> light) {
        return OverLight.orInFrame(OverLight.Batches::overlay, light);
    }
}

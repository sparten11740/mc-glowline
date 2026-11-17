package dev.glowline.client;

import java.util.function.Supplier;

/**
 * Hands over to {@link OverLight} as {@link OverLight#onFaces} and {@link OverLight#overlay} do, each into its own
 * batch, and gives back what the frame's pass is given, so a unit test can see whether it waits for a light renderer.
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

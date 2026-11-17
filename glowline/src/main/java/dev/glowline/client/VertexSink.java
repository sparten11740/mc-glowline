package dev.glowline.client;

/**
 * What takes the corners of quads, four at a time, each already where it is drawn, in one colour: a version's way of
 * writing vertices, which each version's renderers make, so what they draw is laid out in code shared by every version;
 * or the quads a light renderer draws over its light ({@link OverLight}).
 */
@FunctionalInterface
public interface VertexSink {
    void vertex(float x, float y, float z, int argb);

    /**
     * Whether it takes no more quads, so what writes into it stops, having written what matters most first: the quads
     * a light renderer draws over its light once it holds the most it draws in a frame; a version's way of writing
     * vertices never.
     */
    default boolean full() {
        return false;
    }
}

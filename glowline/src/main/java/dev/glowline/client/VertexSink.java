package dev.glowline.client;

/**
 * What takes the corners of quads, four at a time, each already where it is drawn, in one colour: a version's way of
 * writing vertices, which each version's renderers make, so what they draw is laid out in code shared by every version;
 * or a batch of the quads a light renderer draws over its light ({@link OverLight.Batches}).
 */
@FunctionalInterface
public interface VertexSink {
    void vertex(float x, float y, float z, int argb);

    /**
     * Whether it takes that many more quads, so what writes into it stops before what it could only write in part,
     * having written what matters most first: a batch of the quads a light renderer draws over its light, up to the
     * most it draws in a frame in all its batches together; a version's way of writing vertices takes any number.
     */
    default boolean room(int quads) {
        return true;
    }
}

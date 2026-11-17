package dev.glowline.client;

/**
 * What takes the corners of quads, four at a time, each already where it is drawn, in one colour: a version's way of
 * writing vertices, which each version's renderers make, so what they draw is laid out in code shared by every version;
 * or the quads a light renderer draws over its light ({@code GlowLights.Sink#drawingOverLight}).
 */
@FunctionalInterface
public interface VertexSink {
    void vertex(float x, float y, float z, int argb);
}

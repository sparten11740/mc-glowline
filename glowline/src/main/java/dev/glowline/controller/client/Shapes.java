package dev.glowline.controller.client;

import dev.glowline.client.VertexSink;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Flat shapes drawn on a face, the same on every Minecraft version: rectangles, discs and lines, each in one colour, at
 * full brightness, in the face's own units (across and up from its bottom left corner, and a hair out from it to layer
 * one shape over another), moved to where the face is drawn by a frame. What takes their corners, a version's way of
 * writing vertices, is a {@link Sink}.
 */
public final class Shapes {
    /** What takes the corners of a shape's quads, four at a time, each already where it is drawn. */
    public interface Sink extends VertexSink {
    }

    private final Sink sink;
    private final Matrix4f frame;
    private final Vector3f at = new Vector3f();

    /** Shapes drawn into a sink, moved from the face's units to where it is drawn by a frame. */
    public Shapes(Sink sink, Matrix4f frame) {
        this.sink = sink;
        this.frame = frame;
    }

    /** A rectangle from one corner to the other, so far out. */
    public void rect(double x0, double y0, double x1, double y1, float z, int argb) {
        quad(x0, y0, x1, y0, x1, y1, x0, y1, z, argb);
    }

    /** A disc round a point, of so many pieces. */
    public void disc(double x, double y, double radius, int pieces, float z, int argb) {
        for (int piece = 0; piece < pieces; piece++) {
            double from = 2 * Math.PI * piece / pieces;
            double to = 2 * Math.PI * (piece + 1) / pieces;
            quad(x, y, x + Math.cos(from) * radius, y + Math.sin(from) * radius, x + Math.cos(to) * radius,
                y + Math.sin(to) * radius, x, y, z, argb);
        }
    }

    /** A straight line from one point to another, so wide. */
    public void line(double x0, double y0, double x1, double y1, float z, double width, int argb) {
        double length = Math.hypot(x1 - x0, y1 - y0);
        if (length == 0) {
            return;
        }
        double across = width / 2 / length;
        double nx = -(y1 - y0) * across;
        double ny = (x1 - x0) * across;
        quad(x0 + nx, y0 + ny, x0 - nx, y0 - ny, x1 - nx, y1 - ny, x1 + nx, y1 + ny, z, argb);
    }

    /** A triangle through three points. */
    public void triangle(double x0, double y0, double x1, double y1, double x2, double y2, float z, int argb) {
        quad(x0, y0, x1, y1, x2, y2, x2, y2, z, argb);
    }

    /** A quad through four points, in order round it, counterclockwise as the face is seen from in front. */
    private void quad(double ax, double ay, double bx, double by, double cx, double cy, double dx, double dy, float z,
        int argb) {
        corner(ax, ay, z, argb);
        corner(bx, by, z, argb);
        corner(cx, cy, z, argb);
        corner(dx, dy, z, argb);
    }

    private void corner(double x, double y, float z, int argb) {
        frame.transformPosition((float) x, (float) y, z, at);
        sink.vertex(at.x, at.y, at.z, argb);
    }
}

package dev.glowline.controller.client;

import dev.glowline.client.VertexSink;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The soft halo a lit strip casts on the face it lies on (docs/plan.md 4.6, decision 12): beside each of its bars, two
 * flat quads on that face, one either side, the run's colour showing faintly at the bar's side and fading out to
 * nothing a few pixels away, so a run seems to light the floor or wall round it. Worked out from a bar's box and the
 * face and edge it runs on, and drawn into a version's way of writing vertices, the same on every version.
 */
public final class Halos {
    /** How far a halo reaches out beside a bar, in blocks. */
    private static final double REACH = 3 / 16.0;
    /** How far off the face it lies on a halo is drawn, in blocks, so the face does not hide it. */
    private static final double LIFT = 0.002;
    /** How long a bar's halo is, in blocks: half a block, from the face's middle to its edge, as the bar runs. */
    private static final double HALF = 0.5;
    /** How many corners a quad has, and how many numbers place them. */
    private static final int CORNERS = 4;
    private static final int COORDINATES = 3;

    private Halos() {
    }

    /**
     * The two quads of a bar's halo, each as its four corners' x, y and z, the two at the bar's side first: one quad
     * either side of the bar, on the face it lies on, from the face's middle to the edge the bar runs to, so the halos
     * of a strip's two bars, which overlap at its middle, meet there without doubling. Each quad's corners wind round
     * it facing out of the face, so the side a player sees is the quad's front. The game draws both sides of a quad in
     * the halo's layer on every version, but from 1.21.11 lights the two apart: the front as its corners' normal faces
     * and the back as facing the other way, so with every corner's normal up, as each version's {@code LitDrawing}
     * gives it, a quad seen from its back shows at the ambient share of an entity's light, 0.4, as the halo on one side
     * of each strip did while the quads either side of a bar wound opposite ways.
     */
    public static List<float[]> beside(AABB bar, Direction face, Direction edge) {
        Direction.Axis across = across(face, edge);
        double plane = face.getAxisDirection() == Direction.AxisDirection.NEGATIVE
            ? bar.min(face.getAxis()) + LIFT : bar.max(face.getAxis()) - LIFT;
        boolean toLow = edge.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        double from = toLow ? bar.min(edge.getAxis()) : bar.max(edge.getAxis()) - HALF;
        double to = toLow ? bar.min(edge.getAxis()) + HALF : bar.max(edge.getAxis());
        double low = bar.min(across);
        double high = bar.max(across);
        Direction out = face.getOpposite();
        return List.of(facing(quad(face.getAxis(), edge.getAxis(), across, plane, from, to, low, low - REACH), out),
            facing(quad(face.getAxis(), edge.getAxis(), across, plane, from, to, high, high + REACH), out));
    }

    /**
     * A quad facing a way: its corners as they are where they wind round it counterclockwise seen from that way, else
     * each pair swapped, the two at the bar's side still first.
     */
    static float[] facing(float[] quad, Direction way) {
        if (faces(quad, way)) {
            return quad;
        }
        float[] turned = new float[quad.length];
        int[] order = {1, 0, 3, 2};
        for (int corner = 0; corner < CORNERS; corner++) {
            System.arraycopy(quad, order[corner] * COORDINATES, turned, corner * COORDINATES, COORDINATES);
        }
        return turned;
    }

    /** Whether a quad's corners wind round it counterclockwise seen from a way, so its front faces that way. */
    static boolean faces(float[] quad, Direction way) {
        Vector3f first = new Vector3f(quad[3] - quad[0], quad[4] - quad[1], quad[5] - quad[2]);
        Vector3f second = new Vector3f(quad[6] - quad[3], quad[7] - quad[4], quad[8] - quad[5]);
        Vector3f normal = first.cross(second);
        return normal.dot(way.getStepX(), way.getStepY(), way.getStepZ()) > 0;
    }

    /** The axis across a bar lying on a face and running to one of its edges: neither the face's nor the edge's. */
    static Direction.Axis across(Direction face, Direction edge) {
        return Direction.Axis.values()[3 - face.getAxis().ordinal() - edge.getAxis().ordinal()];
    }

    /** A quad on a face's plane, along an edge from one point to another, across from the bar's side outward. */
    private static float[] quad(Direction.Axis onto, Direction.Axis along, Direction.Axis across, double plane,
        double from, double to, double side, double out) {
        double[][] corners = {{from, side}, {to, side}, {to, out}, {from, out}};
        float[] quad = new float[CORNERS * COORDINATES];
        for (int corner = 0; corner < CORNERS; corner++) {
            quad[corner * COORDINATES + onto.ordinal()] = (float) plane;
            quad[corner * COORDINATES + along.ordinal()] = (float) corners[corner][0];
            quad[corner * COORDINATES + across.ordinal()] = (float) corners[corner][1];
        }
        return quad;
    }

    /**
     * Draws a halo's quad, in blocks from the pose's origin: its two corners at the bar's side in a colour, the two
     * away from it in the same colour faded out.
     */
    public static void draw(VertexSink sink, Matrix4f pose, float[] quad, int argb) {
        Vector3f at = new Vector3f();
        for (int corner = 0; corner < CORNERS; corner++) {
            int i = corner * COORDINATES;
            pose.transformPosition(quad[i], quad[i + 1], quad[i + 2], at);
            sink.vertex(at.x, at.y, at.z, corner < 2 ? argb : argb & 0x00FFFFFF);
        }
    }
}

package dev.glowline.controller.client;

import dev.glowline.client.VertexSink;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The soft halo a lit strip casts on the face it lies on (docs/plan.md 4.6, decision 12, Jan, 6 Dec 2026): flat quads
 * on that face, the run's colour showing faintly at the strip and fading across its block, and on where the face goes
 * on past it, so a run seems to light the floor or wall round it. A strip's halo on a face is laid out once for the
 * strip, round its middle, whichever ways its bars run, so a bend or a branch is covered once over and never twice, nor
 * the block inside a bend's corner, which two strips' halos reach ({@link #around}); a corner strip's beside each of
 * its bars, which lie along its block's edge ({@link #spread}).
 * Drawn into a version's way of writing vertices, the same on every version.
 */
public final class Halos {
    /** How far off the face it lies on a halo is drawn, in blocks, so the face does not hide it. */
    private static final double LIFT = 0.002;
    /** How long a bar's halo is, in blocks: half a block, from the face's middle to its edge, as the bar runs. */
    private static final double HALF = 0.5;
    /** How strongly a halo shows at the edge of its strip's own block, as a share of how strongly at the strip. */
    static final float AT_BLOCK_EDGE = 0.3f;
    /** How far past its strip's block a halo reaches onto the face beside it, where that goes on, in blocks. */
    private static final double BEYOND = 1;
    /** How far past a run's end a halo reaches on, where the face goes on, in blocks: as far as beside the run. */
    private static final double PAST_END = BEYOND + HALF;
    /** How narrow a quad may be and still be drawn, in blocks: none where a bar lies along its block's edge. */
    private static final double NARROWEST = 1e-4;
    /** How many corners a quad has, and how many numbers place them. */
    private static final int CORNERS = 4;
    private static final int COORDINATES = 3;

    private Halos() {
    }

    /**
     * A quad of a halo: its four corners' x, y and z, and how strongly it shows at each, as shares of how strongly the
     * halo shows at the strip.
     */
    public record Quad(float[] corners, float[] shares) {
    }

    /** Which sides of a corner strip's bar the face it lies on goes on past its block, across it: lower, higher. */
    public record Open(boolean low, boolean high) {
    }

    /**
     * The quads of a strip's halo on a face it lies on, never two over one spot: in each quarter of the face round its
     * middle, a quad whole at the middle and along each bar bounding that quarter, fading to {@link #AT_BLOCK_EDGE} at
     * the block's edge away from any bar, so a bend's outer corner is lit as softly as its inner one and a branch adds
     * no quad over another; past each edge where the face goes on with nothing on it, a block further, fading to
     * nothing, or a block and a half where a bar runs out to that edge, the run ending there, so it ends as softly as
     * its sides do, but only the half of the block beside toward the strip's own block where another strip of the run
     * spreads onto that block too from a side, as the two strips either side of a bend do onto the block inside its
     * corner, so that block is lit once, split along its diagonal from the corner they share; and past a corner of the
     * block where the face goes on both ways and past the corner too. Each quad
     * winds round facing out of the face, so the side a player sees is its front: the game draws both sides of a quad
     * in the halo's layer on every version, but from 1.21.11 lights the back as facing the other way, at the ambient
     * share of an entity's light, 0.4. Each keeps its first corner at the strip's side of it and its third across from
     * it, the corners the game splits it along into two triangles, so its fade is alike either side of the split.
     *
     * @param origin   the corner of the strip's block, in blocks from wherever the halo is drawn from
     * @param face     the face of its block it lies on
     * @param arms     the ways its bars run out from the face's middle to an edge: two, or more where it branches
     * @param open     the ways the face goes on past its block, nothing on it there: the block beside shows no whole
     *                 face toward the strip, as a wall would, holds no strip, whose own halo covers it, and the block
     *                 behind that shows a whole face where the strip's face goes on, as a floor does
     * @param diagonal whether the face goes on so past a corner of the block too, given the two ways to it
     * @param shared   whether the block past an edge one way is lit too by another strip of the run past it toward a
     *                 side, square to that way, lying on the same face with no bar running out to that block
     */
    public static List<Quad> around(Vec3 origin, Direction face, Set<Direction> arms, Set<Direction> open,
        BiPredicate<Direction, Direction> diagonal, BiPredicate<Direction, Direction> shared) {
        Face on = new Face(origin, face);
        List<Quad> quads = new ArrayList<>();
        for (Direction[] corner : on.corners()) {
            quads.add(on.quarter(corner[0], corner[1], arms));
        }
        for (Direction way : on.ways()) {
            if (open.contains(way)) {
                quads.addAll(on.past(way, arms, shared));
            }
        }
        for (Direction[] corner : on.corners()) {
            if (open.contains(corner[0]) && open.contains(corner[1]) && diagonal.test(corner[0], corner[1])) {
                quads.add(on.pastCorner(corner[0], corner[1], arms));
            }
        }
        return quads;
    }

    /**
     * A face of a strip's block as a halo is laid out on it: the plane just off it, and points on it by how far along
     * each of the two axes across it, from the block's corner.
     */
    private record Face(Vec3 origin, Direction face) {
        /** The four ways across the face, to the middle of each of its edges, in Direction's order. */
        List<Direction> ways() {
            List<Direction> ways = new ArrayList<>();
            for (Direction way : Direction.values()) {
                if (way.getAxis() != face.getAxis()) {
                    ways.add(way);
                }
            }
            return ways;
        }

        /** The two ways across the face square to one. */
        List<Direction> across(Direction way) {
            return ways().stream().filter(other -> other.getAxis() != way.getAxis()).toList();
        }

        /** The face's four corners, each as the two ways to it, the one on the lower axis first. */
        List<Direction[]> corners() {
            List<Direction[]> corners = new ArrayList<>();
            List<Direction> ways = ways();
            for (Direction one : ways.subList(0, 2)) {
                ways.subList(2, ways.size()).forEach(other -> corners.add(new Direction[] {one, other}));
            }
            return corners;
        }

        /** The quarter of the face between two ways square to each other, round the face's middle. */
        Quad quarter(Direction one, Direction other, Set<Direction> arms) {
            Point oneEdge = Point.MIDDLE.at(one, edge(one));
            Point otherEdge = Point.MIDDLE.at(other, edge(other));
            return quad(new Point[] {Point.MIDDLE, oneEdge, oneEdge.at(other, edge(other)), otherEdge},
                new float[] {1, share(one, arms), AT_BLOCK_EDGE, share(other, arms)});
        }

        /**
         * Past an edge of the face: its two halves, or where another strip of the run past the block there toward one
         * side lights that block too, and the run does not end at this edge, the one triangle of it toward the strip's
         * own block, the other strip lighting the rest; where strips lie past it toward both sides, its two halves.
         */
        List<Quad> past(Direction way, Set<Direction> arms, BiPredicate<Direction, Direction> shared) {
            List<Direction> sides = across(way);
            List<Direction> sharing = sides.stream().filter(side -> shared.test(way, side)).toList();
            if (sharing.size() == 1 && !arms.contains(way)) {
                return List.of(sharedPast(way, sharing.get(0)));
            }
            return sides.stream().map(side -> past(way, side, arms)).toList();
        }

        /**
         * Past an edge of the face, where another strip of the run lights the block there too from a side: the
         * triangle of that block between the corner the two strips share, the corner of the strip's block away from it
         * and the block's corner across from the shared one, fading to nothing there, so the two triangles make the
         * block whole once. A quad with its last corner twice over.
         */
        Quad sharedPast(Direction way, Direction side) {
            Point edgeMiddle = Point.MIDDLE.at(way, edge(way));
            Point common = edgeMiddle.at(side, edge(side));
            Point away = edgeMiddle.at(side.getOpposite(), edge(side.getOpposite()));
            Point opposite = away.at(way, beyond(way, BEYOND));
            return quad(new Point[] {common, opposite, away, away},
                new float[] {AT_BLOCK_EDGE, 0, AT_BLOCK_EDGE, AT_BLOCK_EDGE});
        }

        /** Past an edge of the face, the half of it toward one side, fading to nothing a reach further. */
        Quad past(Direction way, Direction side, Set<Direction> arms) {
            double reach = reach(way, arms);
            Point edgeMiddle = Point.MIDDLE.at(way, edge(way));
            Point edgeCorner = edgeMiddle.at(side, edge(side));
            return quad(new Point[] {edgeMiddle, edgeCorner, edgeCorner.at(way, beyond(way, reach)),
                edgeMiddle.at(way, beyond(way, reach))}, new float[] {share(way, arms), AT_BLOCK_EDGE, 0, 0});
        }

        /** Past a corner of the face, where the face goes on both ways, fading to nothing from the corner. */
        Quad pastCorner(Direction one, Direction other, Set<Direction> arms) {
            Point corner = Point.MIDDLE.at(one, edge(one)).at(other, edge(other));
            Point pastOne = corner.at(one, beyond(one, reach(one, arms)));
            Point pastOther = corner.at(other, beyond(other, reach(other, arms)));
            return quad(new Point[] {corner, pastOne, pastOne.at(other, beyond(other, reach(other, arms))), pastOther},
                new float[] {AT_BLOCK_EDGE, 0, 0, 0});
        }

        /** How strongly the halo shows at the middle of an edge of the face: whole where a bar runs out to it. */
        private static float share(Direction way, Set<Direction> arms) {
            return arms.contains(way) ? 1 : AT_BLOCK_EDGE;
        }

        /** How far past an edge the halo reaches: further where a bar runs out to it, the run ending there. */
        private static double reach(Direction way, Set<Direction> arms) {
            return arms.contains(way) ? PAST_END : BEYOND;
        }

        /** Where the block's edge one way lies along that way's axis, from the block's corner: 0 or 1. */
        private static double edge(Direction way) {
            return way.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
        }

        /** Where a reach past the block's edge one way lies along that way's axis, from the block's corner. */
        private static double beyond(Direction way, double reach) {
            return way.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 + reach : -reach;
        }

        /**
         * A quad through points on the face, each with its share, facing out of the face: wound the other way round
         * where they wind into it, its first and third corners kept.
         */
        private Quad quad(Point[] points, float[] shares) {
            float[] corners = new float[CORNERS * COORDINATES];
            double plane = face.getAxisDirection() == Direction.AxisDirection.NEGATIVE ? LIFT : 1 - LIFT;
            for (int corner = 0; corner < CORNERS; corner++) {
                Vec3 place = points[corner].on(face.getAxis(), plane).add(origin);
                corners[corner * COORDINATES] = (float) place.x;
                corners[corner * COORDINATES + 1] = (float) place.y;
                corners[corner * COORDINATES + 2] = (float) place.z;
            }
            if (faces(corners, face.getOpposite())) {
                return new Quad(corners, shares);
            }
            int[] order = {0, 3, 2, 1};
            float[] turned = new float[corners.length];
            float[] turnedShares = new float[CORNERS];
            for (int corner = 0; corner < CORNERS; corner++) {
                System.arraycopy(corners, order[corner] * COORDINATES, turned, corner * COORDINATES, COORDINATES);
                turnedShares[corner] = shares[order[corner]];
            }
            return new Quad(turned, turnedShares);
        }
    }

    /** A point in a block, by where it lies along each axis from the block's corner. */
    private record Point(double x, double y, double z) {
        /** The block's middle: half a block along each axis. */
        static final Point MIDDLE = new Point(HALF, HALF, HALF);

        /** The same point moved along a way's axis to lie at a place on it. */
        Point at(Direction way, double place) {
            Vec3 moved = on(way.getAxis(), place);
            return new Point(moved.x, moved.y, moved.z);
        }

        /** Where it lies once its place along an axis is set. */
        Vec3 on(Direction.Axis axis, double place) {
            return new Vec3(axis == Direction.Axis.X ? place : x, axis == Direction.Axis.Y ? place : y,
                axis == Direction.Axis.Z ? place : z);
        }
    }

    /**
     * The quads of a corner strip's bar's halo, the bar lying along its block's edge: on the face given, from the bar's
     * side across its strip's own block, fading to {@link #AT_BLOCK_EDGE}, and on a side where that face goes on past
     * the block, a block further onto it, fading to nothing; along the bar from the face's middle to the edge it runs
     * to, so the halos of its two bars meet at the middle without doubling. Each quad faces out of the face, its
     * corners at the bar's side first.
     */
    public static List<Quad> spread(AABB bar, Direction face, Direction edge, Open open) {
        Direction.Axis across = across(face, edge);
        double plane = face.getAxisDirection() == Direction.AxisDirection.NEGATIVE
            ? bar.min(face.getAxis()) + LIFT : bar.max(face.getAxis()) - LIFT;
        boolean toLow = edge.getAxisDirection() == Direction.AxisDirection.NEGATIVE;
        double from = toLow ? bar.min(edge.getAxis()) : bar.max(edge.getAxis()) - HALF;
        double to = toLow ? bar.min(edge.getAxis()) + HALF : bar.max(edge.getAxis());
        double low = bar.min(across);
        double high = bar.max(across);
        double blockLow = Math.floor(low + NARROWEST);
        double blockHigh = blockLow + 1;
        Direction out = face.getOpposite();
        List<Quad> quads = new ArrayList<>();
        side(quads, face.getAxis(), edge.getAxis(), across, plane, from, to, low, blockLow, blockLow - BEYOND,
            open.low(), out);
        side(quads, face.getAxis(), edge.getAxis(), across, plane, from, to, high, blockHigh, blockHigh + BEYOND,
            open.high(), out);
        return quads;
    }

    /** One side's quads of a corner strip's bar's halo: to its block's edge, and past it where the face goes on. */
    private static void side(List<Quad> quads, Direction.Axis onto, Direction.Axis along, Direction.Axis across,
        double plane, double from, double to, double side, double blockEdge, double past, boolean open, Direction out) {
        boolean inside = Math.abs(blockEdge - side) > NARROWEST;
        if (inside) {
            quads.add(new Quad(facing(quad(onto, along, across, plane, from, to, side, blockEdge), out),
                shares(1, AT_BLOCK_EDGE)));
        }
        if (open) {
            quads.add(new Quad(facing(quad(onto, along, across, plane, from, to, blockEdge, past), out),
                shares(inside ? AT_BLOCK_EDGE : 1, 0)));
        }
    }

    /** A quad's shares as {@link #quad} lays its corners out: the two at the bar's side, the two away. */
    private static float[] shares(float near, float far) {
        return new float[] {near, near, far, far};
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

    /**
     * Whether a quad's corners wind round it counterclockwise seen from a way, so its front faces that way: summed over
     * the two triangles from its first corner, so a quad with a corner twice over, a triangle, is read as well.
     */
    static boolean faces(float[] quad, Direction way) {
        Vector3f first = corner(quad, 0);
        Vector3f normal = new Vector3f();
        for (int corner = 1; corner < CORNERS - 1; corner++) {
            normal.add(corner(quad, corner).sub(first).cross(corner(quad, corner + 1).sub(first)));
        }
        return normal.dot(way.getStepX(), way.getStepY(), way.getStepZ()) > 0;
    }

    /** Where one of a quad's corners lies. */
    private static Vector3f corner(float[] quad, int corner) {
        int at = corner * COORDINATES;
        return new Vector3f(quad[at], quad[at + 1], quad[at + 2]);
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

    /** Draws a halo's quad, in blocks from the pose's origin: each corner in a colour as strong as its share of it. */
    public static void draw(VertexSink sink, Matrix4f pose, float[] quad, int argb, float[] shares) {
        Vector3f at = new Vector3f();
        int alpha = argb >>> 24;
        int rgb = argb & 0x00FFFFFF;
        for (int corner = 0; corner < CORNERS; corner++) {
            int i = corner * COORDINATES;
            pose.transformPosition(quad[i], quad[i + 1], quad[i + 2], at);
            sink.vertex(at.x, at.y, at.z, Math.round(alpha * shares[corner]) << 24 | rgb);
        }
    }
}

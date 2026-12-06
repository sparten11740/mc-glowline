package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.strip.rules.StripPath;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * A strip's halo lies on the face its strip lies on: in each quarter of the face round its middle, whole at the middle
 * and along the bars bounding that quarter and fading to a share at the block's edge, so a straight strip, a bend and
 * a branch alike are covered once over; past each edge where the face goes on, a block further, fading out, and a block
 * and a half past a run's end, and the block inside a bend's corner lit once between the two strips beside it; past a
 * corner where the face goes on both ways and past it. A corner strip's halo lies beside its bars along its block's
 * edge.
 */
class HalosTest {
    private static final float PIXEL = 1 / 16f;
    private static final float DELTA = 0.0001f;
    private static final float LIFT = 0.002f;
    private static final float EDGE = Halos.AT_BLOCK_EDGE;
    private static final Vec3 ORIGIN = Vec3.ZERO;
    private static final Set<Direction> STRAIGHT = EnumSet.of(Direction.NORTH, Direction.SOUTH);
    private static final Set<Direction> NONE = EnumSet.noneOf(Direction.class);
    private static final BiPredicate<Direction, Direction> NO_CORNER = (one, other) -> false;
    private static final BiPredicate<Direction, Direction> NOT_SHARED = (way, side) -> false;
    private static final BiPredicate<Direction, Direction> SHARED_ONE_SIDE =
        (way, side) -> side.getAxisDirection() == Direction.AxisDirection.POSITIVE;

    /**
     * A straight floor strip running north to south, the floor going on nowhere: four quarters of its own block, whole
     * at the middle and along the strip's line, at the block's edge beside it as strong as the share there.
     */
    @Test
    void aStraightStripsHaloCoversItsBlockInFourQuarters() {
        List<Halos.Quad> halo = Halos.around(ORIGIN, Direction.DOWN, STRAIGHT, NONE, NO_CORNER, NOT_SHARED);
        assertEquals(4, halo.size());
        assertEquals(1, shareAt(halo, 0.5f, 0.5f), DELTA);
        assertEquals(1, shareAt(halo, 0.5f, 0), DELTA);
        assertEquals(1, shareAt(halo, 0.5f, 1), DELTA);
        assertEquals(EDGE, shareAt(halo, 0, 0.5f), DELTA);
        assertEquals(EDGE, shareAt(halo, 1, 0.5f), DELTA);
        assertEquals(EDGE, shareAt(halo, 0, 0), DELTA);
        assertCoversOnce(halo);
    }

    /**
     * A bend from north to east: its inner corner, between its bars, and its outer corner, across from both, each lie
     * in one quarter, so neither is lit twice nor left dark: the outer corner whole at the middle, fading out every
     * way.
     */
    @Test
    void aBendsCornersAreEachLitOnce() {
        List<Halos.Quad> halo = Halos.around(ORIGIN, Direction.DOWN, EnumSet.of(Direction.NORTH, Direction.EAST),
            NONE, NO_CORNER, NOT_SHARED);
        assertEquals(4, halo.size());
        assertEquals(1, shareAt(halo, 1, 0.5f), DELTA);
        assertEquals(EDGE, shareAt(halo, 0.5f, 1), DELTA);
        assertEquals(EDGE, shareAt(halo, 0, 0.5f), DELTA);
        assertCoversOnce(halo);
    }

    /** A strip branching, three ways or four: still four quarters, whole along every bar. */
    @Test
    void aBranchingStripIsStillCoveredOnce() {
        Set<Direction> tee = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST);
        List<Halos.Quad> halo = Halos.around(ORIGIN, Direction.DOWN, tee, NONE, NO_CORNER, NOT_SHARED);
        assertEquals(4, halo.size());
        assertEquals(1, shareAt(halo, 1, 0.5f), DELTA);
        assertEquals(EDGE, shareAt(halo, 0, 0.5f), DELTA);
        assertCoversOnce(halo);
        Set<Direction> cross = EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST);
        assertCoversOnce(Halos.around(ORIGIN, Direction.DOWN, cross, NONE, NO_CORNER, NOT_SHARED));
    }

    /** Where the floor goes on east and west, the halo reaches a block further each way, fading out from the share. */
    @Test
    void anOpenFloorCarriesTheHaloABlockFurther() {
        List<Halos.Quad> halo = Halos.around(ORIGIN, Direction.DOWN, STRAIGHT,
            EnumSet.of(Direction.EAST, Direction.WEST), NO_CORNER, NOT_SHARED);
        assertEquals(8, halo.size());
        List<Halos.Quad> past = halo.subList(4, 8);
        assertEquals(-1, past.stream().mapToDouble(quad -> min(quad, Direction.Axis.X)).min().orElseThrow(), DELTA);
        assertEquals(2, past.stream().mapToDouble(quad -> max(quad, Direction.Axis.X)).max().orElseThrow(), DELTA);
        assertEquals(EDGE, shareAt(past, 1, 0.5f), DELTA);
        assertEquals(0, shareAt(past, 2, 0.5f), DELTA);
    }

    /**
     * Where the run ends at the strip's north edge and the floor goes on, the halo goes on past the end a block and a
     * half, whole at the end of the strip's line and fading to nothing.
     */
    @Test
    void aRunsEndFadesOutPastIt() {
        List<Halos.Quad> halo = Halos.around(ORIGIN, Direction.DOWN, STRAIGHT, EnumSet.of(Direction.NORTH), NO_CORNER,
            NOT_SHARED);
        List<Halos.Quad> past = halo.subList(4, 6);
        assertEquals(-1.5, past.stream().mapToDouble(quad -> min(quad, Direction.Axis.Z)).min().orElseThrow(), DELTA);
        assertEquals(1, shareAt(past, 0.5f, 0), DELTA);
        assertEquals(EDGE, shareAt(past, 0, 0), DELTA);
        assertEquals(0, shareAt(past, 0.5f, -1.5f), DELTA);
    }

    /**
     * A bend from south to east, its legs a strip running north to south below it and one running west to east beside
     * it: the block inside its corner, south of the one and east of the other, both reach, is lit once over, each strip
     * lighting the triangle of it toward its own block, at each spot as strongly as the stronger of the two strips'
     * halos beside a straight stretch would be there, never the two together, so it shows no brighter than beside a
     * straight stretch of the run and no seam where the triangles meet or where it meets the blocks round it.
     */
    @Test
    void theBlockInsideABendsCornerIsLitOnce() {
        Set<Direction> eastOpen = EnumSet.of(Direction.EAST);
        List<Halos.Quad> below = Halos.around(ORIGIN, Direction.DOWN, STRAIGHT, eastOpen, NO_CORNER,
            (way, side) -> way == Direction.EAST && side == Direction.NORTH);
        List<Halos.Quad> beside = Halos.around(new Vec3(1, 0, -1), Direction.DOWN,
            EnumSet.of(Direction.WEST, Direction.EAST), EnumSet.of(Direction.SOUTH), NO_CORNER,
            (way, side) -> way == Direction.SOUTH && side == Direction.WEST);
        assertEquals(5, below.size());
        assertEquals(5, beside.size());
        List<Halos.Quad> inside = List.of(below.get(4), beside.get(4));
        for (int u = 0; u < 10; u++) {
            for (int v = 0; v < 10; v++) {
                float across = (u + 0.25f) / 10;
                float down = (v + 0.5f) / 10;
                assertEquals(EDGE * (1 - Math.min(across, down)), litAt(inside, 1 + across, down), DELTA,
                    "inside the corner at " + across + "," + down);
            }
        }
    }

    /** Past a corner where the floor goes on both ways and past it, one more quad fades out from the corner. */
    @Test
    void aCornerWhereTheFloorGoesOnBothWaysIsCoveredToo() {
        Set<Direction> open = EnumSet.of(Direction.NORTH, Direction.EAST);
        assertEquals(9, Halos.around(ORIGIN, Direction.DOWN, STRAIGHT, open, (one, other) -> true, NOT_SHARED).size());
        assertEquals(8, Halos.around(ORIGIN, Direction.DOWN, STRAIGHT, open, NO_CORNER, NOT_SHARED).size());
    }

    /** A strip under a ceiling: its halo hangs just below the ceiling. */
    @Test
    void aCeilingStripsHaloHangsBelowTheCeiling() {
        for (Halos.Quad quad : Halos.around(ORIGIN, Direction.UP, EnumSet.of(Direction.WEST, Direction.EAST), NONE,
            NO_CORNER, NOT_SHARED)) {
            assertEquals(1 - LIFT, quad.corners()[1], DELTA);
        }
    }

    /**
     * On every face, whichever ways its bars run, two to four, and whether the face goes on round it or not, every quad
     * faces out of the face, so a player sees its front, which the game lights fully from 1.21.11 where it lights a
     * quad's back at 0.4; shows at each corner no more than whole and no less than nothing; and shows most at its
     * first corner, at the strip's side, the corner it is split from into two triangles.
     */
    @Test
    void everyQuadFacesOutOfItsFace() {
        for (Direction face : Direction.values()) {
            for (Set<Direction> arms : armsOn(face)) {
                assertFacesOut(face, arms);
            }
        }
    }

    /** Each quad of a strip's halo on a face, the face going on round it or not, faces out of it. */
    private static void assertFacesOut(Direction face, Set<Direction> arms) {
        for (Set<Direction> open : List.of(NONE, EnumSet.allOf(Direction.class))) {
            for (Halos.Quad quad : around(face, arms, open)) {
                String where = face + " " + arms + " open " + open;
                assertTrue(Halos.faces(quad.corners(), face.getOpposite()), where);
                float[] shares = quad.shares();
                assertTrue(min(shares) >= 0 && max(shares) <= 1 && shares[0] == max(shares), where);
            }
        }
    }

    /** A strip's halo on a face, the face going on past its corners too, lit once and lit by a strip beside too. */
    private static List<Halos.Quad> around(Direction face, Set<Direction> arms, Set<Direction> open) {
        List<Halos.Quad> quads = new ArrayList<>(Halos.around(ORIGIN, face, arms, open, (one, other) -> true,
            NOT_SHARED));
        quads.addAll(Halos.around(ORIGIN, face, arms, open, (one, other) -> true, SHARED_ONE_SIDE));
        return quads;
    }

    /** A corner strip's bar along its block's edge: its halo starts whole at the bar and fades across its block. */
    @Test
    void aCornerStripsBarAlongItsBlocksEdgeSpreadsAcrossItsBlock() {
        AABB bar = new AABB(0, 0, 0, 2 * PIXEL, PIXEL, 9 * PIXEL);
        List<Halos.Quad> closed = Halos.spread(bar, Direction.DOWN, Direction.NORTH, new Halos.Open(false, false));
        assertEquals(1, closed.size());
        assertEquals(1, max(closed.get(0), Direction.Axis.X), DELTA);
        List<Halos.Quad> open = Halos.spread(bar, Direction.DOWN, Direction.NORTH, new Halos.Open(true, false));
        assertEquals(2, open.size());
        assertEquals(-1, min(open.get(0), Direction.Axis.X), DELTA);
        assertEquals(1, open.get(0).shares()[0], DELTA);
        assertEquals(0, open.get(0).shares()[2], DELTA);
    }

    /** The ways bars may run out on a face: every pair a path makes on it, and three ways and four. */
    private static List<Set<Direction>> armsOn(Direction face) {
        List<Direction> ways = StripPath.endsOf(face).stream().map(StripPath.End::edge).toList();
        List<Set<Direction>> sets = new ArrayList<>();
        for (int one = 0; one < ways.size(); one++) {
            for (int other = one + 1; other < ways.size(); other++) {
                sets.add(EnumSet.of(ways.get(one), ways.get(other)));
            }
        }
        sets.add(EnumSet.of(ways.get(0), ways.get(1), ways.get(2)));
        sets.add(EnumSet.copyOf(ways));
        return sets;
    }

    /** That the quarters of a floor strip's own block are four, each a quarter of it and none over another. */
    private static void assertCoversOnce(List<Halos.Quad> halo) {
        List<Halos.Quad> quarters = halo.subList(0, 4);
        Set<String> seen = new HashSet<>();
        for (Halos.Quad quad : quarters) {
            assertEquals(0.5, max(quad, Direction.Axis.X) - min(quad, Direction.Axis.X), DELTA);
            assertEquals(0.5, max(quad, Direction.Axis.Z) - min(quad, Direction.Axis.Z), DELTA);
            assertTrue(seen.add(min(quad, Direction.Axis.X) + ":" + min(quad, Direction.Axis.Z)), "a quarter twice");
        }
    }

    /** The share any quad of a floor halo shows at a corner lying at a place, all that have one agreeing. */
    private static float shareAt(List<Halos.Quad> quads, float x, float z) {
        Float found = null;
        for (Halos.Quad quad : quads) {
            Float share = cornerShare(quad, x, z);
            boolean agrees = found == null || share == null || Math.abs(found - share) < DELTA;
            assertTrue(agrees, "corners agree at " + x + "," + z);
            found = share != null ? share : found;
        }
        assertTrue(found != null, "a corner at " + x + "," + z);
        return found;
    }

    /**
     * How strongly floor quads show at a spot on the floor, summed over every triangle the game splits them into that
     * the spot lies in, each as strong there as its corners' shares make it.
     */
    private static float litAt(List<Halos.Quad> quads, float x, float z) {
        float lit = 0;
        for (Halos.Quad quad : quads) {
            for (int[] triangle : new int[][] {{0, 1, 2}, {2, 3, 0}}) {
                lit += inTriangle(quad, triangle, x, z);
            }
        }
        return lit;
    }

    /** How strongly a triangle of a floor quad shows at a spot, nothing where the spot lies outside it. */
    private static float inTriangle(Halos.Quad quad, int[] triangle, float x, float z) {
        float[] at = quad.corners();
        float[] xs = new float[3];
        float[] zs = new float[3];
        for (int corner = 0; corner < 3; corner++) {
            xs[corner] = at[triangle[corner] * 3];
            zs[corner] = at[triangle[corner] * 3 + 2];
        }
        float area = (xs[1] - xs[0]) * (zs[2] - zs[0]) - (xs[2] - xs[0]) * (zs[1] - zs[0]);
        if (Math.abs(area) < DELTA) {
            return 0;
        }
        float first = ((xs[1] - x) * (zs[2] - z) - (xs[2] - x) * (zs[1] - z)) / area;
        float second = ((xs[2] - x) * (zs[0] - z) - (xs[0] - x) * (zs[2] - z)) / area;
        float third = 1 - first - second;
        boolean inside = first >= 0 && second >= 0 && third >= 0;
        return inside ? first * quad.shares()[triangle[0]] + second * quad.shares()[triangle[1]]
            + third * quad.shares()[triangle[2]] : 0;
    }

    /** The share a quad shows at its corner lying at a place on the floor, if it has one there. */
    private static Float cornerShare(Halos.Quad quad, float x, float z) {
        for (int corner = 0; corner < 4; corner++) {
            float[] at = quad.corners();
            if (Math.abs(at[corner * 3] - x) < DELTA && Math.abs(at[corner * 3 + 2] - z) < DELTA) {
                return quad.shares()[corner];
            }
        }
        return null;
    }

    private static float min(Halos.Quad quad, Direction.Axis axis) {
        return min(along(quad, axis));
    }

    private static float max(Halos.Quad quad, Direction.Axis axis) {
        return max(along(quad, axis));
    }

    /** A quad's four corners along an axis. */
    private static float[] along(Halos.Quad quad, Direction.Axis axis) {
        float[] at = new float[4];
        for (int corner = 0; corner < 4; corner++) {
            at[corner] = quad.corners()[corner * 3 + axis.ordinal()];
        }
        return at;
    }

    private static float min(float[] values) {
        float least = Float.MAX_VALUE;
        for (float value : values) {
            least = Math.min(least, value);
        }
        return least;
    }

    private static float max(float[] values) {
        float most = -Float.MAX_VALUE;
        for (float value : values) {
            most = Math.max(most, value);
        }
        return most;
    }
}

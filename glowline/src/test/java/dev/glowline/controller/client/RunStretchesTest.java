package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * A panel's runs give their light from straight pieces (docs/plan.md 4.6): a straight run is one piece along its
 * middle, on its face, facing out of it, or a corner run's a quarter block out of its corner, facing out of it; where
 * it is lit strip by strip, pieces of four strips; a turn starts a new stretch, and a run beside it stays its own; and
 * however many pieces a panel's runs make, no more than allowed are left, each bar in exactly one, each piece in the
 * average of its bars' light.
 */
class RunStretchesTest {
    private static final double DELTA = 1e-9;
    /** How far a floor strip's middle lies above the floor, in blocks: half a pixel. */
    private static final double HALF_PIXEL = 1 / 32.0;
    /** The most pieces a panel casts, and the most strips a piece covers lit strip by strip, as RunLights asks. */
    private static final int MOST_PIECES = 32;
    private static final int PIECE_STRIPS = 4;
    /** How far a corner strip's bar stands out of each face meeting at its edge, in blocks: two pixels. */
    private static final double CORNER_DEPTH = 2 / 16.0;
    /** How far a corner run's light comes from out of its corner, in blocks, along the way it faces. */
    private static final double OUT_OF_CORNER = 0.25;
    /** No limit to the strips a piece covers: each stretch whole. */
    private static final int WHOLE = Integer.MAX_VALUE;

    /** A straight run of five floor strips running north is one piece, from its north end to its south end. */
    @Test
    void straightRunIsOnePieceAlongItsMiddle() {
        List<RunStretches.Bar> bars = northward(0, 5);
        List<RunStretches.Piece> pieces = RunStretches.of(bars, WHOLE, MOST_PIECES);
        assertEquals(1, pieces.size());
        RunStretches.Piece piece = pieces.get(0);
        assertVec(new Vec3(0.5, HALF_PIXEL, 0), piece.from());
        assertVec(new Vec3(0.5, HALF_PIXEL, 5), piece.to());
        assertEquals(List.of(Direction.DOWN), piece.faces());
        assertVec(new Vec3(0, 1, 0), piece.facing());
        assertEquals(bars.size(), piece.bars().length);
    }

    /**
     * A run of three corner strips tucked into the edge where a ceiling meets a north wall is one piece lying against
     * both faces, its light facing straight out of the corner, down out of the ceiling and south out of the wall, half
     * each, and coming from a quarter block that way out of the middle of their bars, still within their blocks.
     */
    @Test
    void cornerRunFacesOutOfItsCorner() {
        List<RunStretches.Bar> bars = new ArrayList<>();
        IntStream.range(0, 3).forEach(x -> bars.addAll(underCeilingByNorthWall(new BlockPos(x, 0, 0))));
        List<RunStretches.Piece> pieces = RunStretches.of(bars, WHOLE, MOST_PIECES);
        assertEquals(1, pieces.size());
        RunStretches.Piece piece = pieces.get(0);
        double out = OUT_OF_CORNER * Math.sqrt(0.5);
        assertVec(new Vec3(0, 1 - CORNER_DEPTH / 2 - out, CORNER_DEPTH / 2 + out), piece.from());
        assertVec(new Vec3(3, 1 - CORNER_DEPTH / 2 - out, CORNER_DEPTH / 2 + out), piece.to());
        assertTrue(piece.from().y > 0 && piece.from().z < 1, "within the strips' blocks: " + piece.from());
        assertEquals(List.of(Direction.UP, Direction.NORTH), piece.faces());
        assertVec(new Vec3(0, -Math.sqrt(0.5), Math.sqrt(0.5)), piece.facing());
    }

    /** Lit strip by strip, the same run is cut into four strips and the one left over. */
    @Test
    void stripByStripRunIsCutIntoPiecesOfFour() {
        List<RunStretches.Piece> pieces = RunStretches.of(northward(0, 5), PIECE_STRIPS, MOST_PIECES);
        assertEquals(2, pieces.size());
        assertEquals(4, pieces.get(0).to().z - pieces.get(0).from().z, DELTA);
        assertEquals(8, pieces.get(0).bars().length);
        assertEquals(1, pieces.get(1).to().z - pieces.get(1).from().z, DELTA);
        assertEquals(2, pieces.get(1).bars().length);
    }

    /**
     * Cut strip by strip, the two pieces of a run of five meet in one light: at the join, the light of the bars either
     * side of it, the fourth strip's and the fifth's, for both pieces; at the run's own ends, its end strip's alone.
     */
    @Test
    void piecesMeetInOneLightAtAJoin() {
        List<RunStretches.Bar> bars = northward(0, 5);
        List<RunStretches.Piece> pieces = RunStretches.of(bars, PIECE_STRIPS, MOST_PIECES);
        assertEquals(Set.of(0), stripsAt(bars, pieces.get(0).fromBars()));
        assertEquals(Set.of(3, 4), stripsAt(bars, pieces.get(0).toBars()));
        assertArrayEquals(Arrays.stream(pieces.get(0).toBars()).sorted().toArray(),
            Arrays.stream(pieces.get(1).fromBars()).sorted().toArray());
        assertEquals(Set.of(4), stripsAt(bars, pieces.get(1).toBars()));
    }

    /**
     * A run lit as one is one piece from end to end, its light at either end its end strip's own: the first strip's
     * at the end it starts from, z = 0, and the last strip's at the end it runs to, z = 5.
     */
    @Test
    void wholeRunTakesItsEndStripsLightAtItsEnds() {
        List<RunStretches.Bar> bars = northward(0, 5);
        RunStretches.Piece piece = RunStretches.of(bars, WHOLE, MOST_PIECES).get(0);
        assertEquals(0, piece.from().z, DELTA, "starting where the first strip lies");
        assertEquals(Set.of(0), stripsAt(bars, piece.fromBars()));
        assertEquals(5, piece.to().z, DELTA, "running to where the last strip lies");
        assertEquals(Set.of(4), stripsAt(bars, piece.toBars()));
    }

    /**
     * A run going south and turning east is two stretches: one along x = 0.5 to just past the turning strip's middle,
     * and one along z = 2.5 from just before it; a run lying a block to the side of another stays apart from it.
     */
    @Test
    void turnStartsANewStretchAndRunsBesideStayApart() {
        List<RunStretches.Bar> bars = new ArrayList<>(northward(0, 2));
        bars.addAll(strip("down:north down:east", new BlockPos(0, 0, 2)));
        bars.addAll(strip("down:west down:east", new BlockPos(1, 0, 2)));
        bars.addAll(strip("down:west down:east", new BlockPos(2, 0, 2)));
        List<RunStretches.Piece> pieces = RunStretches.of(bars, WHOLE, MOST_PIECES);
        assertEquals(2, pieces.size());
        assertVec(new Vec3(0.5, HALF_PIXEL, 0), pieces.get(0).from());
        assertVec(new Vec3(0.5, HALF_PIXEL, 2 + 9 / 16.0), pieces.get(0).to());
        assertVec(new Vec3(7 / 16.0, HALF_PIXEL, 2.5), pieces.get(1).from());
        assertVec(new Vec3(3, HALF_PIXEL, 2.5), pieces.get(1).to());

        List<RunStretches.Bar> beside = new ArrayList<>(northward(0, 3));
        beside.addAll(northward(2, 3));
        assertEquals(2, RunStretches.of(beside, WHOLE, MOST_PIECES).size());
    }

    /**
     * A straight run of 200 strips lit strip by strip makes 50 pieces, joined to no more than a panel casts, each still
     * along the run's middle on the floor, together covering the run end to end and every bar once.
     */
    @Test
    void longRunIsJoinedAlongItself() {
        List<RunStretches.Bar> bars = northward(0, 200);
        List<RunStretches.Piece> pieces = RunStretches.of(bars, PIECE_STRIPS, MOST_PIECES);
        assertTrue(pieces.size() <= MOST_PIECES, pieces.size() + " pieces");
        pieces.forEach(piece -> assertEquals(List.of(Direction.DOWN), piece.faces()));
        pieces.forEach(piece -> assertEquals(0.5, piece.from().x, DELTA));
        pieces.forEach(piece -> assertEquals(0.5, piece.to().x, DELTA));
        assertEquals(0, pieces.stream().mapToDouble(piece -> piece.from().z).min().orElseThrow(), DELTA);
        assertEquals(200, pieces.stream().mapToDouble(piece -> piece.to().z).max().orElseThrow(), DELTA);
        assertEveryBarOnce(bars, pieces);
    }

    /**
     * A hundred strips lying apart, each a stretch of its own, are joined to no more than a panel casts, every bar in
     * one; a floor strip joined with a wall strip above it faces no one way.
     */
    @Test
    void scatteredStripsAreJoinedNearEachOther() {
        List<RunStretches.Bar> bars = new ArrayList<>();
        IntStream.range(0, 100).forEach(at -> bars.addAll(strip("down:north down:south",
            new BlockPos(2 * (at % 10), 0, 2 * (at / 10)))));
        List<RunStretches.Piece> pieces = RunStretches.of(bars, WHOLE, MOST_PIECES);
        assertTrue(pieces.size() <= MOST_PIECES, pieces.size() + " pieces");
        pieces.forEach(piece -> assertEquals(List.of(Direction.DOWN), piece.faces()));
        assertEveryBarOnce(bars, pieces);

        List<RunStretches.Bar> floorAndWall = new ArrayList<>(strip("down:north down:south", BlockPos.ZERO));
        floorAndWall.addAll(strip("north:down north:up", new BlockPos(0, 1, 0)));
        List<RunStretches.Piece> one = RunStretches.of(floorAndWall, WHOLE, 1);
        assertEquals(1, one.size());
        assertTrue(one.get(0).faces().isEmpty());
        assertNull(one.get(0).facing());
    }

    /** Bars' light together is the average of theirs: half red and half blue make purple. */
    @Test
    void barsLightIsTheirAverage() {
        assertEquals(0x800080, RunStretches.colour(new int[] {0, 2}, new int[] {0xFF0000, 0x00FF00, 0x0000FF}));
    }

    /** A piece made in one light has its bars' light all together at either end. */
    @Test
    void pieceInOneLightTakesAllItsBarsAtEitherEnd() {
        RunStretches.Piece piece = new RunStretches.Piece(Vec3.ZERO, Vec3.ZERO, List.of(Direction.DOWN),
            new int[] {0, 2});
        assertArrayEquals(piece.bars(), piece.fromBars());
        assertArrayEquals(piece.bars(), piece.toBars());
    }

    /** The bars of a straight run of floor strips running north from z = 0, so many long, at x. */
    private static List<RunStretches.Bar> northward(int x, int length) {
        List<RunStretches.Bar> bars = new ArrayList<>();
        IntStream.range(0, length).forEach(z -> bars.addAll(strip("down:north down:south", new BlockPos(x, 0, z))));
        return bars;
    }

    /** The bars of a plain strip on a path, by its two ends ("down:north down:south"), in the block at a position. */
    private static List<RunStretches.Bar> strip(String ends, BlockPos at) {
        String[] end = ends.split(" ");
        StripPath path = StripPath.between(StripPath.End.parse(end[0]), StripPath.End.parse(end[1]));
        return StripLights.bars(Strip.plain(path)).stream().map(bar -> new RunStretches.Bar(
            bar.box().move(at.getX(), at.getY(), at.getZ()), bar.faces(), bar.edge(), at)).toList();
    }

    /**
     * The two bars of a corner strip lying straight along the edge where a ceiling meets a north wall, in the block at
     * a position: tucked into that edge, from its middle out to its west end and to its east end.
     */
    private static List<RunStretches.Bar> underCeilingByNorthWall(BlockPos at) {
        double overMiddle = CORNER_DEPTH / 2;
        List<Direction> corner = List.of(Direction.UP, Direction.NORTH);
        AABB west = new AABB(0, 1 - CORNER_DEPTH, 0, 0.5 + overMiddle, 1, CORNER_DEPTH);
        AABB east = new AABB(0.5 - overMiddle, 1 - CORNER_DEPTH, 0, 1, 1, CORNER_DEPTH);
        return List.of(new RunStretches.Bar(west.move(at.getX(), at.getY(), at.getZ()), corner, Direction.WEST, at),
            new RunStretches.Bar(east.move(at.getX(), at.getY(), at.getZ()), corner, Direction.EAST, at));
    }

    /** The strips, by their z, of the bars chosen. */
    private static Set<Integer> stripsAt(List<RunStretches.Bar> bars, int[] chosen) {
        return Arrays.stream(chosen).mapToObj(bar -> bars.get(bar).strip().getZ()).collect(Collectors.toSet());
    }

    private static void assertEveryBarOnce(List<RunStretches.Bar> bars, List<RunStretches.Piece> pieces) {
        int[] covered = pieces.stream().flatMapToInt(piece -> Arrays.stream(piece.bars())).sorted().toArray();
        assertArrayEquals(IntStream.range(0, bars.size()).toArray(), covered);
    }

    private static void assertVec(Vec3 expected, Vec3 actual) {
        assertEquals(expected.x, actual.x, DELTA, "x");
        assertEquals(expected.y, actual.y, DELTA, "y");
        assertEquals(expected.z, actual.z, DELTA, "z");
    }
}

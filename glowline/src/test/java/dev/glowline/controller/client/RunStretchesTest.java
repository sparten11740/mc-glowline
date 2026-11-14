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
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * A panel's runs give their light from straight pieces (docs/plan.md 4.6): a straight run is one piece along its
 * middle, on its face; where it is lit strip by strip, pieces of four strips; a turn starts a new stretch, and a run
 * beside it stays its own; and however many pieces a panel's runs make, no more than allowed are left, each bar in
 * exactly one, each piece in the average of its bars' light.
 */
class RunStretchesTest {
    private static final double DELTA = 1e-9;
    /** How far a floor strip's middle lies above the floor, in blocks: half a pixel. */
    private static final double HALF_PIXEL = 1 / 32.0;
    /** The most pieces a panel casts, and the most strips a piece covers lit strip by strip, as RunLights asks. */
    private static final int MOST_PIECES = 32;
    private static final int PIECE_STRIPS = 4;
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
        assertEquals(Direction.DOWN, piece.face());
        assertEquals(bars.size(), piece.bars().length);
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
        pieces.forEach(piece -> assertEquals(Direction.DOWN, piece.face()));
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
        pieces.forEach(piece -> assertEquals(Direction.DOWN, piece.face()));
        assertEveryBarOnce(bars, pieces);

        List<RunStretches.Bar> floorAndWall = new ArrayList<>(strip("down:north down:south", BlockPos.ZERO));
        floorAndWall.addAll(strip("north:down north:up", new BlockPos(0, 1, 0)));
        List<RunStretches.Piece> one = RunStretches.of(floorAndWall, WHOLE, 1);
        assertEquals(1, one.size());
        assertNull(one.get(0).face());
    }

    /** A piece's light is the average of its bars': half red and half blue make purple. */
    @Test
    void pieceLightIsItsBarsAverage() {
        RunStretches.Piece piece = new RunStretches.Piece(Vec3.ZERO, Vec3.ZERO, Direction.DOWN, new int[] {0, 2});
        assertEquals(0x800080, RunStretches.colour(piece, new int[] {0xFF0000, 0x00FF00, 0x0000FF}));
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
            bar.box().move(at.getX(), at.getY(), at.getZ()), bar.face(), bar.edge(), at)).toList();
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

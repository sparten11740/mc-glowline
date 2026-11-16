package dev.glowline.strip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/**
 * Corner strips as a player lays them: running on from a corner run beside them wherever the click lands, or tucked
 * into an edge of the face clicked where the click lands within 3 pixels of it and the face meeting it there holds a
 * strip too; joining and turning the corner strips beside them as strips do, turning round a room's corner by
 * themselves; held while either face at each edge they lie along holds them; and cut and mended by shears.
 *
 * <p>The room: a ceiling over the blocks at y 3, and walls two blocks high along their north side at z -1 and along
 * their east side at x 4, so the blocks at y 3 and z 0 run along the edge where the ceiling meets the north wall, the
 * one at x 3 stands in the room's corner, and those under it down the corner between the walls.
 */
class CornerLayingTest {
    /** The height of the blocks under the ceiling, and the row of them along the north wall. */
    private static final int UNDER = 3;
    /**
     * Where a click on the ceiling's underside lands, from the corner of the block under it: near the north wall, 1
     * pixel off it, and in its middle.
     */
    private static final double[] NEAR_NORTH = {0.5, 1, 1 / 16.0};
    private static final double[] MIDDLE = {0.5, 1, 0.5};
    /** A click 4 pixels off the north wall, too far to tuck a corner strip into its edge. */
    private static final double[] OFF_NORTH = {0.5, 1, 4 / 16.0};
    /** A click near both the north wall and the east wall, nearer the east; and one near the east wall alone. */
    private static final double[] NEARER_EAST = {15.5 / 16, 1, 2 / 16.0};
    private static final double[] NEAR_EAST = {15.5 / 16, 1, 0.5};
    /**
     * Where a click on the north wall lands, from the corner of the block beside it: a pixel under the ceiling, in its
     * middle, and a pixel off the east wall, half way up.
     */
    private static final double[] UNDER_CEILING = {0.5, 15 / 16.0, 0};
    private static final double[] WALL_MIDDLE = {0.5, 0.5, 0};
    private static final double[] BY_THE_CORNER = {15 / 16.0, 0.5, 0};
    /** The block under the ceiling by the east wall, a block south of the room's corner. */
    private static final BlockPos BY_EAST_WALL = new BlockPos(3, UNDER, 1);

    /** A click under the ceiling near the north wall tucks a corner strip into that edge, straight along it. */
    @Test
    void aClickNearAnInsideEdgeLaysACornerStrip() {
        Room room = new Room();
        Map<BlockPos, CornerStrip> laid = room.lay(at(1), NEAR_NORTH, false);
        assertEquals(Map.of(at(1), corner("up-north:west up-north:east")), laid);
    }

    /**
     * A click in the face's middle, 4 pixels off the edge, near an edge whose other face holds nothing, or on a face
     * holding nothing lays no corner strip, leaving the click to a strip on the face.
     */
    @Test
    void elsewhereAClickLaysNoCornerStrip() {
        Room room = new Room();
        assertNull(room.lay(at(1), MIDDLE, false));
        assertNull(room.lay(at(1), OFF_NORTH, false));
        room.blocks.remove(at(1).north());
        assertNull(room.lay(at(1), NEAR_NORTH, false));
        Room open = new Room();
        open.blocks.remove(at(1).above());
        assertNull(open.lay(at(1), NEAR_NORTH, false));
    }

    /**
     * The wall's face takes a click as the ceiling's does: on the north wall a pixel under the ceiling, the same corner
     * strip as on the ceiling a pixel off the wall.
     */
    @Test
    void eitherFaceAtTheEdgeTakesTheClick() {
        Room room = new Room();
        assertEquals(Map.of(at(1), corner("up-north:west up-north:east")), room.layFromWall(at(1), UNDER_CEILING));
    }

    /** Near two edges whose faces both hold, a click aims into the nearer. */
    @Test
    void aClickNearTwoEdgesAimsIntoTheNearer() {
        Room room = new Room();
        assertEquals(CornerPath.Edge.of(Direction.UP, Direction.EAST),
            CornerLaying.aimedAt(room, at(3), Direction.UP, NEARER_EAST));
    }

    /**
     * Beside a corner run, a click anywhere on the next block's ceiling or wall lays the next corner strip, joined on,
     * which stays as it lay; sneaking, it lays none there, leaving the click to a strip on the face.
     */
    @Test
    void aClickBesideACornerRunContinuesIt() {
        Room room = new Room();
        room.place(room.lay(at(0), NEAR_NORTH, false));
        Map<BlockPos, CornerStrip> second = room.lay(at(1), MIDDLE, false);
        assertEquals(List.of(at(1), at(0)), List.copyOf(second.keySet()));
        assertEquals(corner("up-north:west up-north:east"), second.get(at(1)));
        assertEquals(corner("up-north:west up-north:east"), second.get(at(0)));
        room.place(second);
        assertEquals(corner("up-north:west up-north:east"), room.layFromWall(at(2), WALL_MIDDLE).get(at(2)));
        assertNull(room.lay(at(2), MIDDLE, true));
    }

    /**
     * A click on a corner strip itself lays the next one past its free end nearest the click, along its edge; none
     * where both its ends are joined.
     */
    @Test
    void aClickOnACornerStripsFreeEndLaysTheNextPastIt() {
        Room room = new Room();
        room.place(room.lay(at(0), NEAR_NORTH, false));
        room.place(room.lay(at(1), MIDDLE, false));
        assertEquals(end("up-north:east"), CornerLaying.freeEndNear(room, at(1), 0.6, 0.9, 0.1));
        assertEquals(end("up-north:west"), CornerLaying.freeEndNear(room, at(0), 0.6, 0.9, 0.1));
        room.place(room.lay(at(2), MIDDLE, false));
        assertNull(CornerLaying.freeEndNear(room, at(1), 0.6, 0.9, 0.1));
    }

    /**
     * A click on a corner strip by its free end moves on into the block past that end only where that block is free,
     * so never past a wall there, and never sneaking.
     */
    @Test
    void aClickByAFreeEndMovesOnOnlyIntoAFreeBlock() {
        Room room = new Room();
        room.place(room.lay(at(0), NEAR_NORTH, false));
        assertEquals(Direction.EAST, HandLaying.pastCornerEnd(room, at(0), 0.9, 0.9, 0.1, toward -> true, false));
        assertNull(HandLaying.pastCornerEnd(room, at(0), 0.9, 0.9, 0.1, toward -> toward != Direction.EAST, false));
        assertNull(HandLaying.pastCornerEnd(room, at(0), 0.9, 0.9, 0.1, toward -> true, true));
        assertNull(HandLaying.pastCornerEnd(room, at(1), 0.9, 0.9, 0.1, toward -> true, false));
    }

    /**
     * In a room's corner a corner strip turns round the corner by itself rather than stop at the wall: laid alone
     * there, on from a cove along one wall, and joining coves along both walls.
     */
    @Test
    void cornerStripsTurnRoundARoomsCornerByThemselves() {
        Room alone = new Room();
        assertEquals(corner("up-north:west up-east:south"), alone.lay(at(3), NEAR_NORTH, false).get(at(3)));

        Room onFromOneWall = new Room();
        onFromOneWall.place(onFromOneWall.lay(at(2), NEAR_NORTH, false));
        assertEquals(corner("up-north:west up-east:south"), onFromOneWall.lay(at(3), MIDDLE, false).get(at(3)));

        Room betweenTwo = new Room();
        betweenTwo.place(betweenTwo.lay(at(2), NEAR_NORTH, false));
        betweenTwo.place(betweenTwo.lay(new BlockPos(3, UNDER, 2), NEAR_EAST, false));
        betweenTwo.place(betweenTwo.lay(BY_EAST_WALL, MIDDLE, false));
        betweenTwo.place(betweenTwo.lay(at(3), MIDDLE, false));
        assertEquals(corner("up-north:west up-east:south"), betweenTwo.strips.get(at(3)));
        assertEquals(4, StripRuns.walk(betweenTwo, at(2), 64).size());
    }

    /**
     * A corner run's corner strip in a room's corner turns down the corner between the walls to meet a corner strip
     * laid there, joined on from the cove at its other end.
     */
    @Test
    void cornerStripsTurnDownToMeetANewOne() {
        Room room = new Room();
        room.place(room.lay(at(2), NEAR_NORTH, false));
        room.place(room.lay(at(3), MIDDLE, false));
        room.place(room.layFromWall(at(3).below(), BY_THE_CORNER));
        assertEquals(corner("up-north:west north-east:down"), room.strips.get(at(3)));
        assertEquals(corner("north-east:down north-east:up"), room.strips.get(at(3).below()));
    }

    /** Laid sneaking, a corner strip runs straight along its edge and turns nothing. */
    @Test
    void laidAloneTurnsNothing() {
        Room room = new Room();
        room.place(room.lay(at(3), NEAR_NORTH, false));
        Map<BlockPos, CornerStrip> alone = room.lay(new BlockPos(3, UNDER, 2), NEAR_EAST, true);
        assertEquals(Map.of(new BlockPos(3, UNDER, 2), corner("up-east:north up-east:south")), alone);
    }

    /**
     * Shears cut the joint between two corner strips, each end capped, so a corner strip laid on past the cut end joins
     * neither it nor turns it; used again, they mend it.
     */
    @Test
    void shearsCutAndMendCornerJoints() {
        Room room = new Room();
        room.place(room.lay(at(0), NEAR_NORTH, false));
        room.place(room.lay(at(1), NEAR_NORTH, false));
        double[] eastEnd = {1, 1, 0};
        room.strips.putAll(StripShears.shear(room, at(0), eastEnd[0], eastEnd[1], eastEnd[2]));
        assertEquals(List.of(end("up-north:east")), cuts(room.strips.get(at(0))));
        assertEquals(List.of(end("up-north:west")), cuts(room.strips.get(at(1))));
        assertEquals(1, StripRuns.walk(room, at(0), 64).size());
        room.strips.putAll(StripShears.shear(room, at(0), eastEnd[0], eastEnd[1], eastEnd[2]));
        assertEquals(List.of(), cuts(room.strips.get(at(0))));
        assertEquals(2, StripRuns.walk(room, at(0), 64).size());
    }

    /**
     * A corner strip stays while either face at each edge it lies along holds it: under the ceiling alone, or by the
     * wall alone, but not with neither; and one turning round the room's corner, not once the edge it turns onto has
     * neither face.
     */
    @Test
    void heldByEitherFaceAtEachEdge() {
        Room room = new Room();
        CornerStrip along = corner("up-north:west up-north:east");
        assertTrue(along.survives(room, at(1)));
        room.blocks.remove(at(1).north());
        assertTrue(along.survives(room, at(1)));
        room.blocks.add(at(1).north());
        room.blocks.remove(at(1).above());
        assertTrue(along.survives(room, at(1)));
        room.blocks.remove(at(1).north());
        assertFalse(along.survives(room, at(1)));

        CornerStrip turning = corner("up-north:west up-east:south");
        assertTrue(turning.survives(room, at(3)));
        room.blocks.remove(at(3).above());
        room.blocks.remove(at(3).east());
        assertFalse(turning.survives(room, at(3)));
    }

    private static BlockPos at(int x) {
        return new BlockPos(x, UNDER, 0);
    }

    private static CornerPath.End end(String name) {
        return CornerPath.End.parse(name);
    }

    private static CornerStrip corner(String ends) {
        String[] both = ends.split(" ");
        return CornerStrip.plain(CornerPath.between(end(both[0]), end(both[1])));
    }

    /** The ends a corner strip is cut at. */
    private static List<Laid.End> cuts(Laid strip) {
        return strip.ends().stream().filter(strip::cutAt).map(Laid.End.class::cast).toList();
    }

    /** The room, its blocks whole, each holding a strip on any face, and the strips laid in it. */
    private static final class Room implements StripWorld {
        private final Set<BlockPos> blocks = new HashSet<>();
        private final Map<BlockPos, Laid> strips = new HashMap<>();

        Room() {
            for (int x = -2; x <= 4; x++) {
                for (int z = -1; z <= 4; z++) {
                    blocks.add(new BlockPos(x, UNDER + 1, z));
                }
            }
            for (int x = -2; x <= 4; x++) {
                blocks.add(new BlockPos(x, UNDER, -1));
                blocks.add(new BlockPos(x, UNDER - 1, -1));
            }
            for (int z = -1; z <= 4; z++) {
                blocks.add(new BlockPos(4, UNDER, z));
                blocks.add(new BlockPos(4, UNDER - 1, z));
            }
        }

        /**
         * What a click on the ceiling's underside over a block, at a point counted from that block's corner, would lay
         * there as a corner strip.
         */
        @Nullable
        Map<BlockPos, CornerStrip> lay(BlockPos pos, double[] onCeiling, boolean alone) {
            return CornerLaying.lay(this, pos, Direction.UP, onCeiling[0], onCeiling[1], onCeiling[2], alone);
        }

        /**
         * What a click on the north wall's face beside a block, at a point counted from that block's corner, would lay
         * there as a corner strip.
         */
        @Nullable
        Map<BlockPos, CornerStrip> layFromWall(BlockPos pos, double[] onWall) {
            return CornerLaying.lay(this, pos, Direction.NORTH, onWall[0], onWall[1], onWall[2], false);
        }

        /** Lays the corner strips laying one changed, as the game sets them. */
        void place(Map<BlockPos, CornerStrip> laid) {
            strips.putAll(laid);
        }

        @Nullable
        @Override
        public Laid laidAt(BlockPos pos) {
            return strips.get(pos);
        }

        @Override
        public boolean holds(BlockPos pos, Direction face) {
            return blocks.contains(pos.relative(face));
        }
    }
}

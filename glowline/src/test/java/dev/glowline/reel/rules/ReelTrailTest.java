package dev.glowline.reel.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/**
 * The light reel's trail as its player walks: a strip behind each step, running on, joined across corners, picked up
 * walking back, and a chevron on every eighth.
 */
class ReelTrailTest {
    /** Ground that takes a strip on the floor of every block. */
    private static final ReelTrail.Ground EVERYWHERE = cell -> true;

    /** A block along the trail's row, at x 0 and y 1, so many blocks south of z 0. */
    private static BlockPos at(int z) {
        return new BlockPos(0, 1, z);
    }

    /** Has a player walk a trail through blocks, the game laying every strip it asks for; what it asked, each step. */
    private static List<ReelTrail.Step> walk(ReelTrail trail, BlockPos... cells) {
        return Arrays.stream(cells).map(cell -> stepTo(trail, cell)).toList();
    }

    private static ReelTrail.Step stepTo(ReelTrail trail, BlockPos cell) {
        ReelTrail.Step step = trail.stoodIn(cell, EVERYWHERE);
        step.lays().forEach(lay -> trail.laid(lay.at()));
        step.pickUp().ifPresent(trail::pickedUp);
        return step;
    }

    /** Walking south, each block left gets a strip running south, and the block stood in none yet. */
    @Test
    void laysBehindEachStep() {
        ReelTrail trail = new ReelTrail();
        List<ReelTrail.Step> steps = walk(trail, at(0), at(1), at(2));
        assertEquals(ReelTrail.Step.NONE, steps.get(0));
        assertEquals(List.of(new ReelTrail.Lay(at(0), Direction.SOUTH)), steps.get(1).lays());
        assertEquals(List.of(new ReelTrail.Lay(at(1), Direction.SOUTH)), steps.get(2).lays());
        assertEquals(List.of(at(0), at(1)), trail.strips());
    }

    /**
     * Walking back, stepping onto the newest strip lays nothing, and stepping off it onto the one before picks it up,
     * the newest first; the first strip stays, as nothing lies before it.
     */
    @Test
    void picksUpWalkingBack() {
        ReelTrail trail = new ReelTrail();
        walk(trail, at(0), at(1), at(2), at(3));
        List<ReelTrail.Step> back = walk(trail, at(2), at(1), at(0));
        assertEquals(ReelTrail.Step.NONE, back.get(0));
        assertEquals(Optional.of(at(2)), back.get(1).pickUp());
        assertEquals(Optional.of(at(1)), back.get(2).pickUp());
        assertEquals(List.of(at(0)), trail.strips());
        assertEquals(ReelTrail.Step.NONE, stepTo(trail, at(-1)));
    }

    /** Turning back the other way after picking up, the trail goes on laying from the newest strip left. */
    @Test
    void laysAgainAfterTurningBack() {
        ReelTrail trail = new ReelTrail();
        walk(trail, at(0), at(1), at(2), at(3), at(2), at(1));
        walk(trail, at(2), at(3));
        assertEquals(List.of(at(0), at(1), at(2)), trail.strips());
    }

    /** A step across a corner lays a strip in a block beside both, the first the ground takes, so the trail joins. */
    @Test
    void joinsAcrossACorner() {
        BlockPos from = at(0);
        BlockPos to = from.offset(1, 0, 1);
        ReelTrail trail = new ReelTrail();
        trail.stoodIn(from, EVERYWHERE);
        assertEquals(List.of(new ReelTrail.Lay(from, Direction.EAST), new ReelTrail.Lay(from.east(), Direction.SOUTH)),
            trail.stoodIn(to, EVERYWHERE).lays());
        ReelTrail other = new ReelTrail();
        other.stoodIn(from, EVERYWHERE);
        Set<BlockPos> south = Set.of(from.south());
        assertEquals(List.of(new ReelTrail.Lay(from, Direction.SOUTH), new ReelTrail.Lay(from.south(), Direction.EAST)),
            other.stoodIn(to, south::contains).lays());
    }

    /** A jump or a fall further than a block lays the strip left behind alone, leaving a gap; straight up, none. */
    @Test
    void leavesAGapForAJump() {
        ReelTrail trail = new ReelTrail();
        trail.stoodIn(at(0), EVERYWHERE);
        assertEquals(List.of(new ReelTrail.Lay(at(0), Direction.SOUTH)),
            trail.stoodIn(at(3).below(2), EVERYWHERE).lays());
        assertEquals(List.of(), trail.stoodIn(at(3).above(), EVERYWHERE).lays());
    }

    /** Every eighth strip laid carries a chevron, those picked up counting too. */
    @Test
    void marksEveryEighthStrip() {
        ReelTrail trail = new ReelTrail();
        List<Boolean> marked = IntStream.rangeClosed(1, 2 * ReelTrail.CHEVRON_EVERY)
            .mapToObj(z -> trail.laid(at(z))).toList();
        assertTrue(marked.get(ReelTrail.CHEVRON_EVERY - 1));
        assertTrue(marked.get(2 * ReelTrail.CHEVRON_EVERY - 1));
        assertEquals(2, marked.stream().filter(Boolean::booleanValue).count());
        assertEquals(Optional.of(at(7)), trail.before(at(8)));
        assertEquals(Optional.empty(), trail.before(at(1)));
    }

    /** A trail remembers only so many strips, the newest, and forgets the oldest. */
    @Test
    void remembersTheNewestStrips() {
        ReelTrail trail = new ReelTrail();
        IntStream.range(0, ReelTrail.REMEMBERED + 2).forEach(z -> trail.laid(at(z)));
        assertEquals(ReelTrail.REMEMBERED, trail.strips().size());
        assertEquals(at(2), trail.strips().get(0));
    }
}

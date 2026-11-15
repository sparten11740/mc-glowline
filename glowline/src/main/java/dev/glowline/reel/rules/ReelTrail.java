package dev.glowline.reel.rules;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * The trail a light reel lays as its player walks (docs/plan.md 6): a strip on the floor of each block the player
 * leaves, running the way they went on, so each strip joins the one before as track does (the strip's own laying rules
 * join them, up and down steps too); and walked back along, the strips picked up again, the newest first. A step
 * across a corner, from one block to one diagonally beside it, lays a strip in a block beside both as well, so the
 * trail stays joined. A jump or a fall further than a block leaves a gap, and the trail goes on from where the player
 * lands. Every eighth strip laid carries a chevron pointing back along the trail, toward where it began.
 *
 * <p>It knows only blocks and directions: the game lays what it says and tells it what was laid, so the unit tests
 * play it too.
 */
public final class ReelTrail {
    /**
     * The most strips a trail remembers, the newest, so walking back along it picks them up; older ones stay where they
     * lie.
     */
    public static final int REMEMBERED = 1024;
    /** How many strips are laid for each that carries a chevron. */
    public static final int CHEVRON_EVERY = 8;

    /** What the ground lets a reel do: lay a strip in a block, free and with a floor that holds one. */
    @FunctionalInterface
    public interface Ground {
        /** Whether a strip may lie on the floor of a block. */
        boolean takes(BlockPos cell);
    }

    /** A strip to lay on the floor of a block, running the way its player goes on. */
    public record Lay(BlockPos at, Direction facing) {
    }

    /** What a step from one block to another has the reel do: strips to lay, in order, or one to pick up. */
    public record Step(List<Lay> lays, Optional<BlockPos> pickUp) {
        /** A step that has it do nothing. */
        public static final Step NONE = new Step(List.of(), Optional.empty());

        public Step {
            lays = List.copyOf(lays);
        }

        static Step laying(List<Lay> lays) {
            return new Step(lays, Optional.empty());
        }

        static Step pickingUp(BlockPos at) {
            return new Step(List.of(), Optional.of(at));
        }
    }

    /** The strips laid, the newest last, while walking back has not picked them up. */
    private final Deque<BlockPos> laid = new ArrayDeque<>();
    /** How many strips the trail has laid in all, counting those picked up again, for the chevrons. */
    private int laidInAll;
    /** The block its player last stood in on the ground; nothing before the first. */
    @Nullable
    private BlockPos standing;

    /**
     * Its player stands on the ground in a block: what the reel does for the step from where they stood before, if they
     * moved. Walking back off the newest strip onto the one before picks it up; stepping back onto the newest strip, or
     * on from it, lays nothing; leaving any other block lays a strip there, running the way they went.
     */
    public Step stoodIn(BlockPos cell, Ground ground) {
        BlockPos from = standing;
        standing = cell;
        if (from == null || from.equals(cell)) {
            return Step.NONE;
        }
        BlockPos newest = laid.peekLast();
        if (from.equals(newest)) {
            return cell.equals(beforeNewest()) ? Step.pickingUp(from) : Step.NONE;
        }
        return cell.equals(newest) ? Step.NONE : Step.laying(laysLeaving(from, cell, ground));
    }

    /**
     * A strip it asked for is down: remembered, so walking back picks it up. Whether it carries a chevron, pointing
     * back along the trail.
     */
    public boolean laid(BlockPos at) {
        laid.addLast(at.immutable());
        if (laid.size() > REMEMBERED) {
            laid.removeFirst();
        }
        laidInAll++;
        return laidInAll % CHEVRON_EVERY == 0;
    }

    /** Where the strip laid before the one in a block lies, along the trail: where its chevron points; or nothing. */
    public Optional<BlockPos> before(BlockPos at) {
        Iterator<BlockPos> newestFirst = laid.descendingIterator();
        while (newestFirst.hasNext()) {
            if (newestFirst.next().equals(at)) {
                return newestFirst.hasNext() ? Optional.of(newestFirst.next()) : Optional.empty();
            }
        }
        return Optional.empty();
    }

    /** The newest strip was picked up, or is gone: forgotten, so the one before is the newest. */
    public void pickedUp(BlockPos at) {
        if (at.equals(laid.peekLast())) {
            laid.removeLast();
        }
    }

    /** The strips it remembers laying, the oldest first. */
    public List<BlockPos> strips() {
        return List.copyOf(laid);
    }

    /** The strip laid before the newest, where walking back off the newest goes; nothing with fewer than two. */
    @Nullable
    private BlockPos beforeNewest() {
        BlockPos newest = laid.peekLast();
        return newest == null ? null : before(newest).orElse(null);
    }

    /**
     * The strips leaving one block for another lays: one in the block left, running toward the other; across a corner,
     * one in a block beside both as well, where the ground takes one, so the two join; for a jump, a fall or anything
     * further, the one left behind alone, running the way the player went most; straight up or down, none.
     */
    private static List<Lay> laysLeaving(BlockPos from, BlockPos to, Ground ground) {
        int dx = to.getX() - from.getX();
        int dy = to.getY() - from.getY();
        int dz = to.getZ() - from.getZ();
        if (dx == 0 && dz == 0) {
            return List.of();
        }
        boolean acrossCorner = Math.abs(dx) == 1 && Math.abs(dz) == 1 && dy == 0;
        if (!acrossCorner) {
            return List.of(new Lay(from, toward(dx, dz)));
        }
        for (BlockPos beside : List.of(from.offset(dx, 0, 0), from.offset(0, 0, dz))) {
            if (ground.takes(beside)) {
                return List.of(new Lay(from, toward(beside.getX() - from.getX(), beside.getZ() - from.getZ())),
                    new Lay(beside, toward(to.getX() - beside.getX(), to.getZ() - beside.getZ())));
            }
        }
        return List.of(new Lay(from, toward(dx, dz)));
    }

    /** The level way most along a move, east or west before north or south where they are alike. */
    private static Direction toward(int dx, int dz) {
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }
}

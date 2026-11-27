package dev.glowline.compat.luminel.client;

import dev.glowline.controller.client.RunLights;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * The light groups their owners gave up a moment ago, each kept {@link #KEPT_TICKS} with the blocks its lights lay over
 * and its level, so that what casts the same run's light next, a panel taking over a run nothing lit or a run its
 * panel left loose, takes the group on and its lights go on as they were, Luminel easing them, where a group given up
 * and another set in the same tick faded one light out over the other fading in, too bright between. A group not taken
 * in time Luminel's lease takes away, as {@link LuminelSink} leases it for so long.
 *
 * @param <G> what a group is: Luminel's {@code LightGroup} in the sink, anything in a test
 */
final class GivenUpGroups<G> {
    /**
     * How long a group given up is kept for what takes its run over, in client ticks: a run left loose is walked again
     * in the frame its panel goes, and a panel taking a run over casts in its next client tick; but a client fallen
     * behind runs several ticks before the next frame, which Luminel counts the lease by, so a run left loose would
     * find the lights taken away by then were it kept for two (Luminel's review, 27 Nov 2026).
     */
    static final int KEPT_TICKS = 5;
    /**
     * How long a group given up is leased for, in client ticks: a little longer than it is kept by the drawing clock,
     * which runs on wall time while a client catching up ticks ahead of it, so no group is taken once Luminel has let
     * its lights go, to be set again as new, fading in (Luminel's review, 27 Nov 2026).
     */
    static final int LEASED_TICKS = KEPT_TICKS + 2;
    /** How far apart along a piece of a run's light the blocks under it are looked for, in blocks. */
    private static final double POINT_SPACING = 0.5;

    /**
     * A group given up, the level its lights lay in, held weakly so a level left goes, the blocks they lay over, and
     * when, by the drawing clock.
     */
    private record GivenUp<G>(G group, WeakReference<Object> level, Set<BlockPos> blocks, double at) {
    }

    private final List<GivenUp<G>> kept = new ArrayList<>();

    /** Keeps a group given up now, by the drawing clock, its lights having lain over those blocks of a level. */
    void add(G group, Object level, Set<BlockPos> blocks, double now) {
        forgetOld(now);
        kept.add(new GivenUp<>(group, new WeakReference<>(level), blocks, now));
    }

    /**
     * The group given up of late whose lights lay over any of those blocks of the same level, kept no longer; null for
     * none.
     */
    @Nullable
    G take(Object level, Set<BlockPos> blocks, double now) {
        forgetOld(now);
        for (Iterator<GivenUp<G>> all = kept.iterator(); all.hasNext(); ) {
            GivenUp<G> givenUp = all.next();
            if (lay(givenUp, level, blocks)) {
                all.remove();
                return givenUp.group();
            }
        }
        return null;
    }

    /** As {@link #take} finds it, but kept still: what a halo drawn before its owner's first cast is faded by. */
    @Nullable
    G find(Object level, Set<BlockPos> blocks, double now) {
        forgetOld(now);
        return kept.stream().filter(givenUp -> lay(givenUp, level, blocks)).map(GivenUp::group).findFirst()
            .orElse(null);
    }

    /** Whether any group given up of late is kept still, so a halo need look no further where none is. */
    boolean any(double now) {
        forgetOld(now);
        return !kept.isEmpty();
    }

    /** Whether a group given up lay in that level over any of those blocks. */
    private static boolean lay(GivenUp<?> givenUp, Object level, Set<BlockPos> blocks) {
        return givenUp.level().get() == level && !Collections.disjoint(givenUp.blocks(), blocks);
    }

    /** Lets the groups go that were given up {@link #KEPT_TICKS} ago or more, or before the clock started again. */
    private void forgetOld(double now) {
        kept.removeIf(givenUp -> now - givenUp.at() >= KEPT_TICKS || now < givenUp.at());
    }

    /**
     * The blocks the pieces of a run's light pass through, laid out in blocks from a corner, as points along each half
     * a block apart, none at a piece's ends, so a run ending against another shares no block with it.
     */
    static Set<BlockPos> blocksUnder(BlockPos corner, List<RunLights.Shine> shines) {
        Set<BlockPos> blocks = new HashSet<>();
        for (RunLights.Shine shine : shines) {
            addBlocks(blocks, corner, shine);
        }
        return blocks;
    }

    private static void addBlocks(Set<BlockPos> blocks, BlockPos corner, RunLights.Shine shine) {
        Vec3 along = shine.to().subtract(shine.from());
        int points = Math.max(1, (int) Math.ceil(along.length() / POINT_SPACING));
        for (int point = 0; point < points; point++) {
            Vec3 at = shine.from().add(along.scale((point + 0.5) / points));
            blocks.add(BlockPos.containing(corner.getX() + at.x, corner.getY() + at.y, corner.getZ() + at.z));
        }
    }
}

package dev.glowline.strip.rules;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * What shears do to a strip: used near one of its ends, they cut the joint there, the strip's end and the end of the
 * strip it joined each cut and capped, so two runs can meet end to end and stay apart (in different colours, once a run
 * keeps its own); used on a cut end, they mend the joint, both ends joining again.
 */
public final class StripShears {
    private StripShears() {
    }

    /**
     * What shears used on the strip in a block change: the strip and the strip at the joint they cut or mend, each as
     * it lies afterwards; nothing where no strip lies.
     *
     * @param x where on the block the shears touched, from its corner, in blocks; likewise {@code y} and {@code z}
     */
    public static Map<BlockPos, Strip> shear(StripWorld world, BlockPos pos, double x, double y, double z) {
        Strip strip = world.stripAt(pos);
        Map<BlockPos, Strip> changed = new LinkedHashMap<>();
        if (strip == null) {
            return changed;
        }
        StripPath.End end = nearestEnd(strip, x, y, z);
        boolean mend = strip.cutAt(end);
        changed.put(pos, with(strip, end, mend));
        for (StripPath.Joint joint : end.joints(pos)) {
            Strip there = world.stripAt(joint.at());
            boolean partner = there != null && there.path().has(joint.end()) && there.cutAt(joint.end()) == mend;
            if (partner) {
                changed.put(joint.at(), with(there, joint.end(), mend));
            }
        }
        return mended(world, changed);
    }

    /**
     * Whether shears touching a strip at a point on its block mend it: the end nearest is cut. Else they cut it.
     *
     * @param x where on the block the shears touched, from its corner, in blocks; likewise {@code y} and {@code z}
     */
    public static boolean mends(Strip strip, double x, double y, double z) {
        return strip.cutAt(nearestEnd(strip, x, y, z));
    }

    /** The end of a strip nearest a point on its block, where shears touching it there work. */
    private static StripPath.End nearestEnd(Strip strip, double x, double y, double z) {
        return strip.path().ends().stream().min(Comparator.comparingDouble(end -> squaredDistance(end, x, y, z)))
            .orElseThrow();
    }

    /** A strip cut at an end, or mended there. */
    private static Strip with(Strip strip, StripPath.End end, boolean mend) {
        EndKind kind = mend ? EndKind.PLAIN : EndKind.CUT;
        boolean first = end.equals(strip.path().first());
        return new Strip(strip.path(), first ? kind : strip.first(), first ? strip.second() : kind);
    }

    /** The strips cut or mended, each with its corners worked out again by the strips round it now. */
    private static Map<BlockPos, Strip> mended(StripWorld world, Map<BlockPos, Strip> changed) {
        StripWorld after = new StripWorld() {
            @Override
            public Strip stripAt(BlockPos pos) {
                return changed.containsKey(pos) ? changed.get(pos) : world.stripAt(pos);
            }

            @Override
            public boolean holds(BlockPos pos, Direction face) {
                return world.holds(pos, face);
            }
        };
        Map<BlockPos, Strip> settled = new LinkedHashMap<>();
        changed.forEach((at, strip) -> settled.put(at, StripLaying.withEnds(after, at, strip)));
        return settled;
    }

    /**
     * How far an end lies from a point on its block, squared, in square blocks: the end sits at the middle of its face's
     * edge.
     */
    private static double squaredDistance(StripPath.End end, double x, double y, double z) {
        double endX = 0.5 + (end.face().getStepX() + end.edge().getStepX()) * 0.5;
        double endY = 0.5 + (end.face().getStepY() + end.edge().getStepY()) * 0.5;
        double endZ = 0.5 + (end.face().getStepZ() + end.edge().getStepZ()) * 0.5;
        return Math.pow(x - endX, 2) + Math.pow(y - endY, 2) + Math.pow(z - endZ, 2);
    }
}

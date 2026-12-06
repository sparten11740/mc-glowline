package dev.glowline.strip.rules;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * What shears do to a strip of any kind: used near one of its ends, they cut the joint there, the strip's end and
 * the end of the strip it joined each cut and capped, so two runs can meet end to end and stay apart (in different
 * colours, once a run keeps its own); used on a cut end, they mend the joint, both ends joining again. A junction's arm
 * is cut off rather than capped (see {@link JunctionStrip}), and mended, the strip there takes it back, as laying
 * makes a junction (see {@link StripLaying}).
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
    public static Map<BlockPos, Laid> shear(StripWorld world, BlockPos pos, double x, double y, double z) {
        Laid strip = world.laidAt(pos);
        Map<BlockPos, Laid> changed = new LinkedHashMap<>();
        if (strip == null) {
            return changed;
        }
        Laid.End end = nearestEnd(strip, x, y, z);
        boolean mend = strip.cutAt(end);
        EndKind kind = mend ? EndKind.PLAIN : EndKind.CUT;
        changed.put(pos, strip.with(end, kind));
        for (Laid.Joint joint : end.joints(pos)) {
            Laid there = world.laidAt(joint.at());
            boolean partner = there != null && there.ends().contains(joint.end()) && there.cutAt(joint.end()) == mend;
            if (partner) {
                changed.put(joint.at(), there.with(joint.end(), kind));
            }
        }
        if (mend && changed.size() == 1) {
            armBack(world, pos, end, changed);
        }
        return mended(world, changed);
    }

    /**
     * A cut end mended where no strip's end meets it: the strip whose side it runs into takes an arm out to it, where
     * it can, as laying makes a junction.
     */
    private static void armBack(StripWorld world, BlockPos pos, Laid.End end, Map<BlockPos, Laid> changed) {
        for (Laid.Joint joint : end.joints(pos)) {
            JunctionStrip junction = joint instanceof StripPath.Joint flat ? StripLaying.branchedToward(world, flat)
                : null;
            if (junction != null) {
                changed.put(joint.at(), junction);
                return;
            }
        }
    }

    /**
     * Whether shears touching a strip at a point on its block mend it: the end nearest is cut. Else they cut it.
     *
     * @param x where on the block the shears touched, from its corner, in blocks; likewise {@code y} and {@code z}
     */
    public static boolean mends(Laid strip, double x, double y, double z) {
        return strip.cutAt(nearestEnd(strip, x, y, z));
    }

    /** The end of a strip nearest a point on its block, where shears touching it there work. */
    private static Laid.End nearestEnd(Laid strip, double x, double y, double z) {
        return strip.ends().stream().min(Comparator.comparingDouble(end -> squaredDistance(end, x, y, z)))
            .orElseThrow();
    }

    /** The strips cut or mended, each settled again among the strips round it now. */
    private static Map<BlockPos, Laid> mended(StripWorld world, Map<BlockPos, Laid> changed) {
        Overlay<Laid> after = new Overlay<>(world);
        changed.forEach(after::put);
        Map<BlockPos, Laid> settled = new LinkedHashMap<>();
        changed.forEach((at, strip) -> settled.put(at, strip.settled(after, at)));
        return settled;
    }

    /**
     * How far an end lies from a point on its block, squared, in square blocks: the end sits against each face it lies
     * on, at the edge of its block it leaves by.
     */
    static double squaredDistance(Laid.End end, double x, double y, double z) {
        double[] point = {x, y, z};
        double[] sits = {0.5, 0.5, 0.5};
        end.faces().forEach(face -> toward(sits, face));
        toward(sits, end.leaving());
        double squared = 0;
        for (int axis = 0; axis < point.length; axis++) {
            squared += Math.pow(point[axis] - sits[axis], 2);
        }
        return squared;
    }

    /** Moves a point from its block's middle half a block toward a side, out to that side's face. */
    private static void toward(double[] point, Direction side) {
        point[0] += side.getStepX() * 0.5;
        point[1] += side.getStepY() * 0.5;
        point[2] += side.getStepZ() * 0.5;
    }
}

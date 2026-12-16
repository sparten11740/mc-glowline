package dev.glowline.strip;

import dev.glowline.strip.rules.JunctionShape;
import dev.glowline.strip.rules.JunctionStrip;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A strip's outline, as it is drawn: a bar out from the middle of each face it lies on to each of its ends, as
 * tools/resources/strip.mjs draws it, for aiming at the strip and breaking it; a junction's likewise, to each arm.
 * Nothing bumps into it, as nothing bumps into rails (its block has no collision). The bit past its block that fills a
 * corner round the outside of a block is left out, a pixel outside its block; what draws light over a strip covers it
 * as well ({@link #corners}).
 */
final class StripShapes {
    /** How thick a bar is, out from the face it lies on, in pixels. */
    private static final int THICKNESS = 1;
    /** How wide a bar is, in pixels. */
    private static final int WIDTH = 2;
    /** The pixels across a block, and to its middle. */
    private static final double PIXELS = 16;
    private static final double MIDDLE = PIXELS / 2;
    /** Each path's bars, by its number, worked out once. */
    private static final List<VoxelShape> BARS = StripPath.ALL.stream().map(path -> shapeOf(path.arms())).toList();
    /** Each junction shape's bars, by its number, worked out once. */
    private static final List<VoxelShape> JUNCTION_BARS = JunctionShape.ALL.stream()
        .map(shape -> shapeOf(shape.arms())).toList();

    private StripShapes() {
    }

    /** A strip's shape, from its state. */
    static VoxelShape of(BlockState state) {
        return BARS.get(state.getValue(StripStates.PATH));
    }

    /** A junction's shape, its bars out to each of its arms. */
    static VoxelShape junction(JunctionShape shape) {
        return JUNCTION_BARS.get(shape.number());
    }

    /** The bars of a strip as it would lie, as its outline has them, from its block's corner. */
    static List<StripLights.Bar> bars(Strip strip) {
        return barsOf(strip.path().arms());
    }

    /** The bars of a junction, one out to each of its arms, from its block's corner. */
    static List<StripLights.Bar> bars(JunctionStrip junction) {
        return barsOf(junction.shape().arms());
    }

    /**
     * The bits past a strip's block that fill the corner at each end where it goes on round the outside of a block, as
     * it is drawn there, from its block's corner.
     */
    static List<AABB> corners(Strip strip) {
        return strip.wraps().stream().map(end -> box(axis -> cornerSpan(axis, end.face(), end.edge()))).toList();
    }

    private static List<StripLights.Bar> barsOf(List<StripPath.Arm> arms) {
        return arms.stream()
            .map(arm -> new StripLights.Bar(arm(arm.face(), arm.edge()).bounds(), List.of(arm.face()), arm.edge()))
            .toList();
    }

    private static VoxelShape shapeOf(List<StripPath.Arm> arms) {
        VoxelShape shape = Shapes.empty();
        for (StripPath.Arm arm : arms) {
            shape = Shapes.or(shape, arm(arm.face(), arm.edge()));
        }
        return shape;
    }

    /** A bar lying on a face, from its middle out to the edge toward a side, in the block's sixteenths. */
    static VoxelShape arm(Direction face, Direction edge) {
        return Shapes.create(box(axis -> span(axis, face, edge)));
    }

    /** A box from where it spans along each axis, in pixels, in the block's sixteenths. */
    private static AABB box(Function<Direction.Axis, double[]> spanOf) {
        double[] low = new double[3];
        double[] high = new double[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            double[] span = spanOf.apply(axis);
            low[axis.ordinal()] = span[0];
            high[axis.ordinal()] = span[1];
        }
        return new AABB(low[0] / PIXELS, low[1] / PIXELS, low[2] / PIXELS, high[0] / PIXELS, high[1] / PIXELS,
            high[2] / PIXELS);
    }

    /**
     * Where a bar spans along an axis: across its thickness against the face it lies on, from the middle out to the
     * edge it runs toward, or across its width.
     */
    private static double[] span(Direction.Axis axis, Direction face, Direction edge) {
        if (axis == face.getAxis()) {
            boolean far = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            return far ? new double[] {PIXELS - THICKNESS, PIXELS} : new double[] {0, THICKNESS};
        }
        if (axis == edge.getAxis()) {
            boolean far = edge.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            return far ? new double[] {MIDDLE - WIDTH / 2.0, PIXELS} : new double[] {0, MIDDLE + WIDTH / 2.0};
        }
        return new double[] {MIDDLE - WIDTH / 2.0, MIDDLE + WIDTH / 2.0};
    }

    /**
     * Where the bit filling a corner past a bar's edge spans along an axis: outside its block, as far beyond the edge
     * as a bar is thick, else as the bar does.
     */
    private static double[] cornerSpan(Direction.Axis axis, Direction face, Direction edge) {
        if (axis == edge.getAxis()) {
            boolean far = edge.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            return far ? new double[] {PIXELS, PIXELS + THICKNESS} : new double[] {-THICKNESS, 0};
        }
        return span(axis, face, edge);
    }
}

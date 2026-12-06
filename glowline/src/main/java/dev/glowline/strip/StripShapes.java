package dev.glowline.strip;

import dev.glowline.strip.rules.JunctionShape;
import dev.glowline.strip.rules.JunctionStrip;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A strip's outline, as it is drawn: a bar out from the middle of each face it lies on to each of its ends, as
 * tools/resources/strip.mjs draws it, for aiming at the strip and breaking it; a junction's likewise, to each arm.
 * Nothing bumps into it, as nothing bumps into rails (its block has no collision). The bit past its block that fills a
 * corner round the outside of a block is left out, a pixel outside its block.
 */
final class StripShapes {
    /** How thick a bar is, out from the face it lies on, in pixels. */
    private static final int THICKNESS = 1;
    /** How wide a bar is, in pixels. */
    private static final int WIDTH = 2;
    /** The pixels across a block, and to its middle. */
    private static final double PIXELS = 16;
    private static final double MIDDLE = PIXELS / 2;
    /**
     * A chevron's tip: how far it lies from a face's middle toward the end it points to, in pixels; how many rows of
     * pixels the chevron has, each a pixel further back and a pixel wider either side; and how far it stands over its
     * bar, in pixels, so it shows on the bar and its wings over what the strip lies on.
     */
    private static final int CHEVRON_TIP = 5;
    private static final int CHEVRON_ROWS = 3;
    private static final double CHEVRON_RISE = 0.5;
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
        double[] low = new double[3];
        double[] high = new double[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            double[] span = span(axis, face, edge);
            low[axis.ordinal()] = span[0];
            high[axis.ordinal()] = span[1];
        }
        return Shapes.box(low[0] / PIXELS, low[1] / PIXELS, low[2] / PIXELS, high[0] / PIXELS, high[1] / PIXELS,
            high[2] / PIXELS);
    }

    /**
     * A chevron on a strip's bar toward an end, pointing to it, in the block's fractions: a tip as wide as the bar,
     * then rows a pixel further back and a pixel wider either side, standing just over the bar.
     */
    static List<AABB> chevron(Direction face, Direction edge) {
        List<AABB> boxes = new ArrayList<>();
        double left = MIDDLE - WIDTH / 2.0;
        double right = MIDDLE + WIDTH / 2.0;
        for (int row = 0; row < CHEVRON_ROWS; row++) {
            double[] along = toward(edge, CHEVRON_TIP - row - 1, CHEVRON_TIP - row);
            if (row == 0) {
                boxes.add(over(face, edge, along, new double[] {left, right}));
            } else {
                boxes.add(over(face, edge, along, new double[] {left - row, left - row + 1}));
                boxes.add(over(face, edge, along, new double[] {right + row - 1, right + row}));
            }
        }
        return boxes;
    }

    /** Where so many pixels from a face's middle toward an edge span along the edge's axis, the nearer first. */
    private static double[] toward(Direction edge, double from, double to) {
        boolean far = edge.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return far ? new double[] {MIDDLE + from, MIDDLE + to} : new double[] {MIDDLE - to, MIDDLE - from};
    }

    /**
     * A box just over a bar lying on a face, spanning along the axis of the edge it runs to and across it as given, in
     * pixels, in the block's fractions.
     */
    private static AABB over(Direction face, Direction edge, double[] along, double[] across) {
        double[] low = new double[3];
        double[] high = new double[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            double[] span = axis == face.getAxis() ? overBar(face) : axis == edge.getAxis() ? along : across;
            low[axis.ordinal()] = span[0] / PIXELS;
            high[axis.ordinal()] = span[1] / PIXELS;
        }
        return new AABB(low[0], low[1], low[2], high[0], high[1], high[2]);
    }

    /** Where just over a bar spans out from the face it lies on, in pixels. */
    private static double[] overBar(Direction face) {
        boolean far = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return far ? new double[] {PIXELS - THICKNESS - CHEVRON_RISE, PIXELS - THICKNESS}
            : new double[] {THICKNESS, THICKNESS + CHEVRON_RISE};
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
}

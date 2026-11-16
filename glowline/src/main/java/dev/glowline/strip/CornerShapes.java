package dev.glowline.strip;

import dev.glowline.strip.rules.CornerPath;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A corner strip's outline, as it is drawn: a square bar tucked into each edge it lies along, out from the edge's
 * middle to each of its ends, as tools/resources/strip.mjs draws it, for aiming at the corner strip and breaking it.
 * Nothing bumps into it, as nothing bumps into a strip.
 */
final class CornerShapes {
    /** How far a bar stands out from each face meeting at its edge, in pixels: as wide as a strip's bar. */
    private static final int THICKNESS = 2;
    /** The pixels across a block, and to its middle. */
    private static final double PIXELS = 16;
    private static final double MIDDLE = PIXELS / 2;
    /** Each path's outline, by its number, worked out once. */
    private static final List<VoxelShape> OUTLINES = CornerPath.ALL.stream().map(CornerShapes::outline).toList();

    private CornerShapes() {
    }

    /** A corner strip's shape, from its state. */
    static VoxelShape of(BlockState state) {
        return OUTLINES.get(state.getValue(CornerStates.PATH));
    }

    /**
     * The bars of a corner strip lying along a path, from its block's corner: each lying against both faces meeting at
     * its edge, and running out toward a corner of the block.
     */
    static List<StripLights.Bar> bars(CornerPath path) {
        return path.arms().stream().map(arm -> new StripLights.Bar(box(arm), arm.edge().faces(), arm.toward()))
            .toList();
    }

    private static VoxelShape outline(CornerPath path) {
        VoxelShape shape = Shapes.empty();
        for (CornerPath.Arm arm : path.arms()) {
            shape = Shapes.or(shape, Shapes.create(box(arm)));
        }
        return shape;
    }

    /** A bar tucked into an edge, from its middle out to its end toward a side, in the block's fractions. */
    static AABB box(CornerPath.Arm arm) {
        double[] low = new double[3];
        double[] high = new double[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            double[] span = span(axis, arm);
            low[axis.ordinal()] = span[0] / PIXELS;
            high[axis.ordinal()] = span[1] / PIXELS;
        }
        return new AABB(low[0], low[1], low[2], high[0], high[1], high[2]);
    }

    /**
     * Where a bar spans along an axis, in pixels: out from each face meeting at its edge, or from the edge's middle out
     * to the end it runs toward.
     */
    private static double[] span(Direction.Axis axis, CornerPath.Arm arm) {
        for (Direction face : arm.edge().faces()) {
            if (axis == face.getAxis()) {
                return toward(face, PIXELS - THICKNESS);
            }
        }
        return toward(arm.toward(), MIDDLE - THICKNESS / 2.0);
    }

    /** From so many pixels short of a side of a block out to that side, along its axis, in pixels. */
    private static double[] toward(Direction side, double from) {
        boolean far = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return far ? new double[] {from, PIXELS} : new double[] {0, PIXELS - from};
    }
}

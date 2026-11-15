package dev.glowline.controller;

import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Where a controller's face is, the same on the server, which makes out what a touch landed on, and on clients, which
 * draw it: a slim panel against the block it hangs on, on a wall, a floor or a ceiling, its face toward the room. Seen
 * from in front, its face runs right and up as a viewer standing before it sees it: on a wall, up is up; on a floor,
 * up is away from the player who put it there, and on a ceiling back toward them, as each reads to them looking down
 * or up at it, so its tiles are never upside down to whoever placed it. A contraption that turns it round may leave it
 * turned from that by quarter turns ({@link PanelBlock#TURN}), as it was drawn while turning.
 *
 * @param out   the way its face looks, away from what it hangs on
 * @param right the way its face runs to the viewer's right
 * @param up    the way its face runs up, as the viewer sees it
 */
public record PanelFace(Direction out, Direction right, Direction up) {
    /** How thick the panel is, out from what it hangs on, in blocks. */
    public static final double THICKNESS = 1 / 16.0;

    /** The face of a controller in a state. */
    public static PanelFace of(BlockState state) {
        return upright(state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE),
            state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING)).clockwise(state.getValue(PanelBlock.TURN));
    }

    /**
     * A controller's state turned or mirrored, as a structure is placed or a contraption that turned it sets it down:
     * its face looks and runs up where the turn takes the ways its old face looked and ran up, so it stays as it was
     * drawn while turning. A floor's or a ceiling's facing says which way its face runs up; on a wall, it is turned
     * from upright by quarter turns.
     */
    public static BlockState turned(BlockState state, UnaryOperator<Direction> turn) {
        PanelFace face = of(state);
        Direction out = turn.apply(face.out);
        Direction up = turn.apply(face.up);
        if (out.getAxis() == Direction.Axis.Y) {
            boolean floor = out == Direction.UP;
            return hung(state, floor ? AttachFace.FLOOR : AttachFace.CEILING, floor ? up : up.getOpposite(), 0);
        }
        PanelFace upright = upright(AttachFace.WALL, out);
        int quarters = IntStream.range(0, 4).filter(quarter -> upright.clockwise(quarter).up == up).findFirst()
            .orElseThrow();
        return hung(state, AttachFace.WALL, out, quarters);
    }

    /** A controller's state hung on a face of what holds it, facing a way, turned so many quarter turns. */
    private static BlockState hung(BlockState state, AttachFace face, Direction facing, int quarters) {
        return state.setValue(FaceAttachedHorizontalDirectionalBlock.FACE, face)
            .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, facing).setValue(PanelBlock.TURN, quarters);
    }

    /** The face of a controller hung on a face of what holds it, facing a way, as a player hangs it. */
    private static PanelFace upright(AttachFace face, Direction facing) {
        if (face == AttachFace.FLOOR) {
            return new PanelFace(Direction.UP, facing.getClockWise(), facing);
        }
        if (face == AttachFace.CEILING) {
            return new PanelFace(Direction.DOWN, facing.getClockWise(), facing.getOpposite());
        }
        return new PanelFace(facing, facing.getCounterClockWise(), Direction.UP);
    }

    /** Turned so many quarter turns clockwise, as seen from in front: each takes its up where its right was. */
    private PanelFace clockwise(int quarters) {
        PanelFace now = this;
        for (int quarter = 0; quarter < quarters; quarter++) {
            now = new PanelFace(out, now.up.getOpposite(), now.right);
        }
        return now;
    }

    /** The box it fills in its block: flat against what it hangs on, the whole block across. */
    public AABB box() {
        Vec3 back = Vec3.atCenterOf(BlockPos.ZERO).relative(out, -0.5);
        Vec3 front = back.relative(out, THICKNESS);
        Vec3 corner = step(right, 0.5).add(step(up, 0.5));
        return new AABB(back.subtract(corner), front.add(corner));
    }

    /**
     * Where a point on its block touches its face, across and up from the face's bottom left corner, in blocks; nothing
     * for a point touching another side.
     *
     * @param hit  the point touched, from the block's corner, in blocks
     * @param side the side of the block touched
     */
    @Nullable
    public double[] touched(Vec3 hit, Direction side) {
        if (side != out) {
            return null;
        }
        Vec3 from = hit.subtract(0.5, 0.5, 0.5);
        return new double[] {dot(from, right) + 0.5, dot(from, up) + 0.5};
    }

    /**
     * Its face's frame in its block: from a point across, up and out from the face's bottom left corner, each in
     * blocks, to the point in the block, from its corner.
     */
    public Matrix4f frame() {
        Vec3 origin = Vec3.atCenterOf(BlockPos.ZERO).relative(out, THICKNESS - 0.5).subtract(step(right, 0.5))
            .subtract(step(up, 0.5));
        return new Matrix4f(
            right.getStepX(), right.getStepY(), right.getStepZ(), 0,
            up.getStepX(), up.getStepY(), up.getStepZ(), 0,
            out.getStepX(), out.getStepY(), out.getStepZ(), 0,
            (float) origin.x, (float) origin.y, (float) origin.z, 1);
    }

    private static Vec3 step(Direction way, double by) {
        return new Vec3(way.getStepX() * by, way.getStepY() * by, way.getStepZ() * by);
    }

    private static double dot(Vec3 point, Direction way) {
        return point.x * way.getStepX() + point.y * way.getStepY() + point.z * way.getStepZ();
    }
}

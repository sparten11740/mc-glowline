package dev.glowline.controller;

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
 * or up at it, so its tiles are never upside down to whoever placed it.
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
        AttachFace face = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE);
        Direction facing = state.getValue(FaceAttachedHorizontalDirectionalBlock.FACING);
        if (face == AttachFace.FLOOR) {
            return new PanelFace(Direction.UP, facing.getClockWise(), facing);
        }
        if (face == AttachFace.CEILING) {
            return new PanelFace(Direction.DOWN, facing.getClockWise(), facing.getOpposite());
        }
        return new PanelFace(facing, facing.getCounterClockWise(), Direction.UP);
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

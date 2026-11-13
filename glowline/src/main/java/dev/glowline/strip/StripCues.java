package dev.glowline.strip;

import dev.glowline.strip.rules.StripPath;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * What a player hears and sees as strips join, each cue both a sound and a picture, so that a player who cannot read
 * follows them too: a crisp snap where a strip laid joins another, a glint of sparks at each joint it makes, and a
 * glint on each strip it joins, which turned to meet it where it had to, so a player sees what laying it changed.
 * Shears cutting a joint snip, the cap they leave showing it; mending one snaps and glints as a joint laid does.
 */
final class StripCues {
    /** How loud the snap is, and how high, against a lever's click. */
    private static final float SNAP_VOLUME = 0.5F;
    private static final float SNAP_PITCH = 1.8F;
    /** How many sparks a glint is, and how far they scatter from where it is, in blocks. */
    private static final int GLINT_SPARKS = 3;
    private static final double GLINT_SCATTER = 0.08;
    /** How far a glint sits out from a block's middle toward the face a strip lies on, in blocks. */
    private static final double ON_FACE = 0.45;

    private StripCues() {
    }

    /**
     * Cues a strip laid: where it joins strips, a snap and a glint at each joint, and a glint on each strip it met;
     * laid on its own, nothing beyond the block's own sound.
     */
    static void laid(ServerLevel level, BlockPos pos, List<StripPath.End> joints, Collection<BlockPos> met) {
        if (joints.isEmpty()) {
            return;
        }
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, SNAP_VOLUME, SNAP_PITCH);
        joints.forEach(end -> glint(level, pos, end.face(), end.edge(), 0.5));
        met.stream().filter(at -> !at.equals(pos)).forEach(at -> glintOn(level, at));
    }

    /** Cues shears used on a strip: a snip where they cut a joint, a snap and glints where they mended one. */
    static void sheared(ServerLevel level, BlockPos pos, boolean mended, Collection<BlockPos> changed) {
        if (mended) {
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, SNAP_VOLUME, SNAP_PITCH);
            changed.forEach(at -> glintOn(level, at));
        } else {
            level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1, 1);
        }
    }

    /** A glint on the strip in a block, at the middle of the first face it lies on. */
    private static void glintOn(ServerLevel level, BlockPos at) {
        StripPath path = StripStates.path(level.getBlockState(at));
        glint(level, at, path.first().face(), path.first().edge(), 0);
    }

    /** A glint on a strip lying on a face, at its middle or toward one of its edges. */
    private static void glint(ServerLevel level, BlockPos pos, Direction face, Direction edge, double towardEdge) {
        double x = pos.getX() + 0.5 + face.getStepX() * ON_FACE + edge.getStepX() * towardEdge;
        double y = pos.getY() + 0.5 + face.getStepY() * ON_FACE + edge.getStepY() * towardEdge;
        double z = pos.getZ() + 0.5 + face.getStepZ() * ON_FACE + edge.getStepZ() * towardEdge;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, GLINT_SPARKS, GLINT_SCATTER, GLINT_SCATTER,
            GLINT_SCATTER, 0);
    }
}

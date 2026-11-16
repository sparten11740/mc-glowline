package dev.glowline.strip;

import dev.glowline.strip.rules.Laid;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * What a player hears and sees as strips join, each cue both a sound and a picture, so that a player who cannot read
 * follows them too: a crisp snap where a strip laid joins another, a glint of sparks at each joint it makes, and a
 * glint on each strip it joins, which turned to meet it where it had to, so a player sees what laying it changed.
 * Shears cutting a joint snip, the cap they leave showing it; mending one snaps and glints as a joint laid does. A
 * strip laid where nothing can hold it gives a dull thunk and a puff of grey smoke, and is not laid.
 */
final class StripCues {
    /** How loud the snap is, and how high, against a lever's click. */
    private static final float SNAP_VOLUME = 0.5F;
    private static final float SNAP_PITCH = 1.8F;
    /** How many sparks a glint is, and how far they scatter from where it is, in blocks. */
    private static final int GLINT_SPARKS = 3;
    private static final double GLINT_SCATTER = 0.08;
    /**
     * How far a strip's middle sits out from its block's middle toward each face it lies against, in blocks, and how
     * far its ends lie out from its middle; cues show there.
     */
    private static final double ON_FACE = 0.45;
    private static final double END = 0.5;
    /** How loud the thunk of a strip refused is, and how low, against a wooden block knocked. */
    private static final float THUNK_VOLUME = 0.8F;
    private static final float THUNK_PITCH = 0.6F;
    /** How many wisps the puff of smoke is, how far they scatter, in blocks, and how fast they drift. */
    private static final int PUFF_WISPS = 6;
    private static final double PUFF_SCATTER = 0.12;
    private static final double PUFF_DRIFT = 0.01;

    private StripCues() {
    }

    /**
     * Cues a strip laid: where it joins strips, a snap and a glint at each joint, and a glint on each strip it met;
     * laid on its own, nothing beyond the block's own sound.
     */
    static void laid(ServerLevel level, BlockPos pos, List<Laid.End> joints, Collection<BlockPos> met) {
        if (joints.isEmpty()) {
            return;
        }
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, SNAP_VOLUME, SNAP_PITCH);
        joints.forEach(end -> glint(level, pos, end, END));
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

    /** Cues a strip refused where nothing holds it on the face clicked: a dull thunk and a puff of grey smoke there. */
    static void refused(ServerLevel level, BlockPos pos, Direction face) {
        level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, THUNK_VOLUME, THUNK_PITCH);
        Vec3 at = middleOf(pos, face);
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, PUFF_WISPS, PUFF_SCATTER, PUFF_SCATTER,
            PUFF_SCATTER, PUFF_DRIFT);
    }

    /**
     * A glint on the strip of either kind in a block, at the middle of where its first end lies: of the face a strip
     * lies on, of the edge a corner strip lies along.
     */
    private static void glintOn(ServerLevel level, BlockPos at) {
        Laid strip = new LevelStrips(level).laidAt(at);
        if (strip != null) {
            glint(level, at, strip.ends().get(0), 0);
        }
    }

    /**
     * A glint on a strip at one of its ends, against each face it lies on there, at the middle of its bar or out toward
     * the side it leaves by, so many blocks.
     */
    private static void glint(ServerLevel level, BlockPos pos, Laid.End end, double towardEnd) {
        Vec3 at = Vec3.atCenterOf(pos);
        for (Direction face : end.faces()) {
            at = at.relative(face, ON_FACE);
        }
        at = at.relative(end.leaving(), towardEnd);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, GLINT_SPARKS, GLINT_SCATTER, GLINT_SCATTER,
            GLINT_SCATTER, 0);
    }

    /** The middle of a face of a block, as a strip lying on it is: a hair out from the face. */
    private static Vec3 middleOf(BlockPos pos, Direction face) {
        return Vec3.atCenterOf(pos).relative(face, ON_FACE);
    }
}

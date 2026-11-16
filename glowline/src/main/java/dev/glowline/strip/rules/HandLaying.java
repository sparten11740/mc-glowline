package dev.glowline.strip.rules;

import java.util.Map;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * What a click with a strip's item lays, of either kind, as placing a strip and the laying ghost both ask, so the ghost
 * shows exactly what a click places: a corner strip where one runs on from a corner run into the block, or the click
 * lands near an inside edge ({@link CornerLaying}); else a strip on the face clicked ({@link StripLaying}); else
 * nothing, and the click is refused. A click on a corner strip itself lays past its free end, where the block there is
 * free ({@link #pastCornerEnd}), as the game and the unit tests both ask.
 */
public final class HandLaying {
    private HandLaying() {
    }

    /**
     * A player's click laying a strip: in a block, against a face of it, at a point counted from its corner, facing and
     * looking a way, sneaking or not.
     *
     * @param face   the face of its block a strip on a face lies on: the side of the block clicked, seen from the strip
     * @param x      where the click landed, from the corner of the strip's block, in blocks; likewise {@code y} and
     *               {@code z}
     * @param facing the way the player faces, level
     * @param pitch  how far the player looks down, in degrees, negative looking up
     * @param alone  laid sneaking: by the player's look and aim alone, turning nothing
     */
    public record Click(BlockPos pos, Direction face, double x, double y, double z, Direction facing, float pitch,
        boolean alone) {
    }

    /**
     * The way a click with a strip's item on the corner strip in a block moves on, as the game moves such a click, to
     * lay the next corner strip past that corner strip's free end nearest the point clicked (see
     * {@link CornerLaying#freeEndNear}): toward the block beside it past that end, where that block is free, so the
     * next runs on from it along its edge. Nothing where the click lands on no corner strip with a free end, the block
     * past the nearest is taken, by a wall or anything else, or the player sneaks: the click then lays where the game
     * places a block, beside the face clicked, and never past the block taken.
     *
     * @param clicked the block clicked
     * @param x       where the click landed, from the corner of the block clicked, in blocks; likewise {@code y} and
     *                {@code z}
     * @param free    whether the block beside the one clicked, one way, is free to lay a strip in: nothing fills it
     *                but what a strip replaces
     * @param alone   laid sneaking
     */
    @Nullable
    public static Direction pastCornerEnd(StripWorld world, BlockPos clicked, double x, double y, double z,
        Predicate<Direction> free, boolean alone) {
        CornerPath.End end = alone ? null : CornerLaying.freeEndNear(world, clicked, x, y, z);
        return end != null && free.test(end.toward()) ? end.toward() : null;
    }

    /**
     * What a click changes: the strip it lays first, of the first kind that lies there, then each strip it joins, as
     * each lies afterwards; nothing where no strip of either kind can lie there.
     */
    @Nullable
    public static Map<BlockPos, ? extends Laid> lay(StripWorld world, Click click) {
        Map<BlockPos, CornerStrip> corner = CornerLaying.lay(world, click.pos(), click.face(), click.x(), click.y(),
            click.z(), click.alone());
        return corner != null ? corner : StripLaying.lay(world, click.pos(), click.face(), click.facing(),
            click.pitch(), click.alone());
    }
}

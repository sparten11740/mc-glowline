package dev.glowline.strip.rules;

import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * What a click with a strip's item lays, of either kind, as placing a strip and the laying ghost both ask, so the ghost
 * shows exactly what a click places: a corner strip where one runs on from a corner run into the block, or the click
 * lands near an inside edge ({@link CornerLaying}); else a strip on the face clicked ({@link StripLaying}); else
 * nothing, and the click is refused.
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

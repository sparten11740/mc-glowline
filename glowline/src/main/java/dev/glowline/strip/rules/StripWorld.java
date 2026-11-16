package dev.glowline.strip.rules;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * What the strip logic sees of a level: the strips of either kind lying in it, and what can hold one. Each Minecraft
 * version's level is seen through one of these, and so is the unit tests' make-believe world, so the logic itself never
 * touches a level.
 */
public interface StripWorld {
    /** The strip of either kind lying in a block, or nothing where none does. */
    @Nullable
    Laid laidAt(BlockPos pos);

    /** Whether something holds a strip lying on a face of a block: a sturdy middle there, behind that face. */
    boolean holds(BlockPos pos, Direction face);

    /** The strip lying on a face in a block, or nothing where none does, or a corner strip does. */
    @Nullable
    default Strip stripAt(BlockPos pos) {
        return laidAt(pos) instanceof Strip strip ? strip : null;
    }

    /** The corner strip lying in a block, or nothing where none does, or a strip on a face does. */
    @Nullable
    default CornerStrip cornerAt(BlockPos pos) {
        return laidAt(pos) instanceof CornerStrip corner ? corner : null;
    }
}

package dev.glowline.strip.rules;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * What the strip logic sees of a level: the strips lying in it, and what can hold one. Each Minecraft version's level
 * is seen through one of these, and so is the unit tests' make-believe world, so the logic itself never touches a
 * level.
 */
public interface StripWorld {
    /** The path of the strip lying in a block, or nothing where none does. */
    @Nullable
    StripPath stripAt(BlockPos pos);

    /** Whether something holds a strip lying on a face of a block: a sturdy middle there, behind that face. */
    boolean holds(BlockPos pos, Direction face);
}

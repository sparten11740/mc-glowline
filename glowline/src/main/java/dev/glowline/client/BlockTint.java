package dev.glowline.client;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

/**
 * The colour a block's tinted faces are drawn in, as opaque red, green and blue (0xFFRRGGBB), from the level and
 * position the game draws it at; both are null where it is drawn on its own.
 */
@FunctionalInterface
public interface BlockTint {
    int at(@Nullable BlockGetter level, @Nullable BlockPos pos);
}

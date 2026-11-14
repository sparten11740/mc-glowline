package dev.glowline.strip.client;

import dev.glowline.strip.StripBlockEntity;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;

/**
 * The colour a strip is drawn in: the colour its block entity keeps, read from the level the game hands over (which a
 * renderer may make a copy of the world rather than the client's own), and warm white where it names no place, as for
 * a strip drawn on its own. Each loader's client half hands it to the game as that version takes block tints.
 */
public final class StripTint {
    /** Full opacity, which tints from 1.21.4 on need in their top byte. */
    private static final int OPAQUE = 0xFF000000;

    private StripTint() {
    }

    /** The colour, as opaque red, green and blue, of the strip in a block; warm white where nothing says otherwise. */
    public static int at(@Nullable BlockGetter level, @Nullable BlockPos pos) {
        boolean drawnInPlace = level != null && pos != null;
        return OPAQUE | StripBlockEntity.colourOf(drawnInPlace ? level.getBlockEntity(pos) : null).rgb();
    }
}

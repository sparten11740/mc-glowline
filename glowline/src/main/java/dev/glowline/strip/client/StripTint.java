package dev.glowline.strip.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.strip.StripBlock;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The colour a strip of either kind is drawn in: the colour its block entity shows (its own, or what lights it), as
 * bright as its glow looks, read from the level the game hands over (which a renderer may make a copy of the world
 * rather than the client's own); warm white at full where it names no place, as for a strip drawn on its own. Each
 * loader's client platform hands it to the game as that version takes block tints.
 */
public final class StripTint {
    /** Full opacity, which tints from 1.21.4 on need in their top byte. */
    private static final int OPAQUE = 0xFF000000;

    private StripTint() {
    }

    /**
     * Hands the tint of strips of every kind to the game, and has their tinted faces glow, through the loader's client
     * platform.
     */
    public static void register(ClientPlatform platform) {
        tintGlowing(platform, Strips::block);
        tintGlowing(platform, Strips::cornerBlock);
        tintGlowing(platform, Strips::junctionBlock);
    }

    /** Hands the strip's tint to the game for a strip block, and has its tinted faces glow. */
    private static void tintGlowing(ClientPlatform platform, Supplier<? extends Block> block) {
        platform.tint(block, StripTint::at);
        platform.glowing(block);
    }

    /** The colour, as opaque red, green and blue, of the strip in a block; warm white where nothing says otherwise. */
    public static int at(@Nullable BlockGetter level, @Nullable BlockPos pos) {
        if (level == null || pos == null) {
            return OPAQUE | StripColours.WARM_WHITE.rgb();
        }
        int rgb = StripBlockEntity.shownOf(level.getBlockEntity(pos)).rgb();
        BlockState state = level.getBlockState(pos);
        float looks = state.getBlock() instanceof StripBlock ? state.getValue(StripStates.GLOW).looks() : 1;
        return OPAQUE | scaled(rgb, looks);
    }

    /** A colour as red, green and blue at a share of its brightness. */
    private static int scaled(int rgb, float share) {
        int red = Math.round((rgb >> 16 & 0xFF) * share);
        int green = Math.round((rgb >> 8 & 0xFF) * share);
        int blue = Math.round((rgb & 0xFF) * share);
        return red << 16 | green << 8 | blue;
    }
}

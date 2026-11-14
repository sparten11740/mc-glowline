package dev.glowline.client;

import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;

/**
 * What Glowline's client half asks of the loader it runs on, as {@link dev.glowline.Platform} is for the rest: giving
 * the game how its blocks are drawn. Each loader's client half (in {@code dev.glowline.platform}) is one and hands
 * itself to {@link GlowlineClient#init} on a client only, so no feature names a loader or a version's way of tinting.
 */
public interface ClientPlatform {
    /** Draws a block's tinted faces in the colour a tint gives, once the game takes block tints. */
    void tint(Supplier<? extends Block> block, BlockTint tint);
}

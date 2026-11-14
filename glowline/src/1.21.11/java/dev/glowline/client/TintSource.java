package dev.glowline.client;

//? if >=26.1 {
/*import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/^*
 * A block's tint as 26.x takes block tints, a tint source for each tint index: the colour a {@link BlockTint} gives
 * where the game says where the block is drawn, and on its own where it does not. Both loaders' client halves hand
 * their tints to the game in it.
 ^/
public final class TintSource implements BlockTintSource {
    private final BlockTint tint;

    public TintSource(BlockTint tint) {
        this.tint = tint;
    }

    @Override
    public int color(BlockState state) {
        return tint.at(null, null);
    }

    @Override
    public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return tint.at(level, pos);
    }
}
*///?}

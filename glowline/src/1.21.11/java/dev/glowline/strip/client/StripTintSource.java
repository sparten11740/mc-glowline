package dev.glowline.strip.client;

//? if >=26.1 {
/*import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/^*
 * A strip's tint as 26.x takes block tints, a tint source for each tint index: its block entity's colour where the
 * game says where it is drawn (see {@link StripTint}), warm white where it does not.
 ^/
public final class StripTintSource implements BlockTintSource {
    @Override
    public int color(BlockState state) {
        return StripTint.at(null, null);
    }

    @Override
    public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
        return StripTint.at(level, pos);
    }
}
*///?}

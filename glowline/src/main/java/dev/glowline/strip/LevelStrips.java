package dev.glowline.strip;

import dev.glowline.strip.rules.Laid;
import dev.glowline.strip.rules.StripWorld;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A level as the strip's rules see it: the strips of either kind lying in it, and the faces that can hold one: those
 * with a sturdy
 * middle (glass, slabs and the like included), and any face of a block in {@link Strips#HOLDS_STRIPS}.
 */
final class LevelStrips implements StripWorld {
    private final BlockGetter level;

    LevelStrips(BlockGetter level) {
        this.level = level;
    }

    @Nullable
    @Override
    public Laid laidAt(BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof StripBlock block ? block.laid(state) : null;
    }

    @Override
    public boolean holds(BlockPos pos, Direction face) {
        BlockPos behind = pos.relative(face);
        BlockState holder = level.getBlockState(behind);
        boolean sturdy = holder.isFaceSturdy(level, behind, face.getOpposite(), SupportType.CENTER);
        return sturdy || holder.is(Strips.HOLDS_STRIPS);
    }
}

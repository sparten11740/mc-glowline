package dev.glowline.strip;

import dev.glowline.strip.rules.CornerLaying;
import dev.glowline.strip.rules.CornerStrip;
import dev.glowline.strip.rules.Laid;
import dev.glowline.strip.rules.StripWorld;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The corner strip's kind: tucked into the edges of its block where two faces meet (see
 * {@link dev.glowline.strip.rules.CornerPath}), its state kept by {@link CornerStates}, outlined by
 * {@link CornerShapes} and laid by {@link CornerLaying}: by a click with a strip's item beside a corner run, or near an
 * inside edge of a face.
 */
final class CornerKind implements StripKind {
    static final CornerKind INSTANCE = new CornerKind();

    private CornerKind() {
    }

    @Override
    public StripBlock block() {
        return Strips.cornerBlock();
    }

    @Override
    public void define(StateDefinition.Builder<Block, BlockState> builder) {
        CornerStates.define(builder);
    }

    @Override
    public BlockState initial(BlockState any) {
        return CornerStates.initial(any);
    }

    @Override
    public Laid laid(BlockState state) {
        return CornerStates.strip(state);
    }

    @Override
    public BlockState with(BlockState state, Laid laid) {
        return CornerStates.with(state, (CornerStrip) laid);
    }

    @Override
    public VoxelShape shape(BlockState state) {
        return CornerShapes.of(state);
    }

    @Override
    public List<StripLights.Bar> bars(BlockState state) {
        return CornerShapes.bars(CornerStates.path(state));
    }

    @Override
    public boolean lays(Laid strip) {
        return strip instanceof CornerStrip;
    }

    @Override
    public Map<BlockPos, CornerStrip> meet(StripWorld world, BlockPos pos, BlockState state, boolean alone) {
        return CornerLaying.meet(world, pos, CornerStates.path(state), alone);
    }
}

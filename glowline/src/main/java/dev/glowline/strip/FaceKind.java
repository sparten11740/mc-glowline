package dev.glowline.strip;

import dev.glowline.strip.rules.Laid;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripLaying;
import dev.glowline.strip.rules.StripWorld;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The LED strip's kind: lying on a face of its block, or on two meeting round the inside of a corner (see
 * {@link dev.glowline.strip.rules.StripPath}), its state kept by {@link StripStates}, outlined by {@link StripShapes}
 * and laid by {@link StripLaying}: the way its layer looks, or toward the strips it joins.
 */
final class FaceKind implements StripKind {
    static final FaceKind INSTANCE = new FaceKind();

    private FaceKind() {
    }

    @Override
    public StripBlock block() {
        return Strips.block();
    }

    @Override
    public void define(StateDefinition.Builder<Block, BlockState> builder) {
        StripStates.define(builder);
    }

    @Override
    public BlockState initial(BlockState any) {
        return StripStates.initial(any);
    }

    @Override
    public Laid laid(BlockState state) {
        return StripStates.strip(state);
    }

    @Override
    public BlockState with(BlockState state, Laid laid) {
        return StripStates.with(state, (Strip) laid);
    }

    @Override
    public VoxelShape shape(BlockState state) {
        return StripShapes.of(state);
    }

    @Override
    public List<StripLights.Bar> bars(BlockState state) {
        return StripShapes.bars(StripStates.strip(state));
    }

    @Override
    public List<AABB> corners(BlockState state) {
        return StripShapes.corners(StripStates.strip(state));
    }

    @Override
    public boolean lays(Laid strip) {
        return strip instanceof Strip;
    }

    @Override
    public Map<BlockPos, Laid> meet(StripWorld world, BlockPos pos, BlockState state, boolean alone) {
        return StripLaying.meet(world, pos, StripStates.path(state), alone);
    }
}

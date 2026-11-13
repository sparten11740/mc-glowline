package dev.glowline.strip;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The LED strip as a block, in Minecraft 1.20.1's terms: a thin glowing bar lying on a face of its block, laid and
 * joined as train track is. Everything it does is in {@link StripBehaviour}, {@link StripStates} and
 * {@link StripShapes}, the same on every version; this class keeps only 1.20.1's signatures for them, whose block
 * methods are public.
 */
@SuppressWarnings("deprecation")
public final class LedStripBlock extends Block implements SimpleWaterloggedBlock {
    public LedStripBlock(Properties properties) {
        super(properties);
        registerDefaultState(StripStates.initial(stateDefinition.any()));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        StripStates.define(builder);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return StripBehaviour.placement(this, context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
        ItemStack stack) {
        StripBehaviour.placed(level, pos, state, placer);
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return StripBehaviour.survives(level, pos, state);
    }

    /** What held it gone, it goes, as a torch on a wall does; under water, the water flows on. */
    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
        BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(StripStates.WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return StripBehaviour.survives(level, pos, state) ? state : StripBehaviour.leftBehind(state);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!now.is(this)) {
            StripBehaviour.removed(level, pos);
        }
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return StripBehaviour.fluid(state);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return StripShapes.of(state);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return StripStates.turned(state, rotation::rotate);
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return StripStates.turned(state, mirror::mirror);
    }
}

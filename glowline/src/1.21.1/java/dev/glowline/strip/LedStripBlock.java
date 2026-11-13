package dev.glowline.strip;

import com.mojang.serialization.MapCodec;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The LED strip as a block, in Minecraft 1.21.1's terms: a thin glowing bar lying on a face of its block, laid and
 * joined as train track is. Everything it does is in {@link StripBehaviour}, {@link StripStates} and
 * {@link StripShapes}, the same on every version; this class keeps only 1.21.1's signatures for them.
 */
public final class LedStripBlock extends Block {
    private static final MapCodec<LedStripBlock> CODEC = simpleCodec(LedStripBlock::new);

    public LedStripBlock(Properties properties) {
        super(properties);
        registerDefaultState(StripStates.initial(stateDefinition.any()));
    }

    @Override
    protected MapCodec<LedStripBlock> codec() {
        return CODEC;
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
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return StripBehaviour.survives(level, pos, state);
    }

    /** What held it gone, it goes, as a torch on a wall does. */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
        BlockPos pos, BlockPos neighbourPos) {
        return StripBehaviour.survives(level, pos, state) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!now.is(this)) {
            StripBehaviour.removed(level, pos);
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return StripShapes.of(state);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return StripStates.turned(state, rotation::rotate);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return StripStates.turned(state, mirror::mirror);
    }
}

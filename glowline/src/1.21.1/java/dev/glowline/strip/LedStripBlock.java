package dev.glowline.strip;

import com.mojang.serialization.MapCodec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The LED strip as a block, in Minecraft 1.21.1's terms: a thin glowing bar lying on a face of its block, laid and
 * joined as train track is. Everything it does is in {@link StripBehaviour}, {@link StripStates} and
 * {@link StripShapes}, the same on every version; this class keeps only 1.21.1's signatures for them.
 */
public final class LedStripBlock extends Block implements SimpleWaterloggedBlock, EntityBlock {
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
        StripBehaviour.placed(level, pos, state, placer, stack);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return StripBehaviour.survives(level, pos, state);
    }

    /** What held it gone, it goes, as a torch on a wall does; under water, the water flows on. */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
        BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(StripStates.WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return StripBehaviour.survives(level, pos, state) ? state : StripBehaviour.leftBehind(state);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!now.is(this)) {
            StripBehaviour.removed(level, pos);
        }
    }

    /** Shears used on it cut or mend a joint (see {@link StripBehaviour#usedOn}). */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
        Player player, InteractionHand hand, BlockHitResult hit) {
        boolean used = StripBehaviour.usedOn(level, pos, state, stack, hit.getLocation());
        return used ? ItemInteractionResult.sidedSuccess(level.isClientSide())
            : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return StripBehaviour.fluid(state);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LedStripBlockEntity(pos, state);
    }

    /** It drops a strip of its own colour. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return StripBehaviour.drops(super.getDrops(state, params), params);
    }

    /** Middle-clicked, it gives the item of its colour. */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return StripBehaviour.picked(level, pos);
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

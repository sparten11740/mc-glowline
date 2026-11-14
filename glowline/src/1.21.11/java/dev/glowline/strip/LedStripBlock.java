package dev.glowline.strip;

//? if <26.3
import com.mojang.serialization.MapCodec;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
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
 * The LED strip as a block, in the terms of Minecraft 1.21.11 to 26.x: a thin glowing bar lying on a face of its
 * block, laid and joined as train track is. Everything it does is in {@link StripBehaviour}, {@link StripStates} and
 * {@link StripShapes}, the same on every version; this class keeps only these versions' signatures for them.
 */
public final class LedStripBlock extends Block implements SimpleWaterloggedBlock, EntityBlock {
    //? if <26.3
    private static final MapCodec<LedStripBlock> CODEC = simpleCodec(LedStripBlock::new);

    public LedStripBlock(Properties properties) {
        super(properties);
        registerDefaultState(StripStates.initial(stateDefinition.any()));
    }

    //? if <26.3 {
    @Override
    protected MapCodec<LedStripBlock> codec() {
        return CODEC;
    }
    //?}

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
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
        Direction direction, BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
        if (state.getValue(StripStates.WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return StripBehaviour.survives(level, pos, state) ? state : StripBehaviour.leftBehind(state);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        StripBehaviour.removed(level, pos);
    }

    /** Shears used on it cut or mend a joint (see {@link StripBehaviour#usedOn}). */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
        Player player, InteractionHand hand, BlockHitResult hit) {
        boolean used = StripBehaviour.usedOn(level, pos, state, stack, hit.getLocation());
        return used ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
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
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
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

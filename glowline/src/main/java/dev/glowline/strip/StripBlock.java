package dev.glowline.strip;

import dev.glowline.strip.rules.Laid;
import java.util.List;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An LED strip as a block, as it is on every Minecraft version: a thin glowing bar laid and joined as train track is,
 * its color in its block entity. Everything it does is in {@link StripBehavior}, and what differs with how it lies in
 * its kind ({@link StripKind}): on a face, as the LED strip does, unless its block is the corner strip's
 * ({@link CornerStripBlock}), tucked into an edge. Each version's {@link LedStripBlock} adds only the overrides whose
 * signatures differ between versions. Overrides that are protected from 1.21 are public here, as 1.20.1 has them.
 */
@SuppressWarnings("deprecation")
public abstract class StripBlock extends Block implements SimpleWaterloggedBlock, EntityBlock {
    protected StripBlock(Properties properties) {
        super(properties);
        registerDefaultState(kind().initial(stateDefinition.any()));
    }

    /**
     * How a strip of this block lies, which its block state keeps: on a face, as the LED strip does. Asked as the block
     * is made, before any field of it is set, so a kind is a constant of its block's class.
     */
    StripKind kind() {
        return FaceKind.INSTANCE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        kind().define(builder);
    }

    /** A strip of this block as it lies, from its state, as the strip's rules see it. */
    public Laid laid(BlockState state) {
        return kind().laid(state);
    }

    /** Its state set to lie as given, by a strip of its own kind. */
    BlockState with(BlockState state, Laid laid) {
        return kind().with(state, laid);
    }

    /** The bars of a strip of this block, from its state, as its outline has them. */
    List<StripLights.Bar> bars(BlockState state) {
        return kind().bars(state);
    }

    /** The bits past its block that a strip of this block fills corners with, from its state. */
    List<AABB> corners(BlockState state) {
        return kind().corners(state);
    }

    /**
     * Its state turned or mirrored, as a structure is placed or a contraption that turned it sets it down: how it lies,
     * each end keeping its kind at its end.
     */
    public BlockState turned(BlockState state, UnaryOperator<Direction> turn) {
        return with(state, laid(state).turned(turn));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return StripBehavior.placement(context);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
        ItemStack stack) {
        StripBehavior.placed(level, pos, state, placer, stack);
    }

    /**
     * Come to be by whatever means, not only laid by a player: set by a command, a structure or a contraption setting
     * down, so the controllers near it walk their runs again and take it in; not a strip merely turning, which is
     * already one.
     */
    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (!old.is(this) && level instanceof ServerLevel server) {
            StripLights.changed(server, pos);
        }
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return StripBehavior.survives(level, pos, state);
    }

    @Override
    public FluidState getFluidState(BlockState state) {
        return StripBehavior.fluid(state);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LedStripBlockEntity(pos, state);
    }

    /** It drops a strip of its own color. */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return StripBehavior.drops(super.getDrops(state, params), params);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return kind().shape(state);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return turned(state, rotation::rotate);
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return turned(state, mirror::mirror);
    }
}

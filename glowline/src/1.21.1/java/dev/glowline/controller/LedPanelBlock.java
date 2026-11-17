package dev.glowline.controller;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The LED panel as a block in Minecraft 1.21.1's terms: what {@link PanelBlock} is on every version, with the
 * overrides whose signatures are this version's own, each handing the work to it.
 */
public final class LedPanelBlock extends PanelBlock {
    private static final MapCodec<LedPanelBlock> CODEC = simpleCodec(LedPanelBlock::new);

    public LedPanelBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<LedPanelBlock> codec() {
        return CODEC;
    }

    /** Touched on its face, with or without anything in hand, the control there changes its runs. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
        BlockHitResult hit) {
        return touched(level, pos, state, hit) ? InteractionResult.sidedSuccess(level.isClientSide())
            : InteractionResult.PASS;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return comparatorSignal(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this)) {
            gone(level, pos);
        }
        super.onRemove(state, level, pos, now, moved);
    }

    /**
     * A wide panel's half goes, its drops and all, once its other half is gone; else it stays while held. Under water,
     * the water flows on.
     */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
        BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return partnerGone(state, direction, neighbour) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
    }

    /** About to be broken by a player: a wide panel's half broken in creative mode takes its other half unmade. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        breaking(level, pos, state, player);
        return super.playerWillDestroy(level, pos, state, player);
    }
}

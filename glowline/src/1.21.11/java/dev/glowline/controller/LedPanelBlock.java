package dev.glowline.controller;

//? if <26.3
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The LED panel as a block in the terms of Minecraft 1.21.11 to 26.x: what {@link PanelBlock} is on every version,
 * with the overrides whose signatures are these versions' own, each handing the work to it. Its block entity hears
 * when it is gone (see {@link LedPanelBlockEntity#preRemoveSideEffects}).
 */
public final class LedPanelBlock extends PanelBlock {
    //? if <26.3
    private static final MapCodec<LedPanelBlock> CODEC = simpleCodec(LedPanelBlock::new);

    public LedPanelBlock(Properties properties) {
        super(properties);
    }

    //? if <26.3 {
    @Override
    protected MapCodec<LedPanelBlock> codec() {
        return CODEC;
    }
    //?}

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return comparatorSignal(level, pos);
    }

    /** Touched on its face, with or without anything in hand, the control there changes its runs. */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
        BlockHitResult hit) {
        return touched(level, pos, state, hit) ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }

    /**
     * A wide panel's half goes, its drops and all, once its other half is gone; else it stays while held. Under water,
     * the water flows on.
     */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
        Direction direction, BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return partnerGone(state, direction, neighbour) ? Blocks.AIR.defaultBlockState()
            : super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbour, random);
    }

    /** About to be broken by a player: a wide panel's half broken in creative mode takes its other half unmade. */
    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        breaking(level, pos, state, player);
        return super.playerWillDestroy(level, pos, state, player);
    }
}

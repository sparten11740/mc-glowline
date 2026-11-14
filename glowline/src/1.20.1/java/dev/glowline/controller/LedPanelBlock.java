package dev.glowline.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The LED panel as a block in Minecraft 1.20.1's terms: what {@link PanelBlock} is on every version, with the
 * overrides whose signatures are this version's own, each handing the work to it.
 */
public final class LedPanelBlock extends PanelBlock {
    public LedPanelBlock(Properties properties) {
        super(properties);
    }

    /** Touched on its face, with or without anything in hand, the control there changes its runs. */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        return touched(level, pos, state, hit) ? InteractionResult.sidedSuccess(level.isClientSide())
            : InteractionResult.PASS;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return comparatorSignal(level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (!now.is(this)) {
            gone(level, pos);
        }
        super.onRemove(state, level, pos, now, moved);
    }
}

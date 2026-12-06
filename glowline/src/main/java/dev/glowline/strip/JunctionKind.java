package dev.glowline.strip;

import dev.glowline.strip.rules.JunctionStrip;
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
 * The junction's kind: a T or a cross flat on one face of its block (see
 * {@link dev.glowline.strip.rules.JunctionShape}), its state kept by {@link JunctionStates}, outlined by
 * {@link StripShapes} as a strip's arms are, and made, never laid by a click of its own, where a strip laid by hand
 * meets the side of a strip whose ends both join strips ({@link dev.glowline.strip.rules.StripLaying}).
 */
final class JunctionKind implements StripKind {
    static final JunctionKind INSTANCE = new JunctionKind();

    private JunctionKind() {
    }

    @Override
    public StripBlock block() {
        return Strips.junctionBlock();
    }

    @Override
    public void define(StateDefinition.Builder<Block, BlockState> builder) {
        JunctionStates.define(builder);
    }

    @Override
    public BlockState initial(BlockState any) {
        return JunctionStates.initial(any);
    }

    @Override
    public Laid laid(BlockState state) {
        return JunctionStates.strip(state);
    }

    @Override
    public BlockState with(BlockState state, Laid laid) {
        return JunctionStates.with(state, (JunctionStrip) laid);
    }

    @Override
    public VoxelShape shape(BlockState state) {
        return StripShapes.junction(JunctionStates.shape(state));
    }

    @Override
    public List<StripLights.Bar> bars(BlockState state) {
        return StripShapes.bars(JunctionStates.strip(state));
    }

    @Override
    public boolean lays(Laid strip) {
        return strip instanceof JunctionStrip;
    }

    /** Itself alone: a junction set down by a command or a structure turns nothing round it. */
    @Override
    public Map<BlockPos, JunctionStrip> meet(StripWorld world, BlockPos pos, BlockState state, boolean alone) {
        return Map.of(pos, JunctionStates.strip(state));
    }
}

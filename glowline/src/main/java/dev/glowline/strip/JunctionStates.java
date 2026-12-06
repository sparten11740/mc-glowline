package dev.glowline.strip;

import dev.glowline.strip.rules.Glow;
import dev.glowline.strip.rules.JunctionShape;
import dev.glowline.strip.rules.JunctionStrip;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * How a junction's block state keeps how it lies: its shape by number (frozen, see {@link JunctionShape}), its arms
 * always plain; and, by the strip's own properties, so whatever sets a strip's sets a junction's too, whether it lies
 * under water ({@link StripStates#WATERLOGGED}) and how brightly it glows ({@link StripStates#GLOW}). Saved worlds hold
 * these names and numbers, so they never change: 240 states, as a block of its own keeps the strip's from growing
 * (docs/plan.md, decision 19).
 */
public final class JunctionStates {
    /** Its shape, numbered as {@link JunctionShape#ALL} lists them. */
    public static final IntegerProperty SHAPE = IntegerProperty.create("shape", 0, JunctionShape.ALL.size() - 1);

    private JunctionStates() {
    }

    /** Adds the junction's properties to its block's states. */
    static void define(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(SHAPE, StripStates.WATERLOGGED, StripStates.GLOW);
    }

    /** The state a junction block starts from: a T on the floor, its gap to the north, dry, glowing full. */
    static BlockState initial(BlockState any) {
        JunctionStrip tee = new JunctionStrip(new JunctionShape(Direction.DOWN, Direction.NORTH));
        return with(any, tee).setValue(StripStates.WATERLOGGED, false).setValue(StripStates.GLOW, Glow.FULL);
    }

    /** A junction's shape, from its state. */
    public static JunctionShape shape(BlockState state) {
        return JunctionShape.of(state.getValue(SHAPE));
    }

    /** A junction as it lies, from its state. */
    public static JunctionStrip strip(BlockState state) {
        return new JunctionStrip(shape(state));
    }

    /** A junction's state set to lie as given. */
    static BlockState with(BlockState state, JunctionStrip junction) {
        return state.setValue(SHAPE, junction.shape().number());
    }
}

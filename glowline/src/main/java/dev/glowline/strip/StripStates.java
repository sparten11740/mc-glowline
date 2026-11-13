package dev.glowline.strip;

import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.util.function.UnaryOperator;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * How a strip's block state keeps how it lies: its path by number (frozen, see {@link StripPath}), at each end whether
 * it fills the corner round the outside of a block, and whether it lies under water, as rails can. Saved worlds hold
 * these names and numbers, so they never change.
 */
public final class StripStates {
    /** Its way through its block, numbered as {@link StripPath#ALL} lists them. */
    public static final IntegerProperty PATH = IntegerProperty.create("path", 0, StripPath.ALL.size() - 1);
    /** Whether it goes on round the outside of a block at its first end, and at its second. */
    public static final BooleanProperty WRAP_FIRST = BooleanProperty.create("wrap_first");
    public static final BooleanProperty WRAP_SECOND = BooleanProperty.create("wrap_second");
    /** Whether it lies under water, the water staying round it. */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private StripStates() {
    }

    /** Adds the strip's properties to its block's states. */
    static void define(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PATH, WRAP_FIRST, WRAP_SECOND, WATERLOGGED);
    }

    /** The state a strip block starts from: straight across a floor, north to south, filling no corner, dry. */
    static BlockState initial(BlockState any) {
        StripPath along = StripPath.straightFrom(new StripPath.End(Direction.DOWN, Direction.NORTH), Direction.DOWN);
        return with(any, new Strip(along, false, false)).setValue(WATERLOGGED, false);
    }

    /** A strip's path, from its state. */
    public static StripPath path(BlockState state) {
        return StripPath.of(state.getValue(PATH));
    }

    /** A strip as it lies, from its state. */
    public static Strip strip(BlockState state) {
        return new Strip(path(state), state.getValue(WRAP_FIRST), state.getValue(WRAP_SECOND));
    }

    /** A strip's state set to lie as given. */
    static BlockState with(BlockState state, Strip strip) {
        return state.setValue(PATH, strip.path().number()).setValue(WRAP_FIRST, strip.wrapsFirst())
            .setValue(WRAP_SECOND, strip.wrapsSecond());
    }

    /** A strip's state turned or mirrored, as a structure is placed: its path, and each corner kept at its end. */
    static BlockState turned(BlockState state, UnaryOperator<Direction> turn) {
        Strip strip = strip(state);
        StripPath now = strip.path().turned(turn);
        boolean kept = now.first().equals(strip.path().first().turned(turn));
        boolean firstWraps = kept ? strip.wrapsFirst() : strip.wrapsSecond();
        boolean secondWraps = kept ? strip.wrapsSecond() : strip.wrapsFirst();
        return with(state, new Strip(now, firstWraps, secondWraps));
    }
}

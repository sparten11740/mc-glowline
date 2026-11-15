package dev.glowline.strip;

import dev.glowline.strip.rules.EndKind;
import dev.glowline.strip.rules.Glow;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.util.function.UnaryOperator;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * How a strip's block state keeps how it lies: its path by number (frozen, see {@link StripPath}), what it does at each
 * end ({@link EndKind}), whether it lies under water, as rails can, and how brightly it lights its surroundings
 * ({@link Glow}). Saved worlds hold these names and numbers, so they never change. The state is full: 10,368 states,
 * whose tables cost about 100 MB on 1.20.1 and 1.21.1 without FerriteCore, so anything more a strip keeps goes in its
 * block entity.
 */
public final class StripStates {
    /** Its way through its block, numbered as {@link StripPath#ALL} lists them. */
    public static final IntegerProperty PATH = IntegerProperty.create("path", 0, StripPath.ALL.size() - 1);
    /** What it does at its first end, and at its second. */
    public static final EnumProperty<EndKind> FIRST_END = EnumProperty.create("first_end", EndKind.class);
    public static final EnumProperty<EndKind> SECOND_END = EnumProperty.create("second_end", EndKind.class);
    /** Whether it lies under water, the water staying round it. */
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    /** How brightly it lights its surroundings. */
    public static final EnumProperty<Glow> GLOW = EnumProperty.create("glow", Glow.class);

    private StripStates() {
    }

    /** Adds the strip's properties to its block's states. */
    static void define(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PATH, FIRST_END, SECOND_END, WATERLOGGED, GLOW);
    }

    /**
     * The state a strip block starts from: straight across a floor, north to south, plain at both ends, dry, glowing
     * full.
     */
    static BlockState initial(BlockState any) {
        StripPath along = StripPath.straightFrom(new StripPath.End(Direction.DOWN, Direction.NORTH), Direction.DOWN);
        return with(any, Strip.plain(along)).setValue(WATERLOGGED, false).setValue(GLOW, Glow.FULL);
    }

    /** A strip's path, from its state. */
    public static StripPath path(BlockState state) {
        return StripPath.of(state.getValue(PATH));
    }

    /** A strip as it lies, from its state. */
    public static Strip strip(BlockState state) {
        return new Strip(path(state), state.getValue(FIRST_END), state.getValue(SECOND_END));
    }

    /** A strip's state set to lie as given. */
    static BlockState with(BlockState state, Strip strip) {
        return state.setValue(PATH, strip.path().number()).setValue(FIRST_END, strip.first())
            .setValue(SECOND_END, strip.second());
    }

    /**
     * A strip's state turned or mirrored, as a structure is placed or a contraption that turned it sets it down: its
     * path, and each end's kind kept at its end.
     */
    public static BlockState turned(BlockState state, UnaryOperator<Direction> turn) {
        Strip strip = strip(state);
        StripPath now = strip.path().turned(turn);
        boolean kept = now.first().equals(strip.path().first().turned(turn));
        return with(state, kept ? new Strip(now, strip.first(), strip.second()) : new Strip(now, strip.second(),
            strip.first()));
    }
}

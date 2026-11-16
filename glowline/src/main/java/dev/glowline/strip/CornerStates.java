package dev.glowline.strip;

import dev.glowline.strip.rules.CornerPath;
import dev.glowline.strip.rules.CornerStrip;
import dev.glowline.strip.rules.EndKind;
import dev.glowline.strip.rules.Glow;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * How a corner strip's block state keeps how it lies: its path by number (frozen, see {@link CornerPath}), what it does
 * at each end, plain or cut, never round; and, by the strip's own properties, so whatever sets a strip's sets a corner
 * strip's too, whether it lies under water ({@link StripStates#WATERLOGGED}) and how brightly it glows
 * ({@link StripStates#GLOW}). Saved worlds hold these names and numbers, so they never change: 1,152 states, a tenth
 * of the strip's, as a block of its own keeps the strip's from growing (docs/plan.md, decision 17).
 */
public final class CornerStates {
    /** Its way through its block, numbered as {@link CornerPath#ALL} lists them. */
    public static final IntegerProperty PATH = IntegerProperty.create("path", 0, CornerPath.ALL.size() - 1);
    /** What it does at its first end, and at its second: plain or cut, as it never goes on round a block. */
    public static final EnumProperty<EndKind> FIRST_END = EnumProperty.create("first_end", EndKind.class,
        EndKind.PLAIN, EndKind.CUT);
    public static final EnumProperty<EndKind> SECOND_END = EnumProperty.create("second_end", EndKind.class,
        EndKind.PLAIN, EndKind.CUT);

    private CornerStates() {
    }

    /** Adds the corner strip's properties to its block's states. */
    static void define(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PATH, FIRST_END, SECOND_END, StripStates.WATERLOGGED, StripStates.GLOW);
    }

    /**
     * The state a corner strip block starts from: straight along the first edge, where a floor meets a north wall,
     * plain at both ends, dry, glowing full.
     */
    static BlockState initial(BlockState any) {
        CornerStrip along = CornerStrip.plain(CornerPath.along(CornerPath.Edge.ALL.get(0)));
        return with(any, along).setValue(StripStates.WATERLOGGED, false).setValue(StripStates.GLOW, Glow.FULL);
    }

    /** A corner strip's path, from its state. */
    public static CornerPath path(BlockState state) {
        return CornerPath.of(state.getValue(PATH));
    }

    /** A corner strip as it lies, from its state. */
    public static CornerStrip strip(BlockState state) {
        return new CornerStrip(path(state), state.getValue(FIRST_END), state.getValue(SECOND_END));
    }

    /** A corner strip's state set to lie as given. */
    static BlockState with(BlockState state, CornerStrip strip) {
        return state.setValue(PATH, strip.path().number()).setValue(FIRST_END, strip.first())
            .setValue(SECOND_END, strip.second());
    }
}

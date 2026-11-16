package dev.glowline.strip.rules;

import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A corner strip as it lies tucked into its block's edges: its path, and what it does at its first end and at its
 * second, plain or cut. It never goes on round the outside of a block, so neither end is ever round.
 */
public record CornerStrip(CornerPath path, EndKind first, EndKind second) implements Laid {
    /** A corner strip with a path, plain at both ends, as one is laid. */
    public static CornerStrip plain(CornerPath path) {
        return new CornerStrip(path, EndKind.PLAIN, EndKind.PLAIN);
    }

    @Override
    public List<CornerPath.End> ends() {
        return path.ends();
    }

    @Override
    public EndKind at(Laid.End end) {
        return end.equals(path.first()) ? first : second;
    }

    @Override
    public CornerStrip with(Laid.End end, EndKind kind) {
        boolean atFirst = end.equals(path.first());
        return new CornerStrip(path, atFirst ? kind : first, atFirst ? second : kind);
    }

    @Override
    public CornerStrip turned(UnaryOperator<Direction> turn) {
        CornerPath now = path.turned(turn);
        boolean kept = now.first().equals(path.first().turned(turn));
        return kept ? new CornerStrip(now, first, second) : new CornerStrip(now, second, first);
    }

    /** As it is: a corner strip fills no corner round the outside of a block, whatever lies round it. */
    @Override
    public CornerStrip settled(StripWorld world, BlockPos at) {
        return this;
    }
}

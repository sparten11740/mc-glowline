package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** A strip as it lies on a face of its block: its path, and what it does at its first end and at its second. */
public record Strip(StripPath path, EndKind first, EndKind second) implements Laid {
    /** A strip with a path, plain at both ends, as one is laid. */
    public static Strip plain(StripPath path) {
        return new Strip(path, EndKind.PLAIN, EndKind.PLAIN);
    }

    @Override
    public List<StripPath.End> ends() {
        return path.ends();
    }

    @Override
    public EndKind at(Laid.End end) {
        return end.equals(path.first()) ? first : second;
    }

    @Override
    public Strip with(Laid.End end, EndKind kind) {
        boolean atFirst = end.equals(path.first());
        return new Strip(path, atFirst ? kind : first, atFirst ? second : kind);
    }

    @Override
    public Strip turned(UnaryOperator<Direction> turn) {
        StripPath now = path.turned(turn);
        boolean kept = now.first().equals(path.first().turned(turn));
        return kept ? new Strip(now, first, second) : new Strip(now, second, first);
    }

    @Override
    public Strip settled(StripWorld world, BlockPos at) {
        return StripLaying.withEnds(world, at, this);
    }

    /** The ends at which it goes on round the outside of a block, filling the corner. */
    public List<StripPath.End> wraps() {
        return endsOfKind(EndKind.ROUND);
    }

    /** The ends at which it is cut, joining nothing. */
    public List<StripPath.End> cuts() {
        return endsOfKind(EndKind.CUT);
    }

    private List<StripPath.End> endsOfKind(EndKind kind) {
        List<StripPath.End> ends = new ArrayList<>();
        path.ends().stream().filter(end -> at(end) == kind).forEach(ends::add);
        return ends;
    }
}

package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A junction as it lies in its block: a T or a cross, flat on one face (see {@link JunctionShape}), its arms its
 * ends, each always plain, joining strips beside it on its face as a strip's ends do (docs/plan.md 3, decision 19).
 * Shears cut an arm off, rather than cap it, and an arm that joins no strip goes, the junction becoming a T again, or
 * a strip along its two arms left.
 */
public record JunctionStrip(JunctionShape shape) implements Laid {
    @Override
    public List<StripPath.End> ends() {
        return shape.ends();
    }

    /** Plain at every arm: a junction is never cut nor round. */
    @Override
    public EndKind at(Laid.End end) {
        return EndKind.PLAIN;
    }

    /** Cut at an arm, the junction without it; otherwise as it is, its arms plain. */
    @Override
    public Laid with(Laid.End end, EndKind kind) {
        if (kind != EndKind.CUT || !ends().contains(end)) {
            return this;
        }
        List<StripPath.End> kept = new ArrayList<>(ends());
        kept.remove(end);
        return of(kept);
    }

    @Override
    public JunctionStrip turned(UnaryOperator<Direction> turn) {
        return new JunctionStrip(shape.turned(turn));
    }

    /**
     * As it lies among the strips round it now: its arms that join strips kept, and where fewer than three do, a strip
     * along them, filled up with its other arms in their order to two, round at each end it goes on round a corner into
     * a strip.
     */
    @Override
    public Laid settled(StripWorld world, BlockPos at) {
        Set<StripPath.End> kept = new LinkedHashSet<>();
        joinedEnds(world, at).forEach(end -> kept.add((StripPath.End) end));
        if (kept.size() == ends().size()) {
            return this;
        }
        for (StripPath.End end : ends()) {
            if (kept.size() < 2) {
                kept.add(end);
            }
        }
        Laid now = of(new ArrayList<>(kept));
        return now instanceof Strip strip ? StripLaying.withEnds(world, at, strip) : now;
    }

    /** The junction with an arm out to an end besides, or as it is where that end is not one its face has free. */
    public JunctionStrip withArm(StripPath.End end) {
        Set<StripPath.End> arms = new LinkedHashSet<>(ends());
        arms.add(end);
        JunctionShape wider = JunctionShape.with(arms);
        return wider == null ? this : new JunctionStrip(wider);
    }

    /** The strip with arms out to the ends given, all on one face: a junction for three or four, else a plain strip. */
    static Laid of(List<StripPath.End> arms) {
        JunctionShape shape = JunctionShape.with(new LinkedHashSet<>(arms));
        return shape != null ? new JunctionStrip(shape) : Strip.plain(StripPath.between(arms.get(0), arms.get(1)));
    }
}

package dev.glowline.strip;

import dev.glowline.strip.rules.StripPath;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * The chevrons some strips carry (docs/plan.md 6): a little arrowhead over a strip's bar toward one end of it, glowing
 * in the strip's colour, which a light reel gives every eighth strip it lays, pointing back along its trail to where it
 * began, so a player finds the way home. A strip keeps which end its chevron points to in its block entity, not its
 * block state, as a strip's states are already as many as memory allows on 1.20.1 and 1.21.1; so a client draws the
 * chevrons itself each frame, over the strips it knows to carry one, which their block entities tell it as they arrive
 * and leave. Its cost is so the chevrons in sight, never the strips.
 */
public final class StripChevrons {
    /** The strips carrying a chevron in each level a client has, as their block entities arrive and leave. */
    private static final Map<Level, Set<BlockPos>> MARKED = new WeakHashMap<>();

    private StripChevrons() {
    }

    /**
     * The strips carrying a chevron in a level a client has, as it knows them now: a copy, as looking at one may bring
     * its block entity about, which changes what is known.
     */
    public static Set<BlockPos> in(Level level) {
        return Set.copyOf(MARKED.getOrDefault(level, Set.of()));
    }

    /** A chevron's boxes over a strip's bar toward an end of its path, pointing to it, in the block's fractions. */
    public static List<AABB> boxes(StripPath.End end) {
        return StripShapes.chevron(end.face(), end.edge());
    }

    /** On a client, a strip's block entity arrived, changed or left: whether it carries a chevron now. */
    static void noted(Level level, BlockPos strip, boolean carries) {
        if (carries) {
            MARKED.computeIfAbsent(level, any -> new HashSet<>()).add(strip.immutable());
            return;
        }
        Set<BlockPos> marked = MARKED.get(level);
        if (marked != null) {
            marked.remove(strip);
        }
    }
}

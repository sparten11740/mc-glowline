package dev.glowline.strip.rules;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;

/**
 * Runs: the strips of one kind joined end to end, one after another, as a controller lights them (docs/plan.md 4.1),
 * along faces or along the edges where faces meet (see {@link Laid}). A run is found by walking its joints out from
 * one strip both ways, never across a cut end, and no further than a bound, so a run looping through a whole build
 * never costs more than that. Each strip is known by how many joints it lies from the strip the walk began at, which
 * is where a chase starts and a gauge fills from.
 */
public final class StripRuns {
    private StripRuns() {
    }

    /**
     * A run as walked: its strips, each by how many joints it lies from the first; and whether it went on past the
     * bound, leaving strips out.
     */
    public record Run(Map<BlockPos, Integer> steps, boolean bounded) {
        /** No run: no strip where one was looked for. */
        public static final Run NONE = new Run(Map.of(), false);

        public Run {
            steps = Map.copyOf(steps);
        }

        /** Its strips, in no order. */
        public Set<BlockPos> strips() {
            return steps.keySet();
        }

        /** How many strips it has. */
        public int size() {
            return steps.size();
        }

        /** The most joints any of its strips lies from the first: how far a chase goes before it starts again. */
        public int length() {
            return steps.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        }
    }

    /**
     * The run of the strip of either kind in a block, walked out from it both ways, at most so many strips; none where
     * none lies. A strip joins only strips of its own kind, so the run is all of the kind it starts from.
     */
    public static Run walk(StripWorld world, BlockPos from, int bound) {
        if (world.laidAt(from) == null) {
            return Run.NONE;
        }
        Walk walk = new Walk(bound);
        walk.reach(from.immutable(), 0);
        while (!walk.waiting.isEmpty()) {
            BlockPos at = walk.waiting.removeFirst();
            world.laidAt(at).joinedTo(world, at).forEach(next -> walk.reach(next, walk.steps.get(at) + 1));
        }
        return new Run(walk.steps, walk.bounded);
    }

    /** A walk under way: the strips reached and how far each lies, those still to walk on from, and the bound. */
    private static final class Walk {
        private final int bound;
        private final Map<BlockPos, Integer> steps = new LinkedHashMap<>();
        private final Deque<BlockPos> waiting = new ArrayDeque<>();
        private boolean bounded;

        Walk(int bound) {
            this.bound = bound;
        }

        /** Reaches a strip so many joints out, to walk on from it, unless reached already or past the bound. */
        void reach(BlockPos at, int step) {
            if (steps.containsKey(at)) {
                return;
            }
            if (steps.size() >= bound) {
                bounded = true;
                return;
            }
            steps.put(at, step);
            waiting.addLast(at);
        }
    }
}

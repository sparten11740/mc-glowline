package dev.glowline.strip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/**
 * Runs as a controller finds them: walked both ways along their joints, never across a cut, and within a bound, of
 * strips on faces or corner strips, never both.
 */
class StripRunsTest {
    /** A run straight along the floor, north to south, in the blocks at x 0 and y 1 from z 0 to 4. */
    private static final String ALONG = "down:north down:south";

    /** Walked from its middle, a straight run reaches both ends, each strip by how many joints it lies from there. */
    @Test
    void walksBothWays() {
        World world = new World().row(5);
        StripRuns.Run run = StripRuns.walk(world, at(2), 64);
        assertEquals(Map.of(at(0), 2, at(1), 1, at(2), 0, at(3), 1, at(4), 2), run.steps());
        assertEquals(2, run.length());
        assertFalse(run.bounded());
    }

    /** A run longer than the bound is walked only so far, and says it left strips out. */
    @Test
    void stopsAtTheBound() {
        StripRuns.Run run = StripRuns.walk(new World().row(10), at(0), 4);
        assertEquals(4, run.size());
        assertTrue(run.bounded());
    }

    /** A cut joint ends a run: the strips past it are another run. */
    @Test
    void stopsAtACut() {
        World world = new World().row(5);
        world.strips.put(at(2), new Strip(StripPath.between(end("down:north"), end("down:south")), EndKind.PLAIN,
            EndKind.CUT));
        world.strips.put(at(3), new Strip(StripPath.between(end("down:north"), end("down:south")), EndKind.CUT,
            EndKind.PLAIN));
        assertEquals(3, StripRuns.walk(world, at(0), 64).size());
        assertEquals(2, StripRuns.walk(world, at(4), 64).size());
    }

    /** A ring round a block is walked once round, every strip of it reached from any. */
    @Test
    void walksARingOnce() {
        World world = new World();
        world.strips.put(new BlockPos(-1, 0, 0), plain("east:north east:south"));
        world.strips.put(new BlockPos(0, 0, -1), plain("south:west south:east"));
        world.strips.put(new BlockPos(1, 0, 0), plain("west:north west:south"));
        world.strips.put(new BlockPos(0, 0, 1), plain("north:west north:east"));
        StripRuns.Run run = StripRuns.walk(world, new BlockPos(1, 0, 0), 64);
        assertEquals(4, run.size());
        assertEquals(2, run.length());
        assertFalse(run.bounded());
    }

    /**
     * Corner strips make runs of their own: three along the edge where a ceiling meets a north wall, turning at the
     * room's corner and on along the east wall's, are one run of five, walked from either end; and a strip lying on the
     * ceiling beside the run's end, whose end lies at the middle of a face's edge, joins none of it.
     */
    @Test
    void cornerStripsMakeARunOfTheirOwn() {
        World world = new World();
        for (int x = 0; x < 3; x++) {
            world.strips.put(new BlockPos(x, 0, 0), corner("up-north:west up-north:east"));
        }
        world.strips.put(new BlockPos(3, 0, 0), corner("up-north:west up-east:south"));
        world.strips.put(new BlockPos(3, 0, 1), corner("up-east:north up-east:south"));
        world.strips.put(new BlockPos(-1, 0, 0), plain("up:west up:east"));
        StripRuns.Run run = StripRuns.walk(world, new BlockPos(3, 0, 1), 64);
        assertEquals(5, run.size());
        assertEquals(4, run.length());
        assertEquals(4, run.steps().get(new BlockPos(0, 0, 0)));
        assertEquals(1, StripRuns.walk(world, new BlockPos(-1, 0, 0), 64).size());
    }

    /** Where no strip lies there is no run. */
    @Test
    void noStripNoRun() {
        assertEquals(StripRuns.Run.NONE, StripRuns.walk(new World(), at(0), 64));
    }

    private static BlockPos at(int z) {
        return new BlockPos(0, 1, z);
    }

    private static StripPath.End end(String name) {
        return StripPath.End.parse(name);
    }

    private static CornerStrip corner(String ends) {
        String[] both = ends.split(" ");
        return CornerStrip.plain(CornerPath.between(CornerPath.End.parse(both[0]), CornerPath.End.parse(both[1])));
    }

    private static Strip plain(String ends) {
        String[] both = ends.split(" ");
        return Strip.plain(StripPath.between(end(both[0]), end(both[1])));
    }

    /** A world of strips of either kind alone, every face holding them. */
    private static final class World implements StripWorld {
        private final Map<BlockPos, Laid> strips = new HashMap<>();

        /** So many strips in a row along the floor from z 0. */
        World row(int length) {
            for (int z = 0; z < length; z++) {
                strips.put(at(z), plain(ALONG));
            }
            return this;
        }

        @Nullable
        @Override
        public Laid laidAt(BlockPos pos) {
            return strips.get(pos);
        }

        @Override
        public boolean holds(BlockPos pos, Direction face) {
            return true;
        }
    }
}

package dev.glowline.strip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/**
 * Junctions (docs/plan.md 3, decision 19): their shapes' numbering, which saved worlds depend on and
 * junction_shapes.json records; a strip laid against a run's side making one, only where no strip runs toward it nor
 * can turn to it; shears cutting an arm off and mending it back; a strip broken at an arm leaving a strip again; and a
 * run walked out along every branch.
 */
class JunctionTest {
    /** How many shapes a junction has: on each of six faces, four T's and a cross. */
    private static final int SHAPES = 30;
    /** A strip running west to east, and one north to south, on the floor. */
    private static final String WEST_EAST = "down:west down:east";
    private static final String NORTH_SOUTH = "down:north down:south";

    /**
     * Every shape keeps the number junction_shapes.json gives it. Missing, the table is written from the shapes as they
     * are, for committing; present, it is never rewritten, since a world saved with one numbering must load the same.
     */
    @Test
    void numbersAreFrozen() throws IOException {
        Path table = Path.of(System.getProperty("glowline.junctionShapes"));
        if (!Files.exists(table)) {
            JsonArray shapes = new JsonArray();
            JunctionShape.ALL.forEach(shape -> shapes.add(shape.toString()));
            JsonObject written = new JsonObject();
            written.add("shapes", shapes);
            Files.writeString(table, written + "\n", StandardCharsets.UTF_8);
            fail("Wrote " + table + " from the shapes as they are: commit it");
        }
        List<String> frozen = new ArrayList<>();
        JsonParser.parseString(Files.readString(table)).getAsJsonObject().getAsJsonArray("shapes")
            .forEach(shape -> frozen.add(shape.getAsString()));
        List<String> now = JunctionShape.ALL.stream().map(JunctionShape::toString).toList();
        assertEquals(frozen, now, "Junction shape numbers changed their arms");
    }

    /** There are 30 shapes, each numbered by its place, with three arms or four on one face. */
    @Test
    void thereAreFourTeesAndACrossOnEachFace() {
        assertEquals(SHAPES, JunctionShape.ALL.size());
        for (int number = 0; number < SHAPES; number++) {
            JunctionShape shape = JunctionShape.of(number);
            assertEquals(number, shape.number());
            assertEquals(shape.gap() == null ? 4 : 3, shape.ends().size());
            assertTrue(shape.ends().stream().allMatch(end -> end.face() == shape.face()));
        }
    }

    /** Turned a quarter round, as its block is, a T's gap turns with it, and its arms with their ends. */
    @Test
    void aTeeTurnsWithItsBlock() {
        UnaryOperator<Direction> quarter = way -> way.getAxis() == Direction.Axis.Y ? way : way.getClockWise();
        JunctionShape tee = new JunctionShape(Direction.DOWN, Direction.NORTH);
        JunctionShape turned = tee.turned(quarter);
        assertEquals(new JunctionShape(Direction.DOWN, Direction.EAST), turned);
        assertEquals(Set.copyOf(tee.ends().stream().map(end -> end.turned(quarter)).toList()),
            Set.copyOf(turned.ends()));
    }

    /**
     * A strip laid against the middle of a straight run's side, with nothing running toward it, makes the strip there a
     * T, with an arm out to it, and runs straight out from it.
     */
    @Test
    void aStripLaidByARunsMiddleMakesATee() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        Map<BlockPos, Laid> laid = floor.lay(2, 1, false);
        assertEquals(Strip.plain(path(NORTH_SOUTH)), laid.get(at(2, 1)));
        assertEquals(new JunctionStrip(new JunctionShape(Direction.DOWN, Direction.NORTH)), laid.get(at(2, 0)));
    }

    /** By a run's end, the end bends round to the new strip, as it always did, and no junction forms. */
    @Test
    void byARunsEndTheEndBendsInstead() {
        Floor floor = new Floor().run(WEST_EAST, 0, 2);
        Map<BlockPos, Laid> laid = floor.lay(2, 1, false);
        assertEquals(Strip.plain(path("down:west down:south")), laid.get(at(2, 0)));
    }

    /** A strip laid against a T's bare side makes it a cross. */
    @Test
    void aFourthStripMakesACross() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        floor.apply(floor.lay(2, 1, false));
        Map<BlockPos, Laid> laid = floor.lay(2, -1, false);
        assertEquals(new JunctionStrip(new JunctionShape(Direction.DOWN, null)), laid.get(at(2, 0)));
    }

    /** Laid sneaking, a strip beside a run's middle joins and turns nothing. */
    @Test
    void sneakingMakesNoJunction() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        Map<BlockPos, Laid> laid = floor.lay(2, 1, true);
        assertEquals(1, laid.size());
    }

    /** A run laid up to another run's middle joins it in a T as its last strip goes down. */
    @Test
    void aRunLaidUpToAnothersMiddleJoinsItInATee() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        floor.strips.put(at(2, 3), Strip.plain(path(NORTH_SOUTH)));
        floor.strips.put(at(2, 2), Strip.plain(path(NORTH_SOUTH)));
        Map<BlockPos, Laid> laid = floor.lay(2, 1, false);
        assertEquals(Strip.plain(path(NORTH_SOUTH)), laid.get(at(2, 1)));
        assertInstanceOf(JunctionStrip.class, laid.get(at(2, 0)));
    }

    /** A bend with a strip laid against its outer side becomes a T, as Jan's loose strip beside a bend now does. */
    @Test
    void aStripLaidByABendMakesATee() {
        Floor floor = new Floor();
        floor.strips.put(at(-1, 0), Strip.plain(path(WEST_EAST)));
        floor.strips.put(at(0, 0), Strip.plain(path("down:west down:south")));
        floor.strips.put(at(0, 1), Strip.plain(path(NORTH_SOUTH)));
        Map<BlockPos, Laid> laid = floor.lay(1, 0, false);
        assertEquals(Strip.plain(path(WEST_EAST)), laid.get(at(1, 0)));
        assertEquals(new JunctionStrip(new JunctionShape(Direction.DOWN, Direction.NORTH)), laid.get(at(0, 0)));
    }

    /**
     * Shears near a T's arm cut it off, the T a strip again along its other arms and the strip it joined cut; shears on
     * that cut end mend it, and the strip takes its arm back.
     */
    @Test
    void shearsCutAnArmOffAndMendItBack() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        floor.apply(floor.lay(2, 1, false));
        Map<BlockPos, Laid> cut = StripShears.shear(floor, at(2, 0), 0.5, 0.05, 0.95);
        assertEquals(Strip.plain(path(WEST_EAST)), cut.get(at(2, 0)));
        assertTrue(cut.get(at(2, 1)).cutAt(end("down:north")));
        floor.apply(cut);
        Map<BlockPos, Laid> mended = StripShears.shear(floor, at(2, 1), 0.5, 0.05, 0.05);
        assertFalse(mended.get(at(2, 1)).cutAt(end("down:north")));
        assertInstanceOf(JunctionStrip.class, mended.get(at(2, 0)));
    }

    /** A T whose arm's strip is broken is a strip again along its other two arms. */
    @Test
    void aTeeWhoseArmsStripGoesIsAStripAgain() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        floor.apply(floor.lay(2, 1, false));
        floor.strips.remove(at(2, 1));
        assertEquals(Strip.plain(path(WEST_EAST)), StripLaying.cornersAround(floor, at(2, 1)).get(at(2, 0)));
    }

    /** A run with a T is walked out along every branch, each strip by its fewest joints from the start. */
    @Test
    void aRunIsWalkedOutAlongEveryBranch() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        floor.apply(floor.lay(2, 1, false));
        StripRuns.Run run = StripRuns.walk(floor, at(0, 0), 64);
        assertEquals(Map.of(at(0, 0), 0, at(1, 0), 1, at(2, 0), 2, at(3, 0), 3, at(4, 0), 4, at(2, 1), 3),
            run.steps());
    }

    /** A strip whose end is cut is never made a junction, as its arm there would lose the cut. */
    @Test
    void aStripWithACutEndTakesNoArm() {
        Floor floor = new Floor().run(WEST_EAST, 0, 4);
        floor.strips.put(at(2, 0), new Strip(path(WEST_EAST), EndKind.CUT, EndKind.PLAIN));
        floor.strips.put(at(1, 0), new Strip(path(WEST_EAST), EndKind.PLAIN, EndKind.CUT));
        assertNull(StripLaying.branchedToward(floor, end("down:north").joints(at(2, 1)).get(0)));
    }

    private static BlockPos at(int x, int z) {
        return new BlockPos(x, 0, z);
    }

    private static StripPath.End end(String name) {
        return StripPath.End.parse(name);
    }

    private static StripPath path(String ends) {
        String[] both = ends.split(" ");
        return StripPath.between(end(both[0]), end(both[1]));
    }

    /** A floor at y -1 under the blocks at y 0, holding strips on it and nowhere else. */
    private static final class Floor implements StripWorld {
        private final Map<BlockPos, Laid> strips = new HashMap<>();

        /** Strips along a path in a row along x at z 0, from one x to another. */
        Floor run(String ends, int from, int to) {
            for (int x = from; x <= to; x++) {
                strips.put(at(x, 0), Strip.plain(path(ends)));
            }
            return this;
        }

        /** What laying a strip on the floor at a place changes, its layer facing north, sneaking or not. */
        Map<BlockPos, Laid> lay(int x, int z, boolean alone) {
            return StripLaying.lay(this, at(x, z), Direction.DOWN, Direction.NORTH, 0, alone);
        }

        /** The strips changed, as they lie now. */
        void apply(Map<BlockPos, Laid> changed) {
            strips.putAll(changed);
        }

        @Nullable
        @Override
        public Laid laidAt(BlockPos pos) {
            return strips.get(pos);
        }

        @Override
        public boolean holds(BlockPos pos, Direction face) {
            return face == Direction.DOWN;
        }
    }
}

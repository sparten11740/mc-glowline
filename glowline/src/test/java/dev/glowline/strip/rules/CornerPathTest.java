package dev.glowline.strip.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/**
 * The corner strip's paths: their numbering, which saved worlds depend on and corner_paths.json records; how many there
 * are of each shape; and how they turn and meet the corner strips beside them.
 */
class CornerPathTest {
    /** How many ways a corner strip can run through its block: 12 straight along an edge, 24 turning at a corner. */
    private static final int PATHS = 36;
    private static final int STRAIGHT = 12;
    /** How many edges a block has, and how many paths lie along each: straight, and turning at either end two ways. */
    private static final int EDGES = 12;
    private static final int THROUGH_EACH = 5;

    /**
     * Every path keeps the number corner_paths.json gives it. Missing, the table is written from the paths as they are,
     * for committing; present, it is never rewritten, since a world saved with one numbering must load the same.
     */
    @Test
    void numbersAreFrozen() throws IOException {
        Path table = Path.of(System.getProperty("glowline.cornerPaths"));
        if (!Files.exists(table)) {
            Files.writeString(table, tableOf(CornerPath.ALL), StandardCharsets.UTF_8);
            fail("Wrote " + table + " from the paths as they are: commit it");
        }
        List<String> frozen = new ArrayList<>();
        JsonParser.parseString(Files.readString(table)).getAsJsonObject().getAsJsonArray("paths")
            .forEach(path -> frozen.add(path.getAsString()));
        List<String> changed = new ArrayList<>();
        for (int number = 0; number < Math.max(frozen.size(), CornerPath.ALL.size()); number++) {
            String was = number < frozen.size() ? frozen.get(number) : "nothing";
            String now = number < CornerPath.ALL.size() ? CornerPath.of(number).toString() : "nothing";
            if (!was.equals(now)) {
                changed.add(number + ": " + was + " -> " + now);
            }
        }
        assertTrue(changed.isEmpty(), "Corner path numbers changed their ends:\n" + String.join("\n", changed));
    }

    /** There are 36 paths: 12 straight, each along a whole edge, and 24 turning, each along two edges meeting. */
    @Test
    void thereAre12StraightPathsAnd24Turns() {
        assertEquals(PATHS, CornerPath.ALL.size());
        assertEquals(STRAIGHT, CornerPath.ALL.stream().filter(path -> path.edges().size() == 1).count());
        assertEquals(EDGES, CornerPath.Edge.ALL.size());
        CornerPath.Edge.ALL
            .forEach(edge -> assertEquals(THROUGH_EACH, CornerPath.through(edge).size(), edge::toString));
        CornerPath.Edge.ALL.forEach(edge -> assertEquals(CornerPath.along(edge), CornerPath.through(edge).get(0)));
    }

    /**
     * A turn runs along two edges sharing a face, each from its far end to the corner where they meet: round a room's
     * corner under its ceiling, and from a ceiling's edge down the corner where two walls meet.
     */
    @Test
    void turnsGoRoundCornersAlongTwoEdges() {
        CornerPath roundTheRoom = CornerPath.between(end("up-north:west"), end("up-east:south"));
        CornerPath downTheCorner = CornerPath.between(end("up-north:west"), end("north-east:down"));
        assertEquals(List.of(CornerPath.Edge.parse("up-north"), CornerPath.Edge.parse("up-east")),
            roundTheRoom.edges());
        assertEquals(4, downTheCorner.arms().size());
        assertEquals(null, CornerPath.between(end("up-north:west"), end("up-east:north")));
        assertEquals(null, CornerPath.between(end("up-north:west"), end("down-south:east")));
    }

    @Test
    void eachPathKnowsItsNumber() {
        for (int number = 0; number < PATHS; number++) {
            assertEquals(number, CornerPath.of(number).number());
        }
    }

    @Test
    void endsAreReadBackFromTheirNames() {
        for (CornerPath path : CornerPath.ALL) {
            assertEquals(path.first(), CornerPath.End.parse(path.first().toString()));
            assertEquals(path, CornerPath.between(CornerPath.End.parse(path.second().toString()), path.first()));
        }
    }

    /**
     * Turned a quarter round any axis four times, and mirrored twice, every path is back where it was, and each turn
     * turns both its ends.
     */
    @Test
    void pathsTurnRoundAndBack() {
        for (Direction.Axis axis : Direction.Axis.values()) {
            UnaryOperator<Direction> quarter = direction -> direction.getAxis() == axis ? direction
                : direction.getClockWise(axis);
            assertTurnsBack(quarter, 4);
        }
        assertTurnsBack(direction -> direction.getAxis() == Direction.Axis.X ? direction.getOpposite() : direction, 2);
    }

    /** Each path turned so many times comes back to itself, each turn turning both its ends. */
    private static void assertTurnsBack(UnaryOperator<Direction> turn, int times) {
        for (CornerPath path : CornerPath.ALL) {
            CornerPath turned = path.turned(turn);
            boolean bothTurned = turned.has(path.first().turned(turn)) && turned.has(path.second().turned(turn));
            assertTrue(bothTurned, path::toString);
            for (int time = 1; time < times; time++) {
                turned = turned.turned(turn);
            }
            assertEquals(path, turned);
        }
    }

    /** From the corner strip an end goes on into, that strip's end leads straight back, along the same edge. */
    @Test
    void jointsLeadBack() {
        for (CornerPath path : CornerPath.ALL) {
            for (CornerPath.End end : path.ends()) {
                CornerPath.Joint joint = end.joint(BlockPos.ZERO);
                assertEquals(new CornerPath.Joint(BlockPos.ZERO, end), joint.end().joint(joint.at()), end::toString);
                assertEquals(end, joint.meeting(), end::toString);
                assertEquals(end.edge(), joint.end().edge(), end::toString);
            }
        }
    }

    private static CornerPath.End end(String name) {
        return CornerPath.End.parse(name);
    }

    /** The table as corner_paths.json holds it: each path's ends, by number. */
    private static String tableOf(List<CornerPath> paths) {
        StringBuilder table = new StringBuilder("{\n  \"about\": \"The ways a corner strip runs through its block, by"
            + " the number its block state keeps (CornerPath). Frozen: a number never changes its ends.\",\n"
            + "  \"paths\": [\n");
        for (int number = 0; number < paths.size(); number++) {
            table.append("    \"").append(paths.get(number)).append(number < paths.size() - 1 ? "\",\n" : "\"\n");
        }
        return table.append("  ]\n}\n").toString();
    }
}

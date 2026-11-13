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
 * The strip's paths: their numbering, which saved worlds depend on and strip_paths.json records, and how they turn and
 * meet the strips beside them.
 */
class StripPathTest {
    /** How many ways a strip can run through its block: 36 across one face, 108 round the inside of a corner. */
    private static final int PATHS = 144;

    /**
     * Every path keeps the number strip_paths.json gives it. Missing, the table is written from the paths as they are,
     * for committing; present, it is never rewritten, since a world saved with one numbering must load the same.
     */
    @Test
    void numbersAreFrozen() throws IOException {
        Path table = Path.of(System.getProperty("glowline.stripPaths"));
        if (!Files.exists(table)) {
            Files.writeString(table, tableOf(StripPath.ALL), StandardCharsets.UTF_8);
            fail("Wrote " + table + " from the paths as they are: commit it");
        }
        List<String> frozen = new ArrayList<>();
        JsonParser.parseString(Files.readString(table)).getAsJsonObject().getAsJsonArray("paths")
            .forEach(path -> frozen.add(path.getAsString()));
        List<String> changed = new ArrayList<>();
        for (int number = 0; number < Math.max(frozen.size(), StripPath.ALL.size()); number++) {
            String was = number < frozen.size() ? frozen.get(number) : "nothing";
            String now = number < StripPath.ALL.size() ? StripPath.of(number).toString() : "nothing";
            if (!was.equals(now)) {
                changed.add(number + ": " + was + " -> " + now);
            }
        }
        assertTrue(changed.isEmpty(), "Path numbers changed their ends:\n" + String.join("\n", changed));
    }

    @Test
    void thereAre144Paths() {
        assertEquals(PATHS, StripPath.ALL.size());
    }

    @Test
    void eachPathKnowsItsNumber() {
        for (int number = 0; number < PATHS; number++) {
            assertEquals(number, StripPath.of(number).number());
        }
    }

    @Test
    void endsAreReadBackFromTheirNames() {
        for (StripPath path : StripPath.ALL) {
            assertEquals(path.first(), StripPath.End.parse(path.first().toString()));
            assertEquals(path, StripPath.between(StripPath.End.parse(path.second().toString()), path.first()));
        }
    }

    /** Turned a quarter round four times, every path is back where it was, and each turn turns both its ends. */
    @Test
    void pathsTurnRoundAndBack() {
        UnaryOperator<Direction> quarter = direction -> direction.getAxis() == Direction.Axis.Y ? direction
            : direction.getClockWise();
        for (StripPath path : StripPath.ALL) {
            StripPath turned = path.turned(quarter);
            boolean bothTurned = turned.has(path.first().turned(quarter)) && turned.has(path.second().turned(quarter));
            assertTrue(bothTurned, path::toString);
            assertEquals(path, turned.turned(quarter).turned(quarter).turned(quarter));
        }
    }

    /** From the strip an end goes on into, that strip's end leads straight back, the same way round. */
    @Test
    void jointsLeadBack() {
        for (StripPath path : StripPath.ALL) {
            path.ends().forEach(StripPathTest::assertJointsLeadBack);
        }
    }

    /** Each joint of an end, at the origin, leads back to it from the strip there, and meets it. */
    private static void assertJointsLeadBack(StripPath.End end) {
        BlockPos here = BlockPos.ZERO;
        for (StripPath.Joint joint : end.joints(here)) {
            StripPath.Joint back = new StripPath.Joint(here, end, joint.round());
            assertTrue(joint.end().joints(joint.at()).contains(back), () -> end + " via " + joint);
            assertEquals(end, joint.meeting(), () -> end + " via " + joint);
        }
    }

    /** The table as strip_paths.json holds it: each path's ends, by number. */
    private static String tableOf(List<StripPath> paths) {
        StringBuilder table = new StringBuilder("{\n  \"about\": \"The ways a strip runs through its block, by the"
            + " number its block state keeps (StripPath). Frozen: a number never changes its ends.\",\n"
            + "  \"paths\": [\n");
        for (int number = 0; number < paths.size(); number++) {
            table.append("    \"").append(paths.get(number)).append(number < paths.size() - 1 ? "\",\n" : "\"\n");
        }
        return table.append("  ]\n}\n").toString();
    }
}

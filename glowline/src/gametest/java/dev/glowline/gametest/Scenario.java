package dev.glowline.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A scenario of laying strips and what should come of it, one of the files in src/test/resources/scenarios that the
 * unit tests, the GameTests and the play tests all play (docs/plan.md 9). Its steps set blocks, break them and lay
 * strips, each lay as a player does it: the block clicked, its face, the point clicked on it and where the player
 * looks, so nothing is left to aiming; and shears used on strips. Its expectations name a block and the path of the
 * strip lying there, by its ends, and where it fills a corner and where it is cut. Positions count from the corner of
 * the empty site a GameTest stands in.
 *
 * @param name the file's name, without .json
 */
public record Scenario(String name, String about, List<Step> steps, List<Expectation> expectations) {
    /** The system property naming the folder the scenarios are in, which the builds set for the tests they run. */
    public static final String FOLDER = "glowline.scenarios";

    /** A step of a scenario. */
    public sealed interface Step permits Fill, Break, Lay, Shear {
        /** Hands the step to whatever plays it, by its kind. */
        void playOn(StepPlayer player);
    }

    /**
     * What plays a scenario's steps: one method for each kind of step, so a kind added is one that no player can leave
     * out.
     */
    public interface StepPlayer {
        void fill(Fill fill);

        void breakBlock(Break broken);

        void lay(Lay lay);

        void shear(Shear shear);
    }

    /** Every block from one corner to the other set to a block, by its id; "minecraft:air" clears them. */
    public record Fill(BlockPos from, BlockPos to, String block) implements Step {
        @Override
        public void playOn(StepPlayer player) {
            player.fill(this);
        }
    }

    /** A block broken, as a player in creative mode breaks it. */
    public record Break(BlockPos at) implements Step {
        @Override
        public void playOn(StepPlayer player) {
            player.breakBlock(this);
        }
    }

    /**
     * A strip laid as a player lays one: clicking a face of a block, at a point on it (counted from the block's corner,
     * in blocks), facing a way and looking up or down, sneaking or not.
     *
     * @param yaw   which way the player faces, in Minecraft's degrees: 0 south, 90 west, 180 north, -90 east
     * @param pitch how far the player looks down, in degrees, negative looking up
     */
    public record Lay(BlockPos click, Direction face, double[] hit, float yaw, float pitch, boolean sneak)
        implements Step {
        @Override
        public void playOn(StepPlayer player) {
            player.lay(this);
        }

        /** The block the strip goes into: the one beside the face clicked. */
        public BlockPos strip() {
            return click.relative(face);
        }

        /** The face of its block the strip lies on: back toward the block clicked. */
        public Direction against() {
            return face.getOpposite();
        }

        /** Which way the player faces, level. */
        public Direction facing() {
            return Direction.fromYRot(yaw);
        }
    }

    /**
     * Shears used on the strip in a block, as a player uses them: clicking it at a point on it (counted from the
     * block's corner, in blocks), which picks the end nearest.
     */
    public record Shear(BlockPos at, double[] hit) implements Step {
        @Override
        public void playOn(StepPlayer player) {
            player.shear(this);
        }
    }

    /**
     * What should lie in a block afterwards: a strip with a path, or none; and, when named, the ends at which the strip
     * fills a corner round the outside of a block, and those at which it is cut.
     */
    public record Expectation(BlockPos at, @Nullable StripPath path, @Nullable List<StripPath.End> wraps,
        @Nullable List<StripPath.End> cuts) {
        /** What failed, when the strip found in its block, or none, is not what it asks for; else nothing. */
        @Nullable
        public String missed(@Nullable Strip found) {
            return meets(found) ? null : this + ", but " + (found == null ? "no strip" : found.path() + ", corners at "
                + found.wraps() + ", cut at " + found.cuts());
        }

        private boolean meets(@Nullable Strip found) {
            if (found == null || path == null) {
                return found == null && path == null;
            }
            boolean cornersMatch = wraps == null || Set.copyOf(wraps).equals(Set.copyOf(found.wraps()));
            boolean cutsMatch = cuts == null || Set.copyOf(cuts).equals(Set.copyOf(found.cuts()));
            return found.path().equals(path) && cornersMatch && cutsMatch;
        }

        /** The expectation as written, for saying what failed. */
        @Override
        public String toString() {
            String wrapped = wraps == null ? "" : ", corners at " + wraps;
            String cut = cuts == null ? "" : ", cut at " + cuts;
            return at.toShortString() + ": " + (path == null ? "no strip" : path) + wrapped + cut;
        }
    }

    /** Every scenario in the folder the builds name, by name. */
    public static List<Scenario> all() {
        Path folder = Path.of(System.getProperty(FOLDER));
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(file -> file.toString().endsWith(".json")).sorted().map(Scenario::read).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not list the scenarios in " + folder, e);
        }
    }

    /** A scenario from its file. */
    public static Scenario read(Path file) {
        try {
            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            String name = file.getFileName().toString().replaceFirst("\\.json$", "");
            List<Step> steps = new ArrayList<>();
            json.getAsJsonArray("steps").forEach(step -> steps.add(step(step.getAsJsonObject())));
            List<Expectation> expectations = new ArrayList<>();
            json.getAsJsonArray("expect").forEach(expect -> expectations.add(expectation(expect.getAsJsonObject())));
            return new Scenario(name, json.get("about").getAsString(), steps, expectations);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the scenario " + file, e);
        }
    }

    private static Step step(JsonObject step) {
        if (step.has("fill")) {
            JsonArray corners = step.getAsJsonArray("fill");
            return new Fill(pos(corners.get(0)), pos(corners.get(1)), step.get("block").getAsString());
        }
        if (step.has("break")) {
            return new Break(pos(step.get("break")));
        }
        if (step.has("shear")) {
            JsonObject shear = step.getAsJsonObject("shear");
            return new Shear(pos(shear.get("at")), point(shear.getAsJsonArray("hit")));
        }
        JsonObject lay = step.getAsJsonObject("lay");
        boolean sneak = lay.has("sneak") && lay.get("sneak").getAsBoolean();
        return new Lay(pos(lay.get("click")), StripPath.directionNamed(lay.get("face").getAsString()),
            point(lay.getAsJsonArray("hit")), lay.get("yaw").getAsFloat(), lay.get("pitch").getAsFloat(), sneak);
    }

    /** A point on a block, from its corner, in blocks. */
    private static double[] point(JsonArray hit) {
        return new double[] {hit.get(0).getAsDouble(), hit.get(1).getAsDouble(), hit.get(2).getAsDouble()};
    }

    private static Expectation expectation(JsonObject expect) {
        String path = expect.get("path").getAsString();
        return new Expectation(pos(expect.get("at")), path.equals("none") ? null : path(path), ends(expect, "wraps"),
            ends(expect, "cuts"));
    }

    /** A list of ends an expectation names, by their names, or nothing where it names none. */
    @Nullable
    private static List<StripPath.End> ends(JsonObject expect, String key) {
        if (!expect.has(key)) {
            return null;
        }
        List<StripPath.End> ends = new ArrayList<>();
        for (JsonElement end : expect.getAsJsonArray(key)) {
            ends.add(StripPath.End.parse(end.getAsString()));
        }
        return ends;
    }

    /** A path by its two ends, either way round, as "down:north down:south". */
    private static StripPath path(String ends) {
        String[] both = ends.split(" ");
        StripPath path = StripPath.between(StripPath.End.parse(both[0]), StripPath.End.parse(both[1]));
        if (path == null) {
            throw new IllegalArgumentException("No path has the ends " + ends);
        }
        return path;
    }

    private static BlockPos pos(JsonElement element) {
        JsonArray xyz = element.getAsJsonArray();
        return new BlockPos(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
    }
}

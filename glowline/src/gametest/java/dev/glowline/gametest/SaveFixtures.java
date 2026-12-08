package dev.glowline.gametest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.strip.CornerStates;
import dev.glowline.strip.JunctionStates;
import dev.glowline.strip.StripBlock;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripColor;
import dev.glowline.strip.StripColors;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.CornerPath;
import dev.glowline.strip.rules.EndKind;
import dev.glowline.strip.rules.JunctionShape;
import dev.glowline.strip.rules.Laid;
import dev.glowline.strip.rules.StripPath;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The save fixtures (docs/plan.md 10): strips as a release saved them, which every later build must load as they were.
 * Each run records this build's strips (every path once, the colors, every kind of end, some under water), each in a
 * cell walled in stone, and over them its corner strips likewise, and over those its junctions, every shape once, as a
 * structure with what each strip is beside it, into the node's build folder;
 * tools/fixtures.mjs freezes a release's into src/test/resources/fixtures/&lt;version&gt;/&lt;node&gt;/. And each run
 * loads every frozen fixture that a Minecraft version no newer than its own saved, through the game's own upgrade of
 * old data, and checks that each strip is as it was saved.
 */
final class SaveFixtures {
    /** Where the frozen fixtures are, and the folder this run records its own in: set by the build. */
    private static final String FROZEN = "glowline.fixtures";
    private static final String RECORDED = "glowline.fixtureRecord";
    /** The names of a fixture's two files, the structure and what each strip in it is. */
    private static final String STRUCTURE = "strips.nbt";
    private static final String STRIPS = "strips.json";
    /** How many strips a row of cells holds, and how far apart cells are, in blocks: a wall of stone between. */
    private static final int ROW = 12;
    private static final int CELL = 2;
    /**
     * How high the cells of strips lie, over them, on a floor of their roof, those of corner strips, and over those the
     * junctions'.
     */
    private static final int STRIPS_STORY = 1;
    private static final int CORNERS_STORY = 3;
    private static final int JUNCTIONS_STORY = 5;
    /** Every how many strips one lies under water. */
    private static final int UNDER_WATER = 5;
    /**
     * The fixture's size, in blocks: every strip path's cell, walled, floored and roofed in stone, over them every
     * corner strip path's, and over those every junction shape's.
     */
    private static final BlockPos SIZE = new BlockPos(ROW * CELL + 1, JUNCTIONS_STORY + 2, ROW * CELL + 1);

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private SaveFixtures() {
    }

    /** Records this build's strips into the node's build folder, for tools/fixtures.mjs to freeze at a release. */
    static void record(GameTestHelper helper) {
        lay(helper);
        JsonArray laid = stripsOn(helper);
        if (laid.toString().contains("\"block\"")) {
            throw new IllegalStateException("the save fixture's strips were not all laid: " + laid);
        }
        CompoundTag saved = GameTestKit.saveStructure(helper, BlockPos.ZERO, SIZE);
        JsonObject strips = new JsonObject();
        strips.addProperty("dataVersion", GameTestKit.dataVersion());
        strips.add("strips", laid);
        Path folder = Path.of(property(RECORDED));
        try {
            Files.createDirectories(folder);
            GameTestKit.writeNbt(saved, folder.resolve(STRUCTURE));
            Files.writeString(folder.resolve(STRIPS), GSON.toJson(strips) + "\n");
        } catch (IOException e) {
            throw new UncheckedIOException("could not record the save fixture in " + folder, e);
        }
    }

    /**
     * Loads every frozen fixture saved by a Minecraft version no newer than this one, and fails naming each that did
     * not load as it was saved; and fails where there is none to load, as when the build names a folder that moved.
     */
    static void loadAll(GameTestHelper helper) {
        List<Path> loadable = frozen().stream()
            .filter(fixture -> read(fixture.resolve(STRIPS)).get("dataVersion").getAsInt() <= GameTestKit.dataVersion())
            .toList();
        if (loadable.isEmpty()) {
            throw new IllegalStateException("no frozen save fixture to load in " + property(FROZEN));
        }
        List<String> wrong = loadable.stream().map(fixture -> loadedOtherwise(helper, fixture))
            .filter(Objects::nonNull).toList();
        if (!wrong.isEmpty()) {
            throw new IllegalStateException("saved strips loaded otherwise:\n" + String.join("\n", wrong));
        }
    }

    /**
     * Loads a frozen fixture on a cleared site, and says how many of its strips loaded otherwise than they were saved,
     * and the first; nothing when all loaded as saved.
     */
    @Nullable
    private static String loadedOtherwise(GameTestHelper helper, Path fixture) {
        JsonObject strips = read(fixture.resolve(STRIPS));
        GlowlineTests.clearSite(helper);
        GameTestKit.placeStructure(helper, GameTestKit.readNbt(fixture.resolve(STRUCTURE)), BlockPos.ZERO);
        JsonArray saved = strips.getAsJsonArray("strips");
        List<String> wrong = differences(helper, saved);
        String name = Path.of(property(FROZEN)).relativize(fixture).toString();
        return wrong.isEmpty() ? null
            : name + ": " + wrong.size() + " of " + saved.size() + " strips, the first " + wrong.get(0);
    }

    /** A strip the fixture lays: the cell it lies in, how it lies, and the color it is laid in. */
    private record Laying(BlockPos cell, BlockState state, StripColor color) {
    }

    /**
     * Every strip the fixture lays: a strip of every path in its cell, its ends of every kind in turn and its water
     * going round them all; over them a corner strip of every corner path likewise; and over those a junction of every
     * shape.
     */
    private static List<Laying> layings() {
        List<Laying> layings = new ArrayList<>();
        EndKind[] kinds = EndKind.values();
        for (int number = 0; number < StripPath.ALL.size(); number++) {
            layings.add(new Laying(cellOf(number, STRIPS_STORY), Strips.block().defaultBlockState()
                .setValue(StripStates.PATH, number).setValue(StripStates.FIRST_END, kinds[number % kinds.length])
                .setValue(StripStates.SECOND_END, kinds[number / kinds.length % kinds.length])
                .setValue(StripStates.WATERLOGGED, number % UNDER_WATER == 0), colorOf(number)));
        }
        EndKind[] cornerKinds = {EndKind.PLAIN, EndKind.CUT};
        for (int number = 0; number < CornerPath.ALL.size(); number++) {
            layings.add(new Laying(cellOf(number, CORNERS_STORY), Strips.cornerBlock().defaultBlockState()
                .setValue(CornerStates.PATH, number)
                .setValue(CornerStates.FIRST_END, cornerKinds[number % cornerKinds.length])
                .setValue(CornerStates.SECOND_END, cornerKinds[number / cornerKinds.length % cornerKinds.length])
                .setValue(StripStates.WATERLOGGED, number % UNDER_WATER == 0), colorOf(number)));
        }
        for (int number = 0; number < JunctionShape.ALL.size(); number++) {
            layings.add(new Laying(cellOf(number, JUNCTIONS_STORY), Strips.junctionBlock().defaultBlockState()
                .setValue(JunctionStates.SHAPE, number).setValue(StripStates.WATERLOGGED, number % UNDER_WATER == 0),
                colorOf(number)));
        }
        return layings;
    }

    /** The color the strip of a path numbered so is laid in: each color in turn. */
    private static StripColor colorOf(int number) {
        return StripColors.ALL.get(number % StripColors.ALL.size());
    }

    /** Lays the fixture's strips, one in each cell, every cell walled in stone. */
    private static void lay(GameTestHelper helper) {
        BlockPos.betweenClosed(BlockPos.ZERO, SIZE.offset(-1, -1, -1))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        for (Laying laying : layings()) {
            helper.setBlock(laying.cell(), laying.state());
            if (helper.getLevel().getBlockEntity(helper.absolutePos(laying.cell())) instanceof StripBlockEntity strip) {
                strip.setColor(laying.color());
            }
        }
    }

    /** The cell of the strip with a path, on a story: row by row, a wall of stone between each. */
    private static BlockPos cellOf(int number, int story) {
        return new BlockPos(1 + CELL * (number % ROW), story, 1 + CELL * (number / ROW));
    }

    /** What each strip on the site is, as the fixture's strips.json records it. */
    private static JsonArray stripsOn(GameTestHelper helper) {
        JsonArray strips = new JsonArray();
        layings().forEach(laying -> strips.add(describe(helper, laying.cell())));
        return strips;
    }

    /**
     * A strip of any kind in a block of the site as strips.json records it, its path by its ends, which tell a corner
     * strip's from a strip's, and a junction's by its three or four; or what lies there instead.
     */
    private static JsonObject describe(GameTestHelper helper, BlockPos at) {
        JsonObject strip = new JsonObject();
        strip.addProperty("at", at.getX() + " " + at.getY() + " " + at.getZ());
        BlockState state = helper.getBlockState(at);
        if (!(state.getBlock() instanceof StripBlock block)) {
            strip.addProperty("block", state.toString());
            return strip;
        }
        Laid laid = block.laid(state);
        strip.addProperty("path", String.join(" ", laid.ends().stream().map(Object::toString).toList()));
        strip.addProperty("first_end", laid.at(laid.ends().get(0)).getSerializedName());
        strip.addProperty("second_end", laid.at(laid.ends().get(1)).getSerializedName());
        strip.addProperty("waterlogged", state.getValue(StripStates.WATERLOGGED));
        // Under the key the fixtures were frozen with, the British spelling strips are saved in too.
        strip.addProperty("colour",
            StripBlockEntity.colorOf(helper.getLevel().getBlockEntity(helper.absolutePos(at))).name());
        return strip;
    }

    /** Each strip of a fixture that did not load as strips.json says it was saved: what it was, and what it is. */
    private static List<String> differences(GameTestHelper helper, JsonArray saved) {
        List<String> wrong = new ArrayList<>();
        for (JsonElement entry : saved) {
            JsonObject was = entry.getAsJsonObject();
            String[] at = was.get("at").getAsString().split(" ");
            JsonObject now = describe(helper, new BlockPos(Integer.parseInt(at[0]), Integer.parseInt(at[1]),
                Integer.parseInt(at[2])));
            if (!now.equals(was)) {
                wrong.add(was + " loaded as " + now);
            }
        }
        return wrong;
    }

    /** Every frozen fixture: a folder of a release's, for a node, holding the two files. */
    private static List<Path> frozen() {
        Path root = Path.of(property(FROZEN));
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        try (Stream<Path> found = Files.walk(root)) {
            return found.filter(folder -> Files.isRegularFile(folder.resolve(STRIPS))).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException("could not list the save fixtures in " + root, e);
        }
    }

    private static JsonObject read(Path file) {
        try {
            return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException("could not read " + file, e);
        }
    }

    private static String property(String name) {
        String value = System.getProperty(name);
        if (value == null) {
            throw new IllegalStateException("the build sets no " + name + " for the GameTests");
        }
        return value;
    }
}

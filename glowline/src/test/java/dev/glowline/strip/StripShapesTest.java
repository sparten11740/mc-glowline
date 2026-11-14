package dev.glowline.strip;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.strip.rules.StripPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

/**
 * The strip is outlined where it is drawn: each path's blockstate draws the bars its outline is made of, and each bar
 * model tools/resources/strip.mjs writes spans the same box as the outline StripShapes gives that bar, so aiming at a
 * strip finds it where it is seen.
 */
class StripShapesTest {
    /** The pixels in a block's width, as models count them. */
    private static final double PIXELS = 16;

    @Test
    void barsAreOutlinedWhereTheyAreDrawn() throws IOException {
        Path generated = Path.of(System.getProperty("glowline.generated"));
        Path models = generated.resolve("1.21.1/assets/glowline/models/block");
        List<String> apart = new ArrayList<>();
        for (Direction[] bar : bars()) {
            String name = "led_strip_bar_" + bar[0].getSerializedName() + "_" + bar[1].getSerializedName();
            AABB drawn = drawnBox(models.resolve(name + ".json"));
            AABB outlined = StripShapes.arm(bar[0], bar[1]).bounds();
            if (!drawn.equals(outlined)) {
                apart.add(name + ": drawn " + drawn + ", outlined " + outlined);
            }
        }
        assertTrue(apart.isEmpty(), "Bars drawn apart from their outline:\n" + String.join("\n", apart));
    }

    @Test
    void everyPathDrawsTheBarsItIsOutlinedBy() throws IOException {
        Path generated = Path.of(System.getProperty("glowline.generated"));
        Path blockstate = generated.resolve("1.21.1/assets/glowline/blockstates/led_strip.json");
        Map<String, Set<String>> drawn = barsDrawn(blockstate);
        List<String> apart = new ArrayList<>();
        for (StripPath path : StripPath.ALL) {
            Set<String> outlined = path.arms().stream().map(arm -> barModel(arm.face(), arm.edge()))
                .collect(Collectors.toSet());
            Set<String> bars = drawn.getOrDefault(String.valueOf(path.number()), Set.of());
            if (!bars.equals(outlined)) {
                apart.add(path + ": drawn " + bars + ", outlined " + outlined);
            }
        }
        assertTrue(apart.isEmpty(), "Paths drawn with other bars than their outline:\n" + String.join("\n", apart));
    }

    /** The bar models the blockstate draws for each path, by its number: those it draws whatever the path's ends. */
    private static Map<String, Set<String>> barsDrawn(Path blockstate) throws IOException {
        Map<String, Set<String>> drawn = new HashMap<>();
        JsonObject json = JsonParser.parseString(Files.readString(blockstate)).getAsJsonObject();
        for (JsonElement part : json.getAsJsonArray("multipart")) {
            JsonObject when = part.getAsJsonObject().getAsJsonObject("when");
            String model = part.getAsJsonObject().getAsJsonObject("apply").get("model").getAsString();
            if (when.size() == 1 && model.contains("_bar_")) {
                drawn.computeIfAbsent(when.get("path").getAsString(), number -> new HashSet<>()).add(model);
            }
        }
        return drawn;
    }

    /** The name of the model drawing a bar, as the blockstate names it. */
    private static String barModel(Direction face, Direction edge) {
        return "glowline:block/led_strip_bar_" + face.getSerializedName() + "_" + edge.getSerializedName();
    }

    /** Every bar: the face it lies on and the edge it runs to, each of a face's four edges. */
    private static List<Direction[]> bars() {
        List<Direction[]> bars = new ArrayList<>();
        for (Direction face : Direction.values()) {
            Direction.stream().filter(edge -> edge.getAxis() != face.getAxis())
                .forEach(edge -> bars.add(new Direction[] {face, edge}));
        }
        return bars;
    }

    /** The box a model's one element spans, in blocks. */
    private static AABB drawnBox(Path model) throws IOException {
        JsonObject json = JsonParser.parseString(Files.readString(model)).getAsJsonObject();
        JsonObject element = json.getAsJsonArray("elements").get(0).getAsJsonObject();
        JsonArray from = element.getAsJsonArray("from");
        JsonArray to = element.getAsJsonArray("to");
        return new AABB(at(from, 0), at(from, 1), at(from, 2), at(to, 0), at(to, 1), at(to, 2));
    }

    private static double at(JsonArray corner, int axis) {
        return corner.get(axis).getAsDouble() / PIXELS;
    }
}

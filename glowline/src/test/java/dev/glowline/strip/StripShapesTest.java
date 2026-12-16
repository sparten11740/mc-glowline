package dev.glowline.strip;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.strip.rules.EndKind;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

/**
 * The strip is outlined where it is drawn: the model tools/resources/strip.mjs writes for each path, plain at both
 * ends, is the boxes StripShapes outlines the path's bars by, no more and no fewer, so aiming at a strip finds it where
 * it is seen; and round at either end, those and the bits StripShapes has fill the corners there, so a panel's light
 * covers all of a strip that goes on round the outside of a block.
 */
class StripShapesTest {
    /** The pixels in a block's width, as models count them. */
    private static final double PIXELS = 16;

    @Test
    void everyPathIsDrawnWhereItIsOutlined() throws IOException {
        assertDrawnAsShaped(EndKind.PLAIN, EndKind.PLAIN);
    }

    @Test
    void everyCornerAStripGoesOnRoundIsDrawnWhereItIsLit() throws IOException {
        assertDrawnAsShaped(EndKind.ROUND, EndKind.PLAIN);
        assertDrawnAsShaped(EndKind.PLAIN, EndKind.ROUND);
        assertDrawnAsShaped(EndKind.ROUND, EndKind.ROUND);
    }

    /** Every path's model with such ends is its bars' boxes and those of the bits filling corners at its round ends. */
    private static void assertDrawnAsShaped(EndKind first, EndKind second) throws IOException {
        Path assets = Path.of(System.getProperty("glowline.generated")).resolve("1.21.1/assets/glowline");
        JsonObject variants = read(assets.resolve("blockstates/led_strip.json")).getAsJsonObject("variants");
        String ends = ",first_end=" + first.getSerializedName() + ",second_end=" + second.getSerializedName();
        List<String> apart = new ArrayList<>();
        for (StripPath path : StripPath.ALL) {
            String model = variants.getAsJsonObject("path=" + path.number() + ends).get("model").getAsString();
            Set<AABB> drawn = drawnBoxes(assets.resolve("models/" + model.substring(model.indexOf(':') + 1) + ".json"));
            Set<AABB> shaped = shapedBoxes(new Strip(path, first, second));
            if (!drawn.equals(shaped)) {
                apart.add(path + ends + ": drawn " + drawn + ", shaped " + shaped);
            }
        }
        assertTrue(apart.isEmpty(), "Strips drawn apart from their shape:\n" + String.join("\n", apart));
    }

    /** The boxes of a strip's bars and of the bits it fills corners with, in blocks. */
    private static Set<AABB> shapedBoxes(Strip strip) {
        Stream<AABB> bars = strip.path().arms().stream().map(arm -> StripShapes.arm(arm.face(), arm.edge()).bounds());
        return Stream.concat(bars, StripShapes.corners(strip).stream()).collect(Collectors.toSet());
    }

    /** The boxes a model's elements span, in blocks. */
    private static Set<AABB> drawnBoxes(Path model) throws IOException {
        Set<AABB> boxes = new HashSet<>();
        for (JsonElement element : read(model).getAsJsonArray("elements")) {
            JsonArray from = element.getAsJsonObject().getAsJsonArray("from");
            JsonArray to = element.getAsJsonObject().getAsJsonArray("to");
            boxes.add(new AABB(at(from, 0), at(from, 1), at(from, 2), at(to, 0), at(to, 1), at(to, 2)));
        }
        return boxes;
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    private static double at(JsonArray corner, int axis) {
        return corner.get(axis).getAsDouble() / PIXELS;
    }
}

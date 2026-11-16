package dev.glowline.strip;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.strip.rules.CornerPath;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

/**
 * The corner strip is outlined where it is drawn: the model tools/resources/strip.mjs writes for each corner path,
 * plain at both ends, is the boxes CornerShapes outlines the path's bars by, no more and no fewer, so aiming at a
 * corner strip finds it where it is seen; and the bars a panel lights it by are those boxes too.
 */
class CornerShapesTest {
    /** The pixels in a block's width, as models count them. */
    private static final double PIXELS = 16;

    @Test
    void everyPathIsDrawnWhereItIsOutlined() throws IOException {
        Path assets = Path.of(System.getProperty("glowline.generated")).resolve("1.21.1/assets/glowline");
        JsonObject variants = read(assets.resolve("blockstates/corner_led_strip.json")).getAsJsonObject("variants");
        List<String> apart = new ArrayList<>();
        for (CornerPath path : CornerPath.ALL) {
            String model = variants.getAsJsonObject("path=" + path.number() + ",first_end=plain,second_end=plain")
                .get("model").getAsString();
            Set<AABB> drawn = drawnBoxes(assets.resolve("models/" + model.substring(model.indexOf(':') + 1) + ".json"));
            Set<AABB> outlined = path.arms().stream().map(CornerShapes::box).collect(Collectors.toSet());
            Set<AABB> lit = CornerShapes.bars(path).stream().map(StripLights.Bar::box).collect(Collectors.toSet());
            if (!drawn.equals(outlined) || !lit.equals(outlined)) {
                apart.add(path + ": drawn " + drawn + ", outlined " + outlined + ", lit " + lit);
            }
        }
        assertTrue(apart.isEmpty(), "Corner paths drawn apart from their outline:\n" + String.join("\n", apart));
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

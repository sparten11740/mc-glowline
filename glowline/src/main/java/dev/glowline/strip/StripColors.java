package dev.glowline.strip;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/**
 * The strip's colors, read once from the mod's own glowline/strip_colors.json, the same table
 * tools/resources/strip.mjs draws their items and names from: the undyed warm white first, then one for each dye. A
 * color added there is a new item and a new color with nothing else changed.
 */
public final class StripColors {
    /** Where the table is, in the mod's resources. */
    private static final String TABLE = "/glowline/strip_colors.json";
    /** Every color, the undyed warm white first. */
    public static final List<StripColor> ALL = read();
    /** The undyed warm white a strip glows in when nothing else says otherwise. */
    public static final StripColor WARM_WHITE = ALL.get(0);

    private StripColors() {
    }

    /** The color by its name, as saved; warm white for a name it does not know, so an old or odd save still loads. */
    public static StripColor named(@Nullable String name) {
        return ALL.stream().filter(color -> color.name().equals(name)).findFirst().orElse(WARM_WHITE);
    }

    private static List<StripColor> read() {
        try (InputStream table = StripColors.class.getResourceAsStream(TABLE)) {
            if (table == null) {
                throw new IllegalStateException("The mod's resources have no " + TABLE);
            }
            List<StripColor> colors = new ArrayList<>();
            InputStreamReader reader = new InputStreamReader(table, StandardCharsets.UTF_8);
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (JsonElement entry : json.getAsJsonArray("colors")) {
                JsonObject color = entry.getAsJsonObject();
                colors.add(new StripColor(color.get("name").getAsString(), color.get("item").getAsString(),
                    Integer.parseInt(color.get("rgb").getAsString(), 16)));
            }
            return List.copyOf(colors);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + TABLE, e);
        }
    }
}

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
 * The strip's colours, read once from the mod's own glowline/strip_colours.json, the same table
 * tools/resources/strip.mjs draws their items and names from: the undyed warm white first, then one for each dye. A
 * colour added there is a new item and a new colour with nothing else changed.
 */
public final class StripColours {
    /** Where the table is, in the mod's resources. */
    private static final String TABLE = "/glowline/strip_colours.json";
    /** Every colour, the undyed warm white first. */
    public static final List<StripColour> ALL = read();
    /** The undyed warm white a strip glows in when nothing else says otherwise. */
    public static final StripColour WARM_WHITE = ALL.get(0);

    private StripColours() {
    }

    /** The colour by its name, as saved; warm white for a name it does not know, so an old or odd save still loads. */
    public static StripColour named(@Nullable String name) {
        return ALL.stream().filter(colour -> colour.name().equals(name)).findFirst().orElse(WARM_WHITE);
    }

    private static List<StripColour> read() {
        try (InputStream table = StripColours.class.getResourceAsStream(TABLE)) {
            if (table == null) {
                throw new IllegalStateException("The mod's resources have no " + TABLE);
            }
            List<StripColour> colours = new ArrayList<>();
            InputStreamReader reader = new InputStreamReader(table, StandardCharsets.UTF_8);
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            for (JsonElement entry : json.getAsJsonArray("colours")) {
                JsonObject colour = entry.getAsJsonObject();
                colours.add(new StripColour(colour.get("name").getAsString(), colour.get("item").getAsString(),
                    Integer.parseInt(colour.get("rgb").getAsString(), 16)));
            }
            return List.copyOf(colours);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + TABLE, e);
        }
    }
}

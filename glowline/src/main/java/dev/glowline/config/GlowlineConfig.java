package dev.glowline.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.Glowline;
import dev.glowline.strip.rules.Glow;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.function.Function;

/**
 * Glowline's settings for a server, the same on every loader: a small JSON file, config/glowline.json, written with
 * its defaults the first time the game starts, and read once as it starts, so a change takes a restart. Each setting
 * read back falls back to its default when missing or out of range, so an older or hand-edited file still loads.
 *
 * @param runLength     the most strips a controller lights in one run (docs/plan.md 4.1)
 * @param brightestGlow the brightest a controller may make its runs glow, for servers that want dimmer worlds
 * @param calmWorld     whether every player sees runs move in their calm forms, as a parent might set for a child
 */
public record GlowlineConfig(int runLength, Glow brightestGlow, boolean calmWorld) {
    /** The settings when the file says nothing. */
    public static final GlowlineConfig DEFAULTS = new GlowlineConfig(256, Glow.FULL, false);
    /** The fewest and the most strips a run may be set to light. */
    private static final int SHORTEST_RUN = 1;
    private static final int LONGEST_RUN = 4096;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static GlowlineConfig current = DEFAULTS;
    /** The folder the game keeps its mods' settings in, as found when the game started. */
    private static Path folder = Path.of("config");

    /** The settings read as the game started. */
    public static GlowlineConfig get() {
        return current;
    }

    /** The folder the game keeps its mods' settings in, where a client's own settings sit too. */
    public static Path folder() {
        return folder;
    }

    /** Reads the settings from the config folder given, writing the file with its defaults where there is none. */
    public static void load(Path settings) {
        folder = settings;
        Path file = folder.resolve("glowline.json");
        try {
            if (!Files.exists(file)) {
                Files.createDirectories(folder);
                Files.writeString(file, GSON.toJson(json(DEFAULTS)) + "\n");
            }
            current = read(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
        } catch (IOException | RuntimeException e) {
            Glowline.LOG.warn("Glowline could not read {}, so it plays by its defaults", file, e);
            current = DEFAULTS;
        }
    }

    /** Settings from the file's JSON, each falling back to its default on its own. */
    static GlowlineConfig read(JsonObject json) {
        int runLength = setting(json, "runLength", JsonElement::getAsInt, DEFAULTS.runLength());
        Glow glow = setting(json, "brightestGlow", element -> glowNamed(element.getAsString()),
            DEFAULTS.brightestGlow());
        boolean calm = setting(json, "calmWorld", JsonElement::getAsBoolean, DEFAULTS.calmWorld());
        return new GlowlineConfig(Math.max(SHORTEST_RUN, Math.min(LONGEST_RUN, runLength)), glow, calm);
    }

    /**
     * One setting from the file's JSON, read so; its default where it is missing or cannot be read, saying which, so a
     * slip in one setting leaves the others as written.
     */
    private static <T> T setting(JsonObject json, String key, Function<JsonElement, T> read, T otherwise) {
        if (!json.has(key)) {
            return otherwise;
        }
        try {
            return read.apply(json.get(key));
        } catch (RuntimeException notUnderstood) {
            Glowline.LOG.warn("Glowline could not read {} in glowline.json, so takes its default, {}", key, otherwise);
            return otherwise;
        }
    }

    /** A glow by its name, or the brightest allowed by default where none is so named. */
    private static Glow glowNamed(String name) {
        return Arrays.stream(Glow.values()).filter(each -> each.getSerializedName().equals(name)).findFirst()
            .orElse(DEFAULTS.brightestGlow());
    }

    private static JsonObject json(GlowlineConfig config) {
        JsonObject json = new JsonObject();
        json.addProperty("runLength", config.runLength());
        json.addProperty("brightestGlow", config.brightestGlow().getSerializedName());
        json.addProperty("calmWorld", config.calmWorld());
        return json;
    }
}

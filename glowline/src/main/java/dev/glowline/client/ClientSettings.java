package dev.glowline.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.Glowline;
import dev.glowline.config.GlowlineConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * A player's own Glowline settings, in config/glowline-client.json beside the server's: read the first time one is
 * asked for, each written in with its default where the file lacks it, so a player finds every setting there to change;
 * and written back whole when a command changes one, keeping the others. A file that cannot be read gives every
 * setting its default and is left as it is until a command changes one.
 */
final class ClientSettings {
    private static final String FILE = "glowline-client.json";

    private static JsonObject settings;
    private static boolean readable;

    private ClientSettings() {
    }

    /**
     * A setting by its name in the file, written in with its default where the file has none yet; its default too where
     * the file holds something other than a word or a number there.
     */
    static String text(String name, String fallback) {
        JsonObject all = all();
        if (!all.has(name)) {
            all.addProperty(name, fallback);
            if (readable) {
                write();
            }
        }
        JsonElement value = all.get(name);
        return value.isJsonPrimitive() ? value.getAsString() : fallback;
    }

    /** Changes a setting and writes the file. */
    static void set(String name, String value) {
        all().addProperty(name, value);
        readable = true;
        write();
    }

    /** Every setting, read from the file the first time they are asked for. */
    private static JsonObject all() {
        if (settings == null) {
            settings = read(file());
        }
        return settings;
    }

    private static JsonObject read(Path file) {
        try {
            readable = true;
            return Files.exists(file) ? JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                : new JsonObject();
        } catch (IOException | RuntimeException e) {
            Glowline.LOG.warn("Glowline could not read {}, so its settings are their defaults", file, e);
            readable = false;
            return new JsonObject();
        }
    }

    private static void write() {
        Path file = file();
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(settings) + "\n");
        } catch (IOException e) {
            Glowline.LOG.warn("Glowline could not write {}", file, e);
        }
    }

    private static Path file() {
        return GlowlineConfig.folder().resolve(FILE);
    }
}

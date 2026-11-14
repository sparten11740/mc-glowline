package dev.glowline.client;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.glowline.Glowline;
import dev.glowline.config.GlowlineConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/**
 * Calm lights, a player's own setting (docs/plan.md 4.5): auto, on or off, in config/glowline-client.json, written with
 * auto the first time it is read. On, every run moves in its mode's calm form and a controller's mode tiles stand
 * still; auto follows the game's own accessibility setting to hide lightning flashes, so a player who asked the game
 * for calm has it here too. A server's calm world turns it on for everyone, whatever this says.
 */
public final class CalmLights {
    /** The setting's three choices, by the names the file holds. */
    private enum Choice {
        AUTO,
        ON,
        OFF
    }

    private static Choice choice;

    private CalmLights() {
    }

    /** Whether this player sees runs move calmly, by their own setting. */
    public static boolean on() {
        Choice now = choice();
        if (now == Choice.AUTO) {
            return Minecraft.getInstance().options.hideLightningFlash().get();
        }
        return now == Choice.ON;
    }

    /** The choice in the file, read the first time it is asked for. */
    private static Choice choice() {
        if (choice == null) {
            choice = read(GlowlineConfig.folder().resolve("glowline-client.json"));
        }
        return choice;
    }

    private static Choice read(Path file) {
        try {
            if (!Files.exists(file)) {
                JsonObject json = new JsonObject();
                json.addProperty("calmLights", "auto");
                Files.createDirectories(file.getParent());
                Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(json) + "\n");
            }
            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            String named = json.has("calmLights") ? json.get("calmLights").getAsString() : "auto";
            return Choice.valueOf(named.toUpperCase(Locale.ROOT));
        } catch (IOException | RuntimeException e) {
            Glowline.LOG.warn("Glowline could not read {}, so calm lights follow the game's own setting", file, e);
            return Choice.AUTO;
        }
    }
}

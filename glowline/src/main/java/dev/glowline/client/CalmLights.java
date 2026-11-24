package dev.glowline.client;

import dev.glowline.Glowline;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/**
 * Calm lights, a player's own setting (docs/plan.md 4.5): auto, on or off, in config/glowline-client.json
 * ({@link ClientSettings}), written with auto the first time it is read. On, every run moves in its mode's calm form
 * and a controller's mode tiles stand still; auto follows the game's own accessibility setting to hide lightning
 * flashes, so a player who asked the game for calm has it here too. A server's calm world turns it on for everyone,
 * whatever this says.
 */
public final class CalmLights {
    /** The setting's three choices, by the names the file holds. */
    private enum Choice {
        AUTO,
        ON,
        OFF
    }

    /** The setting's name in the player's settings file ({@link ClientSettings}). */
    private static final String SETTING = "calmLights";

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

    /** The choice in the file, read the first time it is asked for, auto where it names none Glowline knows. */
    private static Choice choice() {
        if (choice == null) {
            choice = read(ClientSettings.text(SETTING, Choice.AUTO.name().toLowerCase(Locale.ROOT)));
        }
        return choice;
    }

    private static Choice read(String named) {
        try {
            return Choice.valueOf(named.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            Glowline.LOG.warn("Glowline knows no calm lights setting {}, so calm lights follow the game's own", named);
            return Choice.AUTO;
        }
    }
}

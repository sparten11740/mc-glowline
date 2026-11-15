package dev.glowline.controller;

import dev.glowline.Glowline;
import dev.glowline.Platform;
import dev.glowline.config.GlowlineConfig;
import java.util.Optional;

/**
 * The server's power switch (docs/plan.md 8, Energy): whether its controllers take energy for the strips they light,
 * found once as the game starts from config/glowline.json's {@code power}: on or off whatever is installed, or auto, by
 * default, on where energy is to be had, as an energy mod's being installed says ({@link Platform#energyMod}). Where
 * it is off, nothing about a controller changes. The GameTests require power for themselves, without the file.
 */
public final class PowerSwitch {
    private static boolean required;

    private PowerSwitch() {
    }

    /** Finds out whether controllers take power here, and logs why or why not. */
    static void resolve(Platform platform) {
        GlowlineConfig config = GlowlineConfig.get();
        Optional<String> energyMod = platform.energyMod(config.powerMods());
        required = config.power().required(energyMod.isPresent());
        String why = config.power() == GlowlineConfig.Power.AUTO
            ? energyMod.map(mod -> "as " + mod + " is installed").orElse("as no energy mod is installed")
            : "as glowline.json says";
        Glowline.LOG.info("Glowline's LED panels {} for their strips' light, {} (power is {})",
            required ? "take energy" : "need no energy", why, config.power().saved());
    }

    /** Whether controllers take energy for the strips they light. */
    public static boolean required() {
        return required;
    }

    /** How much energy each strip a controller lights costs it a second. */
    static int perStrip() {
        return GlowlineConfig.get().powerPerStrip();
    }

    /** Has controllers take energy or not from now on, as a GameTest of power does without the server's file. */
    public static void requireForTests(boolean taken) {
        required = taken;
    }
}

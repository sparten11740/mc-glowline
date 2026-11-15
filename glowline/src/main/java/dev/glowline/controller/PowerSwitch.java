package dev.glowline.controller;

import dev.glowline.Glowline;
import dev.glowline.Platform;
import dev.glowline.config.GlowlineConfig;
import java.util.Optional;

/**
 * The server's power switch (docs/plan.md 8, Energy): whether its controllers take energy for the strips they light,
 * found once as the game starts: only where config/glowline.json turns {@code power} on, off by default, and an energy
 * mod is installed to give it ({@link Platform#energyMod}), so turning it on where nothing makes energy leaves the
 * panels free. Where it is off, nothing about a controller changes. The GameTests require power for themselves,
 * without the file.
 */
public final class PowerSwitch {
    private static boolean required;

    private PowerSwitch() {
    }

    /** Finds out whether controllers take power here, and logs why or why not. */
    static void resolve(Platform platform) {
        GlowlineConfig config = GlowlineConfig.get();
        Optional<String> energyMod = platform.energyMod(config.powerMods());
        required = config.powerRequired(energyMod.isPresent());
        String why = !config.power() ? "as glowline.json leaves power off"
            : energyMod.map(mod -> "as glowline.json turns power on and " + mod + " is installed")
                .orElse("though glowline.json turns power on, as no energy mod is installed");
        Glowline.LOG.info("Glowline's LED panels {} for their strips' light, {}", required ? "take energy"
            : "need no energy", why);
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

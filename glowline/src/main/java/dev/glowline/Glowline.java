package dev.glowline;

import dev.glowline.compat.Compat;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.Controllers;
import dev.glowline.reel.Reels;
import dev.glowline.strip.Strips;
import java.util.List;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Glowline, LED strips that lie on any face, join up like train track and glow in colours and moving patterns (see
 * docs/plan.md). The shared half of the mod: each loader's entry point (in {@code dev.glowline.platform}) starts it
 * once the game loads it, on the client and on a dedicated server alike, and each feature registers what it brings.
 */
public final class Glowline {
    /** The mod's id: its namespace for blocks, items and assets. */
    public static final String MOD_ID = "glowline";
    /** Where the mod logs, under its own name. */
    public static final Logger LOG = LoggerFactory.getLogger("Glowline");
    /** Every feature, each registering its blocks and items through the loader's platform. */
    private static final List<Consumer<Platform>> FEATURES = List.of(Strips::register, Controllers::register,
        Reels::register);

    private Glowline() {
    }

    /**
     * Starts the mod on the loader whose platform is given. Its log line is what the play tests and the production boot
     * checks look for, to know the mod loaded.
     */
    public static void init(Platform platform) {
        GlowlineConfig.load(platform.configDir());
        FEATURES.forEach(feature -> feature.accept(platform));
        Compat.init(platform);
        LOG.info("Glowline loaded on {}", platform.name());
    }
}

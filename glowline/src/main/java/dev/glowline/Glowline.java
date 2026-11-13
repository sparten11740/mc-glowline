package dev.glowline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Glowline, LED strips that lie on any face, join up like train track and glow in colours and moving patterns (see
 * docs/plan.md). The shared half of the mod: each loader's entry point (in {@code dev.glowline.platform}) starts it
 * once the game loads it, on the client and on a dedicated server alike.
 */
public final class Glowline {
    /** The mod's id: its namespace for blocks, items and assets. */
    public static final String MOD_ID = "glowline";
    /** Where the mod logs, under its own name. */
    public static final Logger LOG = LoggerFactory.getLogger("Glowline");

    private Glowline() {
    }

    /**
     * Starts the mod, as the loader named loads it. Its log line is what the production boot checks look for, to know
     * the built jar loaded.
     */
    public static void init(String loader) {
        LOG.info("Glowline loaded on {}", loader);
    }
}

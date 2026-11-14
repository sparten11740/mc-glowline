package dev.glowline.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import dev.glowline.strip.rules.Glow;
import org.junit.jupiter.api.Test;

/** The server's settings read from config/glowline.json, each on its own, as a parent or an admin may edit it. */
class GlowlineConfigTest {
    /** Settings written as the file was first written read back as they are. */
    @Test
    void readsWhatItWrites() {
        assertEquals(new GlowlineConfig(64, Glow.MID, true),
            read("{\"runLength\": 64, \"brightestGlow\": \"mid\", \"calmWorld\": true}"));
    }

    /** A setting that cannot be read falls back to its default alone: the calm world a parent set stays calm. */
    @Test
    void aSlipInOneSettingLeavesTheOthers() {
        assertEquals(new GlowlineConfig(GlowlineConfig.DEFAULTS.runLength(), Glow.FULL, true),
            read("{\"runLength\": \"lots\", \"brightestGlow\": [1], \"calmWorld\": true}"));
        assertEquals(new GlowlineConfig(32, Glow.FULL, false), read("{\"runLength\": 32, \"calmWorld\": null}"));
    }

    /** A run length out of range is brought within it. */
    @Test
    void runLengthStaysInRange() {
        assertEquals(1, read("{\"runLength\": -5}").runLength());
        assertEquals(4096, read("{\"runLength\": 100000}").runLength());
    }

    private static GlowlineConfig read(String json) {
        return GlowlineConfig.read(JsonParser.parseString(json).getAsJsonObject());
    }
}

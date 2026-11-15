package dev.glowline.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.glowline.config.GlowlineConfig.Power;
import dev.glowline.strip.rules.Glow;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The server's settings read from config/glowline.json, each on its own, as a parent or an admin may edit it. */
class GlowlineConfigTest {
    /** Settings written as the file was first written read back as they are. */
    @Test
    void readsWhatItWrites() {
        assertEquals(new GlowlineConfig(64, Glow.MID, true, Power.OFF, 7, List.of("powah")),
            read("{\"runLength\": 64, \"brightestGlow\": \"mid\", \"calmWorld\": true, \"power\": \"off\","
                + " \"powerPerStrip\": 7, \"powerMods\": [\"powah\"]}"));
    }

    /** A setting that cannot be read falls back to its default alone: the calm world a parent set stays calm. */
    @Test
    void aSlipInOneSettingLeavesTheOthers() {
        GlowlineConfig defaults = GlowlineConfig.DEFAULTS;
        GlowlineConfig slipped = read("{\"runLength\": \"lots\", \"brightestGlow\": [1], \"calmWorld\": true,"
            + " \"powerPerStrip\": \"cheap\", \"powerMods\": \"mekanism\"}");
        assertEquals(new GlowlineConfig(defaults.runLength(), Glow.FULL, true, Power.AUTO, defaults.powerPerStrip(),
            defaults.powerMods()), slipped);
        assertEquals(32, read("{\"runLength\": 32, \"calmWorld\": null}").runLength());
        assertFalse(read("{\"runLength\": 32, \"calmWorld\": null}").calmWorld());
    }

    /** A file written before power came, or naming a power setting there is none of, takes power as auto. */
    @Test
    void powerIsAutoUnlessSaidOtherwise() {
        assertEquals(Power.AUTO, read("{\"runLength\": 64}").power());
        assertEquals(Power.AUTO, read("{\"power\": \"sometimes\"}").power());
        assertEquals(Power.ON, read("{\"power\": \"on\"}").power());
        assertEquals(GlowlineConfig.DEFAULTS.powerMods(), read("{}").powerMods());
    }

    /** Auto takes power only where an energy mod is installed; on and off whatever is. */
    @Test
    void autoFollowsWhatIsInstalled() {
        assertTrue(Power.AUTO.required(true));
        assertFalse(Power.AUTO.required(false));
        assertTrue(Power.ON.required(false));
        assertFalse(Power.OFF.required(true));
    }

    /** The default energy mods name none of those the development runs load, so power is off in the GameTests. */
    @Test
    void energyModsLeaveTheDevelopmentRunsUnpowered() {
        for (String developmentMod : List.of("create", "computercraft", "jade", "sable", "luminel")) {
            assertFalse(GlowlineConfig.DEFAULTS.powerMods().contains(developmentMod), developmentMod);
        }
    }

    /** A run length out of range is brought within it, and so is a strip's cost. */
    @Test
    void numbersStayInRange() {
        assertEquals(1, read("{\"runLength\": -5}").runLength());
        assertEquals(4096, read("{\"runLength\": 100000}").runLength());
        assertEquals(0, read("{\"powerPerStrip\": -3}").powerPerStrip());
        assertEquals(100_000, read("{\"powerPerStrip\": 2000000000}").powerPerStrip());
    }

    private static GlowlineConfig read(String json) {
        return GlowlineConfig.read(JsonParser.parseString(json).getAsJsonObject());
    }
}

package dev.glowline.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.glowline.strip.rules.Glow;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The server's settings read from config/glowline.json, each on its own, as a parent or an admin may edit it. */
class GlowlineConfigTest {
    /** Settings written as the file was first written read back as they are. */
    @Test
    void readsWhatItWrites() {
        assertEquals(new GlowlineConfig(64, Glow.MID, true, true, 7, List.of("powah")),
            read("{\"runLength\": 64, \"brightestGlow\": \"mid\", \"calmWorld\": true, \"power\": true,"
                + " \"powerPerStrip\": 7, \"powerMods\": [\"powah\"]}"));
    }

    /** A setting that cannot be read falls back to its default alone: the calm world a parent set stays calm. */
    @Test
    void aSlipInOneSettingLeavesTheOthers() {
        GlowlineConfig defaults = GlowlineConfig.DEFAULTS;
        GlowlineConfig slipped = read("{\"runLength\": \"lots\", \"brightestGlow\": [1], \"calmWorld\": true,"
            + " \"powerPerStrip\": \"cheap\", \"powerMods\": \"mekanism\"}");
        assertEquals(new GlowlineConfig(defaults.runLength(), Glow.FULL, true, false, defaults.powerPerStrip(),
            defaults.powerMods()), slipped);
        assertEquals(32, read("{\"runLength\": 32, \"calmWorld\": null}").runLength());
        assertFalse(read("{\"runLength\": 32, \"calmWorld\": null}").calmWorld());
    }

    /**
     * Power is off unless the file turns it on: a file written before power came, or one of the first builds with
     * power, which wrote "auto", "on" or "off", leaves it off.
     */
    @Test
    void powerIsOffUnlessTurnedOn() {
        assertFalse(read("{\"runLength\": 64}").power());
        assertFalse(read("{\"power\": \"auto\"}").power());
        assertFalse(read("{\"power\": \"on\"}").power());
        assertTrue(read("{\"power\": true}").power());
        assertEquals(GlowlineConfig.DEFAULTS.powerMods(), read("{}").powerMods());
    }

    /** Controllers take energy only where the file turns power on and an energy mod is installed to give it. */
    @Test
    void powerTakesTheSwitchAndAnEnergyMod() {
        GlowlineConfig on = read("{\"power\": true}");
        GlowlineConfig off = GlowlineConfig.DEFAULTS;
        assertTrue(on.powerRequired(true));
        assertFalse(on.powerRequired(false));
        assertFalse(off.powerRequired(true));
        assertFalse(off.powerRequired(false));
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

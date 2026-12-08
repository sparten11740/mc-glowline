package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.StripColors;
import dev.glowline.strip.rules.Glow;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A controller's redstone side: what each setting shows by the signal heard, and how often clients are told. */
class PanelRedstoneTest {
    private static final LightSetting LIT = LightSetting.PLACED.withColor(StripColors.named("red"));

    /** A switch lights the run while powered, and its inverse while not. */
    @Test
    void switchesLightWhilePowered() {
        PanelRedstone redstone = new PanelRedstone();
        LightSetting switched = LIT.withRedstone(RedstoneSetting.SWITCH);
        LightSetting inverted = LIT.withRedstone(RedstoneSetting.INVERTED);
        redstone.hear(0, RedstoneSetting.SWITCH, 0);
        assertEquals(Glow.DARK, redstone.shown(switched).glow());
        assertEquals(Glow.FULL, redstone.shown(inverted).glow());
        redstone.hear(15, RedstoneSetting.SWITCH, 10);
        assertEquals(Glow.FULL, redstone.shown(switched).glow());
        assertEquals(Glow.DARK, redstone.shown(inverted).glow());
    }

    /** A toggle flips at each rising edge, and not while the signal stays. */
    @Test
    void togglesFlipAtEachPulse() {
        PanelRedstone redstone = new PanelRedstone();
        LightSetting toggled = LIT.withRedstone(RedstoneSetting.TOGGLE);
        assertEquals(Glow.FULL, redstone.shown(toggled).glow());
        redstone.hear(15, RedstoneSetting.TOGGLE, 0);
        redstone.hear(15, RedstoneSetting.TOGGLE, 1);
        assertEquals(Glow.DARK, redstone.shown(toggled).glow());
        redstone.hear(0, RedstoneSetting.TOGGLE, 2);
        redstone.hear(15, RedstoneSetting.TOGGLE, 3);
        assertEquals(Glow.FULL, redstone.shown(toggled).glow());
    }

    /** A dimmer glows by the signal, dark at none. */
    @Test
    void dimmersGlowByTheSignal() {
        PanelRedstone redstone = new PanelRedstone();
        LightSetting dimmed = LIT.withRedstone(RedstoneSetting.DIMMER);
        redstone.hear(7, RedstoneSetting.DIMMER, 0);
        assertEquals(Glow.MID, redstone.shown(dimmed).glow());
        redstone.hear(0, RedstoneSetting.DIMMER, 10);
        assertEquals(Glow.DARK, redstone.shown(dimmed).glow());
    }

    /** Scenes show the scene the signal picks, its color, glow and mode, and the setting where none is saved. */
    @Test
    void scenesShowTheScenePicked() {
        PanelRedstone redstone = new PanelRedstone();
        LightSetting scenes = LIT.withRedstone(RedstoneSetting.SCENES);
        redstone.save(3, LightSetting.PLACED.withColor(StripColors.named("blue")).withGlow(Glow.LOW));
        redstone.hear(15, RedstoneSetting.SCENES, 0);
        LightSetting shown = redstone.shown(scenes);
        assertEquals(StripColors.named("blue"), shown.color());
        assertEquals(Glow.LOW, shown.glow());
        assertEquals(RedstoneSetting.SCENES, shown.redstone());
        redstone.hear(1, RedstoneSetting.SCENES, 30);
        assertEquals(LIT.color(), redstone.shown(scenes).color());
    }

    /**
     * The scene shown changes at most once a second, however fast the signal flips between bands, so the run never
     * switches from color to color faster than the flashing limits allow; the latest band is shown once a second has
     * passed.
     */
    @Test
    void scenesChangeAtMostOnceASecond() {
        PanelRedstone redstone = new PanelRedstone();
        LightSetting scenes = LIT.withRedstone(RedstoneSetting.SCENES);
        redstone.save(0, LightSetting.PLACED.withColor(StripColors.named("blue")));
        redstone.save(3, LightSetting.PLACED.withColor(StripColors.named("red")));
        redstone.hear(15, RedstoneSetting.SCENES, 0);
        assertEquals(StripColors.named("red"), redstone.shown(scenes).color(), "the first change comes at once");
        redstone.hear(1, RedstoneSetting.SCENES, 5);
        redstone.hear(1, RedstoneSetting.SCENES, 19);
        assertEquals(StripColors.named("red"), redstone.shown(scenes).color(), "a second change waits");
        assertTrue(redstone.hear(1, RedstoneSetting.SCENES, 20), "clients are told once it comes");
        assertEquals(StripColors.named("blue"), redstone.shown(scenes).color());
    }

    /**
     * Each rising edge counts a pulse; clients are told of signal changes at most every 5 ticks, the latest winning.
     */
    @Test
    void pulsesCountAndChangesComeAtMostFourTimesASecond() {
        PanelRedstone redstone = new PanelRedstone();
        assertTrue(redstone.hear(15, RedstoneSetting.PULSE, 100));
        assertEquals(1, redstone.pulses());
        assertFalse(redstone.hear(14, RedstoneSetting.OFF, 101), "a change a tick later waits");
        assertEquals(15, redstone.signal());
        assertTrue(redstone.hear(9, RedstoneSetting.OFF, 105), "five ticks on, the latest is told");
        assertEquals(9, redstone.signal());
    }

    /** Its parts saved and loaded come back as they were, scenes and all. */
    @Test
    void savesAndLoads() {
        PanelRedstone redstone = new PanelRedstone();
        redstone.save(1, LightSetting.PLACED.withColor(StripColors.named("lime")));
        redstone.hear(15, RedstoneSetting.TOGGLE, 0);
        Map<String, String> saved = new HashMap<>();
        redstone.saveTo(saved);
        PanelRedstone loaded = new PanelRedstone();
        loaded.loadFrom(key -> saved.getOrDefault(key, ""));
        assertEquals(StripColors.named("lime"), loaded.scene(1).color());
        assertEquals(15, loaded.signal());
        assertEquals(Glow.DARK, loaded.shown(LIT.withRedstone(RedstoneSetting.TOGGLE)).glow());
    }
}

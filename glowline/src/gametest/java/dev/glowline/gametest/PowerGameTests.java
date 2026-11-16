package dev.glowline.gametest;

import dev.glowline.Platform;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelStatus;
import dev.glowline.controller.PowerSwitch;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.rules.Glow;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/**
 * Power for the controller in the game (docs/plan.md 8, Energy), each test playing with power required or not by hand
 * ({@link PowerSwitch#requireForTests}), as the GameTests' own server takes none: a panel that cannot pay for its
 * run's light leaves it dark and says so; given energy through its store, it is powered again; and with power off, a
 * panel lights its run as ever and offers no store. The GameTests play in a single tick, so a second of a panel's own
 * ticks passes by ticking it twenty times, and the two seconds a run's light waits after a change are seen holding, a
 * touch lighting it at once. Each loader's glue checks its own energy API with what this offers.
 */
public final class PowerGameTests {
    /** A second of a panel's own ticks, once in which it pays for its light. */
    private static final int SECOND = 20;
    /** The colour the run is lit in. */
    private static final StripColour RED = StripColours.named("red");

    private PowerGameTests() {
    }

    /** A test played with controllers taking energy, as a server with power on has them, the switch put back after. */
    public static Consumer<GameTestHelper> withPower(Consumer<GameTestHelper> test) {
        return helper -> play(helper, test, true);
    }

    /** A test played with controllers taking no energy, as a server with power off has them. */
    public static Consumer<GameTestHelper> withoutPower(Consumer<GameTestHelper> test) {
        return helper -> play(helper, test, false);
    }

    private static void play(GameTestHelper helper, Consumer<GameTestHelper> test, boolean required) {
        boolean was = PowerSwitch.required();
        PowerSwitch.requireForTests(required);
        try {
            test.accept(helper);
        } finally {
            PowerSwitch.requireForTests(was);
        }
    }

    /**
     * Lays the run and places a panel beside it, touched red and ticked enough to light the run, and to pay for its
     * light where power is required.
     */
    public static PanelBlockEntity panelLightingTheRun(GameTestHelper helper) {
        ControllerGameTests.layRun(helper);
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, ControllerGameTests.SOUTH_PANEL);
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL, new PanelControls.Swatch(RED));
        ControllerGameTests.tick(helper, panel);
        return panel;
    }

    /** With power required and no energy, a panel lighting a run leaves it dark, its lamp saying it is unpowered. */
    static void darkWithoutEnergy(GameTestHelper helper) {
        PanelBlockEntity panel = panelLightingTheRun(helper);
        ControllerGameTests.expectStatus(panel, PanelStatus.UNPOWERED, "a panel with no energy");
        ControllerGameTests.expectRun(helper, RED, Glow.DARK, "a panel with no energy");
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.Swatch(StripColours.named("blue")));
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.named("blue"), Glow.DARK,
            "a panel with no energy touched blue");
    }

    /**
     * Given energy through its store, an unpowered panel is powered again within a second, paying a second of its
     * run's light; its run lights once the light may change again, as a touch has it at once.
     */
    static void lightsAgainGivenEnergy(GameTestHelper helper) {
        PanelBlockEntity panel = panelLightingTheRun(helper);
        Platform.EnergyStore store = panel.energy();
        if (store == null) {
            throw new IllegalStateException("a panel taking energy offers no energy store");
        }
        store.receive(store.capacity(), false);
        tickASecond(helper, panel);
        ControllerGameTests.expectStatus(panel, PanelStatus.LIT, "a panel given energy");
        long paid = (long) ControllerGameTests.RUN.size() * GlowlineConfig.get().powerPerStrip();
        if (store.stored() != store.capacity() - paid) {
            throw new IllegalStateException("a full panel lighting " + ControllerGameTests.RUN.size()
                + " strips for a second holds " + store.stored() + ", not " + (store.capacity() - paid));
        }
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL, new PanelControls.Swatch(RED));
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, RED, Glow.FULL, "a panel given energy, touched");
    }

    /**
     * With power required and no energy, a panel whose lever leaves its run dark says it is unpowered, and the lever
     * turned on leaves the run dark, not lit for a moment only to go dark again; given energy, it is powered, and its
     * run lights, at once when touched.
     */
    static void darkRunWaitsForEnergy(GameTestHelper helper) {
        ControllerGameTests.layRun(helper);
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, ControllerGameTests.SOUTH_PANEL);
        RedstoneGameTests.redstone(helper, RedstoneSetting.SWITCH);
        tickASecond(helper, panel);
        ControllerGameTests.expectStatus(panel, PanelStatus.UNPOWERED, "a panel with no energy, its lever off");
        leverOn(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.WARM_WHITE, Glow.DARK,
            "a panel with no energy, its lever turned on");
        Platform.EnergyStore store = panel.energy();
        if (store == null) {
            throw new IllegalStateException("a panel taking energy offers no energy store");
        }
        store.receive(store.capacity(), false);
        tickASecond(helper, panel);
        ControllerGameTests.expectStatus(panel, PanelStatus.LIT, "a panel given energy, its lever on");
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.RedstoneTile(RedstoneSetting.SWITCH));
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.WARM_WHITE, Glow.FULL,
            "a panel given energy, its lever on, touched");
    }

    /** Powers the panel as a lever turned on would, its switch touched so its run follows at once. */
    private static void leverOn(GameTestHelper helper, PanelBlockEntity panel) {
        helper.setBlock(RedstoneGameTests.POWER, Blocks.REDSTONE_BLOCK);
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.RedstoneTile(RedstoneSetting.SWITCH));
        ControllerGameTests.tick(helper, panel);
    }

    /** With power off, a panel lights its run as ever, a second on, and offers no energy store. */
    static void offChangesNothing(GameTestHelper helper) {
        PanelBlockEntity panel = panelLightingTheRun(helper);
        tickASecond(helper, panel);
        ControllerGameTests.expectStatus(panel, PanelStatus.LIT, "a panel where power is off");
        ControllerGameTests.expectRun(helper, RED, Glow.FULL, "a panel where power is off");
        if (panel.energy() != null) {
            throw new IllegalStateException("a panel where power is off offers an energy store");
        }
    }

    /** Ticks a panel for a second of its own ticks, in which it pays for its light once. */
    private static void tickASecond(GameTestHelper helper, PanelBlockEntity panel) {
        for (int tick = 0; tick < SECOND; tick++) {
            panel.serverTick(helper.getLevel());
        }
    }
}

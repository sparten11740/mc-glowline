package dev.glowline.gametest;

import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.mc.Mc;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.rules.Glow;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/**
 * Redstone on a controller in the game (docs/plan.md 5): a switch darkens the run without a signal, and the run's light
 * follows a new signal only once it has held, at once after a touch; scenes show the scene a signal picks; a gauge's
 * comparator gives the signal, and otherwise the run's brightness. The GameTests play in a single tick, so the
 * two-second hold is seen holding, never passing.
 */
final class RedstoneGameTests {
    /** Where a block of redstone powers the panel beside the run's south end. */
    private static final BlockPos POWER = new BlockPos(4, 1, 3);

    private RedstoneGameTests() {
    }

    /**
     * A switch with no signal darkens the run at once, touched; a signal within two seconds of that change lights it
     * only once they have passed, which a touch on the switch again brings at once.
     */
    static void switchFollowsTheSignal(GameTestHelper helper) {
        ControllerGameTests.layRun(helper);
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, ControllerGameTests.SOUTH_PANEL);
        redstone(helper, RedstoneSetting.SWITCH);
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.WARM_WHITE, Glow.DARK, "a switch with no signal");
        helper.setBlock(POWER, Blocks.REDSTONE_BLOCK);
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.WARM_WHITE, Glow.DARK,
            "a signal within two seconds of the switch's change");
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.RedstoneTile(RedstoneSetting.SWITCH));
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.WARM_WHITE, Glow.FULL, "the switch touched, powered");
    }

    /**
     * Scenes show the panel's own colour without a signal, blue, and the colour saved as the scene a full signal picks,
     * red.
     */
    static void scenesPickBySignal(GameTestHelper helper) {
        ControllerGameTests.layRun(helper);
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, ControllerGameTests.SOUTH_PANEL);
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.Swatch(StripColours.named("red")));
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.Tab(PanelControls.Page.REDSTONE));
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL, new PanelControls.SceneTile(3));
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.Tab(PanelControls.Page.COLOURS));
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.Swatch(StripColours.named("blue")));
        redstone(helper, RedstoneSetting.SCENES);
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.named("blue"), Glow.FULL, "scenes with no signal");
        helper.setBlock(POWER, Blocks.REDSTONE_BLOCK);
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectRun(helper, StripColours.named("red"), Glow.FULL, "a full signal picking scene 4");
    }

    /**
     * A gauge reads what a display link last said, as its comparator gives it, until redstone's signal changes, and
     * then the signal.
     */
    static void gaugeReadsADisplayLink(GameTestHelper helper) {
        ControllerGameTests.layRun(helper);
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, ControllerGameTests.SOUTH_PANEL);
        redstone(helper, RedstoneSetting.GAUGE);
        panel.display(0.5);
        ControllerGameTests.tick(helper, panel);
        expectComparator(panel, 8, "a gauge a display link says is half full");
        helper.setBlock(POWER, Blocks.REDSTONE_BLOCK);
        ControllerGameTests.tick(helper, panel);
        expectComparator(panel, RedstoneSetting.STRONGEST, "the gauge powered after the display link spoke");
    }

    /** A gauge's comparator gives the signal; any other setting's gives the run's brightness. */
    static void comparatorReadsTheGauge(GameTestHelper helper) {
        ControllerGameTests.layRun(helper);
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, ControllerGameTests.SOUTH_PANEL);
        ControllerGameTests.tick(helper, panel);
        expectComparator(panel, RedstoneSetting.STRONGEST, "a panel glowing full");
        redstone(helper, RedstoneSetting.GAUGE);
        ControllerGameTests.tick(helper, panel);
        expectComparator(panel, 0, "a gauge with no signal");
        helper.setBlock(POWER, Blocks.REDSTONE_BLOCK);
        ControllerGameTests.tick(helper, panel);
        expectComparator(panel, RedstoneSetting.STRONGEST, "a gauge given a full signal");
    }

    /**
     * An armed alarm sees a zombie beside the run: the panel says so, its comparator reads 15; disarmed, it sees none.
     */
    static void alarmSeesMonsters(GameTestHelper helper) {
        ControllerGameTests.layRun(helper);
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, ControllerGameTests.SOUTH_PANEL);
        ControllerGameTests.tick(helper, panel);
        helper.spawn(Mc.entityType("minecraft:zombie"), new BlockPos(1, 1, 2));
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.Tab(PanelControls.Page.REDSTONE));
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL, new PanelControls.AlarmTile());
        panel.serverTick(helper.getLevel());
        if (!panel.alarmed() || panel.comparatorSignal() != RedstoneSetting.STRONGEST) {
            throw new IllegalStateException("an armed alarm beside a zombie: alarmed " + panel.alarmed()
                + ", comparator " + panel.comparatorSignal());
        }
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL, new PanelControls.AlarmTile());
        panel.serverTick(helper.getLevel());
        if (panel.alarmed()) {
            throw new IllegalStateException("an alarm disarmed beside a zombie still rings");
        }
    }

    /** Turns the panel's face to its redstone page and touches a setting there. */
    private static void redstone(GameTestHelper helper, RedstoneSetting setting) {
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL,
            new PanelControls.Tab(PanelControls.Page.REDSTONE));
        ControllerGameTests.touch(helper, ControllerGameTests.SOUTH_PANEL, new PanelControls.RedstoneTile(setting));
    }

    private static void expectComparator(PanelBlockEntity panel, int signal, String when) {
        if (panel.comparatorSignal() != signal) {
            throw new IllegalStateException(when + ", a comparator reads " + panel.comparatorSignal() + ", not "
                + signal);
        }
    }
}

package dev.glowline.platform.forge;

import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.gametest.PowerGameTests;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * A panel's energy store through Forge's energy capability (docs/plan.md 8, Energy), as another mod's cable reaches
 * it: where power is required, energy offered fills the store, though not where the offer was only asked about; where
 * power is off, a panel answers that it has no energy capability.
 */
final class EnergyGameTests {
    /** These tests, by name, for the GameTest glue to play after every other. */
    static final Map<String, Consumer<GameTestHelper>> TESTS = Map.of(
        "forge_energy_fills_a_panel", PowerGameTests.withPower(EnergyGameTests::fillsAPanel),
        "forge_energy_none_without_power", PowerGameTests.withoutPower(EnergyGameTests::noneWithoutPower));
    /** How much energy a cable offers in these tests. */
    private static final int OFFERED = 100;

    private EnergyGameTests() {
    }

    /** Energy offered through the capability fills a panel's store, but not where only asked about. */
    private static void fillsAPanel(GameTestHelper helper) {
        PanelBlockEntity panel = PowerGameTests.panelLightingTheRun(helper);
        IEnergyStorage energy = panel.getCapability(ForgeCapabilities.ENERGY, null).resolve()
            .orElseThrow(() -> new IllegalStateException("a panel taking energy has no energy storage"));
        if (energy.canExtract()) {
            throw new IllegalStateException("a panel gives energy out");
        }
        energy.receiveEnergy(OFFERED, true);
        expectStored(panel, 0, "energy offered only to ask how much fits");
        energy.receiveEnergy(OFFERED, false);
        expectStored(panel, OFFERED, "energy offered");
    }

    /** Where power is off, a panel answers that it has no energy capability, so no cable reaches it. */
    private static void noneWithoutPower(GameTestHelper helper) {
        PanelBlockEntity panel = PowerGameTests.panelLightingTheRun(helper);
        if (panel.getCapability(ForgeCapabilities.ENERGY, null).isPresent()) {
            throw new IllegalStateException("a panel where power is off has an energy capability");
        }
    }

    private static void expectStored(PanelBlockEntity panel, long stored, String after) {
        long holds = panel.energy() == null ? -1 : panel.energy().stored();
        if (holds != stored) {
            throw new IllegalStateException("after " + after + ", the panel holds " + holds + ", not " + stored);
        }
    }
}

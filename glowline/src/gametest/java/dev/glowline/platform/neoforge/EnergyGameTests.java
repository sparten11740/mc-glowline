package dev.glowline.platform.neoforge;

import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.gametest.PowerGameTests;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.capabilities.Capabilities;
//? if >=1.21.11 {
/*import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
*///?} else
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * A panel's energy store through NeoForge's energy capability (docs/plan.md 8, Energy), as another mod's cable reaches
 * it: where power is required, energy offered fills the store, though not where the offer was only asked about, or
 * (from 1.21.11) its transaction called off; where power is off, a panel has no energy capability at all.
 */
final class EnergyGameTests {
    /** These tests, by name, for the GameTest glue to play after every other. */
    static final Map<String, Consumer<GameTestHelper>> TESTS = Map.of(
        "neoforge_energy_fills_a_panel", PowerGameTests.withPower(EnergyGameTests::fillsAPanel),
        "neoforge_energy_none_without_power", PowerGameTests.withoutPower(EnergyGameTests::noneWithoutPower));
    /** How much energy a cable offers in these tests. */
    private static final int OFFERED = 100;

    private EnergyGameTests() {
    }

    /** Energy offered through the capability fills a panel's store, but not where only asked about or called off. */
    private static void fillsAPanel(GameTestHelper helper) {
        PanelBlockEntity panel = PowerGameTests.panelLightingTheRun(helper);
        BlockPos at = panel.getBlockPos();
        //? if >=1.21.11 {
        /*EnergyHandler energy = helper.getLevel().getCapability(Capabilities.Energy.BLOCK, at, null);
        if (energy == null) {
            throw new IllegalStateException("a panel taking energy has no energy handler");
        }
        try (Transaction calledOff = Transaction.openRoot()) {
            energy.insert(OFFERED, calledOff);
        }
        expectStored(panel, 0, "energy offered in a transaction called off");
        try (Transaction done = Transaction.openRoot()) {
            energy.insert(OFFERED, done);
            done.commit();
        }
        *///?} else {
        IEnergyStorage energy = helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, at, null);
        if (energy == null || energy.canExtract()) {
            throw new IllegalStateException("a panel taking energy has no energy storage, or gives energy out");
        }
        energy.receiveEnergy(OFFERED, true);
        expectStored(panel, 0, "energy offered only to ask how much fits");
        energy.receiveEnergy(OFFERED, false);
        //?}
        expectStored(panel, OFFERED, "energy offered");
    }

    /** Where power is off, a panel has no energy capability, so no cable reaches it. */
    private static void noneWithoutPower(GameTestHelper helper) {
        PanelBlockEntity panel = PowerGameTests.panelLightingTheRun(helper);
        //? if >=1.21.11 {
        /*Object energy = helper.getLevel().getCapability(Capabilities.Energy.BLOCK, panel.getBlockPos(), null);
        *///?} else
        Object energy = helper.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, panel.getBlockPos(), null);
        if (energy != null) {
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

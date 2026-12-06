package dev.glowline.gametest;

import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.strip.JunctionStates;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.Glow;
import dev.glowline.strip.rules.JunctionShape;
import dev.glowline.strip.rules.StripPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The junction's GameTests beside its scenarios (docs/plan.md 3, decision 19): what a junction is as a block. They play
 * on a stone floor under the blocks at y 2, a red run laid west to east along it at z 2, from x 1 to 5.
 */
final class JunctionGameTests {
    /**
     * How many block states a junction has: its frozen shapes, under water or not, and its glow. Its own block keeps
     * the strip's from growing (see {@link JunctionStates}); this pins its own.
     */
    private static final int STATES = JunctionShape.ALL.size() * 2 * Glow.values().length;
    /** The run along the floor, west to east, the strip in its middle, the block south of that, and the panel's. */
    private static final List<BlockPos> RUN = List.of(new BlockPos(1, 2, 2), new BlockPos(2, 2, 2),
        new BlockPos(3, 2, 2), new BlockPos(4, 2, 2), new BlockPos(5, 2, 2));
    private static final BlockPos MIDDLE = RUN.get(2);
    private static final BlockPos BESIDE = MIDDLE.south();
    private static final BlockPos PANEL = new BlockPos(0, 2, 2);
    /** The T the run's middle strip becomes with an arm out south to a strip laid there: its gap north. */
    private static final JunctionShape TEE = new JunctionShape(Direction.DOWN, Direction.NORTH);
    /** Where a click on the floor lands, its middle, and how a player laying there looks: north, down onto it. */
    private static final double[] FLOOR_MIDDLE = {0.5, 1, 0.5};
    private static final float FACING_NORTH = 180;
    private static final float LOOKING_DOWN = 40;

    private JunctionGameTests() {
    }

    /** A junction has no more states than counted, and gives off the light its glow says, as a strip does. */
    static void statesCounted(GameTestHelper helper) {
        int states = Strips.junctionBlock().getStateDefinition().getPossibleStates().size();
        if (states != STATES) {
            throw new IllegalStateException("a junction has " + states + " block states, not " + STATES);
        }
        BlockState junction = Strips.junctionBlock().defaultBlockState();
        for (Glow glow : Glow.values()) {
            int light = junction.setValue(StripStates.GLOW, glow).getLightEmission();
            if (light != glow.light()) {
                throw new IllegalStateException("a junction glowing " + glow + " gives off light " + light);
            }
        }
    }

    /**
     * A blue strip laid by hand beside the red run's middle makes the red strip there a T, still red, with an arm out
     * to the blue strip, which runs straight out from it; the T middle-clicked picks a red strip and broken drops one.
     */
    static void madeByLayingBesideARun(GameTestHelper helper) {
        layRedRun(helper);
        layBeside(helper, Strips.item(StripColours.named("blue")));
        BlockState middle = helper.getBlockState(MIDDLE);
        if (!middle.is(Strips.junctionBlock()) || !JunctionStates.shape(middle).equals(TEE)) {
            throw new IllegalStateException("a strip laid beside a run's middle left there " + middle);
        }
        expectColour(helper, MIDDLE, "red", "the T a red strip became");
        expectColour(helper, BESIDE, "blue", "the strip laid beside the run");
        Item red = Strips.item(StripColours.named("red"));
        if (GameTestKit.picked(helper, MIDDLE).getItem() != red) {
            throw new IllegalStateException("a red T picked gives " + GameTestKit.picked(helper, MIDDLE));
        }
        helper.getLevel().destroyBlock(helper.absolutePos(MIDDLE), true);
        helper.assertItemEntityCountIs(red, MIDDLE, 1, 1);
    }

    /** The strip laid beside the run broken, the T is a red strip again along the run. */
    static void aStripAgainWhenItsArmGoes(GameTestHelper helper) {
        layRedRun(helper);
        layBeside(helper, Strips.item(StripColours.named("blue")));
        helper.getLevel().destroyBlock(helper.absolutePos(BESIDE), false);
        BlockState middle = helper.getBlockState(MIDDLE);
        StripPath along = StripPath.between(new StripPath.End(Direction.DOWN, Direction.WEST),
            new StripPath.End(Direction.DOWN, Direction.EAST));
        if (!middle.is(Strips.block()) || !StripStates.path(middle).equals(along)) {
            throw new IllegalStateException("a T whose arm's strip was broken left " + middle);
        }
        expectColour(helper, MIDDLE, "red", "the strip a T became again");
    }

    /** A panel at the run's west end lights the whole of it red, the T and the strip out from it too. */
    static void litByAPanel(GameTestHelper helper) {
        layRedRun(helper);
        layBeside(helper, Strips.item(StripColours.named("blue")));
        PanelBlockEntity panel = ControllerGameTests.placePanel(helper, PANEL);
        StripColour green = StripColours.named("green");
        ControllerGameTests.touch(helper, PANEL, new PanelControls.Swatch(green));
        ControllerGameTests.tick(helper, panel);
        List<BlockPos> lit = new ArrayList<>(RUN);
        lit.add(BESIDE);
        ControllerGameTests.expectStrips(helper, lit, green, Glow.FULL, "touched green, a run with a T");
    }

    /** Placed in a structure turned or mirrored, as schematics and contraptions place it, a T turns with it. */
    static void keepsItsArmsWhenTurned(GameTestHelper helper) {
        BlockState tee = Strips.junctionBlock().defaultBlockState().setValue(JunctionStates.SHAPE, TEE.number());
        CompoundTag saved = StripGameTests.walledIn(helper, tee);
        List<String> wrong = StripGameTests.turnings().stream()
            .map(turning -> placedOtherwise(helper, saved, turning)).filter(Objects::nonNull).toList();
        if (!wrong.isEmpty()) {
            throw new IllegalStateException("a T turned with its structure lies otherwise: " + wrong);
        }
    }

    /** Places the walled-in T turned, and says how it lies otherwise than turned the same way; nothing when so. */
    @Nullable
    private static String placedOtherwise(GameTestHelper helper, CompoundTag saved, StripGameTests.Turning turning) {
        BlockState placed = StripGameTests.placedTurned(helper, saved, turning);
        if (!placed.is(Strips.junctionBlock())) {
            return turning + ": no junction";
        }
        JunctionShape shape = JunctionStates.shape(placed);
        return shape.equals(TEE.turned(turning.turn())) ? null : turning + ": " + shape;
    }

    /** Lays the stone floor and the red run along it, west to east. */
    private static void layRedRun(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(6, 1, 4))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        StripPath along = StripPath.between(new StripPath.End(Direction.DOWN, Direction.WEST),
            new StripPath.End(Direction.DOWN, Direction.EAST));
        for (BlockPos at : RUN) {
            helper.setBlock(at, Strips.block().defaultBlockState().setValue(StripStates.PATH, along.number()));
            if (helper.getLevel().getBlockEntity(helper.absolutePos(at)) instanceof StripBlockEntity strip) {
                strip.setColour(StripColours.named("red"));
            }
        }
    }

    /** Lays a strip from an item south of the run's middle, as a player facing north clicking the floor there does. */
    private static void layBeside(GameTestHelper helper, Item item) {
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(BESIDE.below(), Direction.UP, FLOOR_MIDDLE, FACING_NORTH, LOOKING_DOWN, false), item);
    }

    /** Fails unless the strip at a block is of a colour, by its name, saying which strip. */
    private static void expectColour(GameTestHelper helper, BlockPos at, String colour, String which) {
        StripColour own = StripBlockEntity.colourOf(helper.getLevel().getBlockEntity(helper.absolutePos(at)));
        if (own != StripColours.named(colour)) {
            throw new IllegalStateException(which + " is " + own.name() + ", not " + colour);
        }
    }
}

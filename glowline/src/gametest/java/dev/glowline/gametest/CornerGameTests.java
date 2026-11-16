package dev.glowline.gametest;

import dev.glowline.controller.Controllers;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.strip.CornerStates;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.CornerPath;
import dev.glowline.strip.rules.CornerStrip;
import dev.glowline.strip.rules.EndKind;
import dev.glowline.strip.rules.Glow;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

/**
 * The corner strip's GameTests beside its scenarios: what a corner strip is as a block. They play in a room: a stone
 * ceiling over the blocks at y 2 and a stone wall along their north side, so the blocks at y 2 and z 1 run along the
 * edge where the two meet.
 */
final class CornerGameTests {
    /**
     * How many block states a corner strip has: its frozen paths, each end plain or cut, under water or not, and its
     * glow. Its own block keeps the strip's from growing (see {@link CornerStates}); this pins its own.
     */
    private static final int STATES = CornerPath.ALL.size() * 2 * 2 * 2 * Glow.values().length;
    /** The run of corner strips along the edge where the ceiling meets the north wall, and the panel west of it. */
    private static final List<BlockPos> RUN = List.of(new BlockPos(2, 2, 1), new BlockPos(3, 2, 1),
        new BlockPos(4, 2, 1));
    private static final BlockPos PANEL = new BlockPos(1, 2, 1);
    /** Where a click on the ceiling's underside lands near the north wall, 1 pixel off it, and in its middle. */
    private static final double[] NEAR_THE_WALL = {0.5, 0, 1 / 16.0};
    private static final double[] MIDDLE = {0.5, 0, 0.5};
    /** How a player laying under the ceiling looks: north, up toward the wall's top. */
    private static final float FACING_NORTH = 180;
    private static final float LOOKING_UP = -45;

    private CornerGameTests() {
    }

    /** A corner strip has no more states than counted, and gives off the light its glow says, as a strip does. */
    static void statesCounted(GameTestHelper helper) {
        int states = Strips.cornerBlock().getStateDefinition().getPossibleStates().size();
        if (states != STATES) {
            throw new IllegalStateException("a corner strip has " + states + " block states, not " + STATES);
        }
        BlockState corner = Strips.cornerBlock().defaultBlockState();
        for (Glow glow : Glow.values()) {
            int light = corner.setValue(StripStates.GLOW, glow).getLightEmission();
            if (light != glow.light()) {
                throw new IllegalStateException("a corner strip glowing " + glow + " gives off light " + light);
            }
        }
    }

    /**
     * A red strip's item clicked on the ceiling 1 pixel off the wall lays a red corner strip tucked into the edge
     * between them, which middle-clicked picks a red strip and broken drops one; clicked in the ceiling's middle, it
     * lays a strip on the ceiling.
     */
    static void laidByAClickNearAnEdge(GameTestHelper helper) {
        buildRoom(helper);
        Item red = Strips.item(StripColours.named("red"));
        BlockPos laid = RUN.get(0);
        layFromCeiling(helper, laid, NEAR_THE_WALL, red);
        BlockState corner = helper.getBlockState(laid);
        CornerPath along = CornerPath.along(CornerPath.Edge.of(Direction.UP, Direction.NORTH));
        if (!corner.is(Strips.cornerBlock()) || !CornerStates.path(corner).equals(along)) {
            throw new IllegalStateException("a click 1 pixel off the wall under the ceiling laid " + corner);
        }
        layFromCeiling(helper, RUN.get(2), MIDDLE, red);
        if (!helper.getBlockState(RUN.get(2)).is(Strips.block())) {
            throw new IllegalStateException("a click in the ceiling's middle laid " + helper.getBlockState(RUN.get(2)));
        }
        if (GameTestKit.picked(helper, laid).getItem() != red) {
            throw new IllegalStateException("a red corner strip picked gives " + GameTestKit.picked(helper, laid));
        }
        helper.getLevel().destroyBlock(helper.absolutePos(laid), true);
        helper.assertItemEntityCountIs(red, laid, 1, 1);
    }

    /**
     * A panel beside a run of corner strips lights it red when its red swatch is touched, each strip told it lights it,
     * and dark when its dark sun is.
     */
    static void litByAPanel(GameTestHelper helper) {
        buildRoom(helper);
        RUN.forEach(at -> helper.setBlock(at, straightAlongTheWall()));
        helper.setBlock(PANEL, Controllers.block().defaultBlockState()
            .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.CEILING)
            .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, Direction.NORTH));
        PanelBlockEntity panel = (PanelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(PANEL));
        StripColour red = StripColours.named("red");
        ControllerGameTests.touch(helper, PANEL, new PanelControls.Swatch(red));
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectStrips(helper, RUN, red, Glow.FULL, "touched red, a run of corner strips");
        Set<BlockPos> lit = panel.lit(helper.getLevel()).keySet();
        if (!lit.equals(RUN.stream().map(helper::absolutePos).collect(Collectors.toSet()))) {
            throw new IllegalStateException("a panel beside a run of corner strips lights " + lit.size() + " of them");
        }
        ControllerGameTests.touch(helper, PANEL, new PanelControls.Tab(PanelControls.Page.LIGHT));
        ControllerGameTests.touch(helper, PANEL, new PanelControls.Sun(Glow.DARK));
        ControllerGameTests.tick(helper, panel);
        ControllerGameTests.expectStrips(helper, RUN, red, Glow.DARK, "touched the dark sun, a run of corner strips");
    }

    /**
     * A corner strip stays while either face meeting at its edge holds it: its wall gone, the ceiling holds it; the
     * ceiling gone too, it goes and gives back one strip of its colour.
     */
    static void goesWhenUnheld(GameTestHelper helper) {
        buildRoom(helper);
        BlockPos at = RUN.get(0);
        helper.setBlock(at, straightAlongTheWall());
        if (helper.getLevel().getBlockEntity(helper.absolutePos(at)) instanceof StripBlockEntity strip) {
            strip.setColour(StripColours.named("red"));
        }
        helper.setBlock(at.north(), Blocks.AIR);
        if (!helper.getBlockState(at).is(Strips.cornerBlock())) {
            throw new IllegalStateException("a corner strip under a ceiling, its wall gone, left "
                + helper.getBlockState(at));
        }
        helper.setBlock(at.above(), Blocks.AIR);
        if (!helper.getBlockState(at).isAir()) {
            throw new IllegalStateException("a corner strip held by neither face left " + helper.getBlockState(at));
        }
        helper.assertItemEntityCountIs(Strips.item(StripColours.named("red")), at, 2, 1);
    }

    /**
     * Broken, the corner strip in the middle of a run goes alone, giving back one strip of its colour: the corner
     * strips either side of it stay as they lay.
     */
    static void brokenAlone(GameTestHelper helper) {
        buildRoom(helper);
        RUN.forEach(at -> helper.setBlock(at, straightAlongTheWall()));
        BlockPos middle = RUN.get(1);
        if (helper.getLevel().getBlockEntity(helper.absolutePos(middle)) instanceof StripBlockEntity strip) {
            strip.setColour(StripColours.named("red"));
        }
        helper.getLevel().destroyBlock(helper.absolutePos(middle), true);
        List<BlockState> either = List.of(helper.getBlockState(RUN.get(0)), helper.getBlockState(RUN.get(2)));
        if (!either.stream().allMatch(state -> state.equals(straightAlongTheWall()))) {
            throw new IllegalStateException("a corner strip broken in a run left beside it " + either);
        }
        helper.assertItemEntityCountIs(Strips.item(StripColours.named("red")), middle, 1, 1);
    }

    /**
     * Placed in a structure turned or mirrored, as schematics and contraptions place it, a corner strip turns with it,
     * the end cut staying cut wherever it now lies: one whose ends some turn swaps, first for second.
     */
    static void keepsItsEndsWhenTurned(GameTestHelper helper) {
        CornerPath path = CornerPath.ALL.stream().filter(CornerGameTests::swappedBySomeTurn).findFirst().orElseThrow();
        BlockState corner = Strips.cornerBlock().defaultBlockState().setValue(CornerStates.PATH, path.number())
            .setValue(CornerStates.FIRST_END, EndKind.CUT);
        CompoundTag saved = StripGameTests.walledIn(helper, corner);
        List<String> wrong = StripGameTests.turnings().stream()
            .map(turning -> placedOtherwise(helper, saved, turning, path)).filter(Objects::nonNull).toList();
        if (!wrong.isEmpty()) {
            throw new IllegalStateException("a corner strip turned with its structure lost its cut end: " + wrong);
        }
    }

    /** Whether turning or mirroring a corner path makes its first end, turned, its second. */
    private static boolean swappedBySomeTurn(CornerPath path) {
        return StripGameTests.turnings().stream().map(StripGameTests.Turning::turn)
            .anyMatch(turn -> !path.turned(turn).first().equals(path.first().turned(turn)));
    }

    /**
     * Places the walled-in corner strip turned, and says how it lies otherwise than its path turned the same way, cut
     * at its first end turned; nothing when it lies so.
     */
    @Nullable
    private static String placedOtherwise(GameTestHelper helper, CompoundTag saved, StripGameTests.Turning turning,
        CornerPath path) {
        BlockState placed = StripGameTests.placedTurned(helper, saved, turning);
        if (!placed.is(Strips.cornerBlock())) {
            return turning + ": no corner strip";
        }
        UnaryOperator<Direction> turn = turning.turn();
        CornerStrip corner = CornerStates.strip(placed);
        boolean kept = corner.path().equals(path.turned(turn)) && corner.cutAt(path.first().turned(turn))
            && !corner.cutAt(path.second().turned(turn));
        return kept ? null : turning + ": " + corner;
    }

    /** Builds the room: the stone ceiling over the blocks at y 2, and the stone wall along their north side. */
    private static void buildRoom(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 3, 0), new BlockPos(6, 3, 3))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(6, 2, 0))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
    }

    /** A corner strip lying straight along the edge where the ceiling meets the north wall. */
    private static BlockState straightAlongTheWall() {
        CornerPath along = CornerPath.along(CornerPath.Edge.of(Direction.UP, Direction.NORTH));
        return Strips.cornerBlock().defaultBlockState().setValue(CornerStates.PATH, along.number());
    }

    /** Lays a strip as a player does, clicking the ceiling's underside over a block at a point, from an item. */
    private static void layFromCeiling(GameTestHelper helper, BlockPos under, double[] hit, Item item) {
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(under.above(), Direction.DOWN, hit, FACING_NORTH, LOOKING_UP, false), item);
    }
}

package dev.glowline.gametest;

import dev.glowline.controller.Controllers;
import dev.glowline.controller.PanelBlock;
import dev.glowline.mc.Mc;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelFace;
import dev.glowline.controller.PanelPart;
import dev.glowline.controller.PanelStatus;
import dev.glowline.controller.RunPixels;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.PanelTiles;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.Glow;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * The controller in the game: a panel beside a run lights it in the colour and glow touched on its face; of two panels
 * touching one run, the first keeps it; and a panel gone hands its strips back to their own colours, glowing full, to
 * the next panel. The GameTests play in a single tick, so each panel is ticked by hand.
 */
final class ControllerGameTests {
    /** The run: three strips straight along the floor, north to south, from z 1. */
    static final List<BlockPos> RUN = List.of(new BlockPos(2, 1, 1), new BlockPos(2, 1, 2),
        new BlockPos(2, 1, 3));
    /** Where a strip set by a command carries the run on past its south end. */
    private static final BlockPos RUN_END_BEYOND = new BlockPos(2, 1, 4);
    /** A panel on the floor beside the run's south end, and one beside its north end. */
    static final BlockPos SOUTH_PANEL = new BlockPos(3, 1, 3);
    private static final BlockPos NORTH_PANEL = new BlockPos(3, 1, 1);
    /** A panel on the floor that touches no strip. */
    private static final BlockPos ALONE = new BlockPos(5, 1, 5);
    /** A wide panel's left half on the floor, and its right half, west of it beside the run's south end. */
    private static final BlockPos WIDE_LEFT = new BlockPos(4, 1, 3);
    private static final BlockPos WIDE_RIGHT = new BlockPos(3, 1, 3);
    /**
     * Where panels hang in the wall and ceiling test: a panel and a wide panel's left half on a wall of stone west of
     * them, facing east (the wide one's right half north of it); and under a ceiling of stone, facing south (the wide
     * one's right half west of it).
     */
    private static final BlockPos PANEL_ON_WALL = new BlockPos(1, 1, 1);
    private static final BlockPos WIDE_ON_WALL = new BlockPos(1, 2, 4);
    private static final BlockPos PANEL_ON_CEILING = new BlockPos(2, 3, 1);
    private static final BlockPos WIDE_ON_CEILING = new BlockPos(5, 3, 3);
    /** How a player hanging panels turns, in degrees: facing west, at a wall; looking straight up, at a ceiling. */
    private static final float FACING_WEST = 90;
    private static final float FACING_NORTH = 180;
    private static final float LOOKING_UP = -90;
    /** A block powering the wide panel's right half alone. */
    private static final BlockPos POWERING_RIGHT = new BlockPos(3, 1, 2);
    /**
     * A wide panel's left half and right half touching no strip, and where a strip is laid later beside its right half
     * alone, more than a block from the run.
     */
    private static final BlockPos LONE_LEFT = new BlockPos(5, 1, 5);
    private static final BlockPos LONE_RIGHT = new BlockPos(4, 1, 5);
    private static final BlockPos BESIDE_LONE_RIGHT = new BlockPos(4, 1, 4);
    /**
     * Where the water tests hang their panels on the floor: one in water; one set under water, and the block beside it
     * that changes; one dry, which water is poured on or flows beside, from a source east of it; and a wide panel's
     * left half in water, its right half west of it.
     */
    private static final BlockPos PANEL_IN_WATER = new BlockPos(1, 1, 1);
    private static final BlockPos PANEL_SET_IN_WATER = new BlockPos(1, 1, 2);
    private static final BlockPos BESIDE_SET_IN_WATER = new BlockPos(2, 1, 2);
    private static final BlockPos DRY_PANEL = new BlockPos(1, 1, 4);
    private static final BlockPos SOURCE_BESIDE_DRY = new BlockPos(2, 1, 4);
    private static final BlockPos WIDE_IN_WATER = new BlockPos(4, 1, 1);
    /** A block of redstone's signal, the strongest. */
    private static final int FULL_SIGNAL = 15;
    /** How far round a broken panel its drops are looked for, in blocks across. */
    private static final double DROP_REACH = 6;
    /** How a player placing the wide panel turns, in degrees: facing south, its right half then west; looking down. */
    private static final float FACING_SOUTH = 0;
    private static final float LOOKING_DOWN = 90;
    /** How many ticks a panel is ticked to light a run of this length and set its glow. */
    private static final int TICKS = 3;

    private ControllerGameTests() {
    }

    /**
     * A panel beside a run lights it red when its red swatch is touched, and dark when its dark sun is; touching the
     * chase sets its mode.
     */
    static void lightsItsRun(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity panel = placePanel(helper, SOUTH_PANEL);
        StripColour red = StripColours.named("red");
        touch(helper, SOUTH_PANEL, new PanelControls.Swatch(red));
        tick(helper, panel);
        expectRun(helper, red, Glow.FULL, "touched red");
        touch(helper, SOUTH_PANEL, new PanelControls.Tab(PanelControls.Page.LIGHT));
        touch(helper, SOUTH_PANEL, new PanelControls.Sun(Glow.DARK));
        tick(helper, panel);
        expectRun(helper, red, Glow.DARK, "touched the dark sun");
        touch(helper, SOUTH_PANEL, new PanelControls.ModeTile(Mode.CHASE));
        if (panel.setting().mode() != Mode.CHASE) {
            throw new IllegalStateException("touched the chase, the panel's mode is " + panel.setting().mode());
        }
    }

    /**
     * Of two panels touching one run, the one that lit it first keeps it, the run's strips telling clients it is the
     * first's, so the second draws nothing over it; gone, it hands the run back to its own colour, glowing full, and
     * the other panel lights it.
     */
    static void firstKeepsItsRun(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity first = placePanel(helper, SOUTH_PANEL);
        touch(helper, SOUTH_PANEL, new PanelControls.Swatch(StripColours.named("blue")));
        tick(helper, first);
        PanelBlockEntity second = placePanel(helper, NORTH_PANEL);
        StripColour green = StripColours.named("green");
        touch(helper, NORTH_PANEL, new PanelControls.Swatch(green));
        tick(helper, second);
        expectRun(helper, StripColours.named("blue"), Glow.FULL, "a second panel touched the run");
        expectStatus(first, PanelStatus.LIT, "the first panel");
        expectStatus(second, PanelStatus.TAKEN, "a second panel on the same run");
        expectLit(helper, first, RUN, "the first panel");
        expectLit(helper, second, List.of(), "a second panel on the same run");
        helper.setBlock(SOUTH_PANEL, Blocks.AIR);
        expectRun(helper, StripColours.WARM_WHITE, Glow.FULL, "its panel gone");
        tick(helper, second);
        expectRun(helper, green, Glow.FULL, "the first panel gone, the second ticked");
        expectLit(helper, second, RUN, "the first panel gone, the second");
    }

    /**
     * Fails unless a panel lights exactly the strips at the blocks given, as a client finds them from what each strip
     * was told lights it, saying when.
     */
    private static void expectLit(GameTestHelper helper, PanelBlockEntity panel, List<BlockPos> strips, String when) {
        Set<BlockPos> lit = panel.lit(helper.getLevel()).keySet();
        if (!lit.equals(strips.stream().map(helper::absolutePos).collect(Collectors.toSet()))) {
            throw new IllegalStateException(when + " lights " + lit.size() + " strips, not the " + strips.size()
                + " at " + strips);
        }
    }

    /** A strip set at the end of a lit run by a command, not laid by a player, is lit with the run. */
    static void lightsAStripSetByACommand(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity panel = placePanel(helper, SOUTH_PANEL);
        StripColour red = StripColours.named("red");
        touch(helper, SOUTH_PANEL, new PanelControls.Swatch(red));
        tick(helper, panel);
        helper.setBlock(RUN_END_BEYOND, Strips.block().defaultBlockState());
        tick(helper, panel);
        expectShown(helper, RUN_END_BEYOND, red, "a strip set by a command at the end of a red panel's run");
    }

    /**
     * Strips a panel placed before another takes from it, as a strip laid joins their runs, stay the earlier panel's:
     * the later panel, walking its runs again without them, never hands them back to their own colour, not for a tick.
     */
    static void takenStripsStayTaken(GameTestHelper helper) {
        layRun(helper);
        helper.setBlock(RUN.get(1), Blocks.AIR);
        Player player = GameTestKit.creativePlayer(helper);
        PanelBlockEntity earlier = placeFromItem(helper, player, NORTH_PANEL);
        PanelBlockEntity later = placePanel(helper, SOUTH_PANEL);
        touch(helper, NORTH_PANEL, new PanelControls.Swatch(StripColours.named("red")));
        touch(helper, SOUTH_PANEL, new PanelControls.Swatch(StripColours.named("blue")));
        tick(helper, earlier);
        tick(helper, later);
        expectShown(helper, RUN.get(2), StripColours.named("blue"), "a later blue panel's own run");
        BlockPos gap = helper.absolutePos(RUN.get(1).below());
        GameTestKit.itemUseOn(player, new ItemStack(Strips.block().asItem()), new BlockHitResult(
            Vec3.atCenterOf(gap).add(0, 0.5, 0), Direction.UP, gap, false));
        tick(helper, earlier);
        tick(helper, later);
        expectRun(helper, StripColours.named("red"), Glow.FULL, "a strip laid joining an earlier red panel's run to a "
            + "later blue panel's, both walked again");
    }

    /**
     * A dye used on a strip no panel lights lays its whole run in that colour, and sneaking only that strip; used on a
     * strip a panel lights, it sets the panel's colour instead, the strips keeping their own; and while redstone's
     * scenes set the panel's colour, it changes neither.
     */
    static void dyesColourRuns(GameTestHelper helper) {
        layRun(helper);
        Player player = GameTestKit.creativePlayer(helper);
        dye(helper, player, RUN.get(1), Mc.item("minecraft:red_dye"), false);
        expectOwn(helper, RUN, StripColours.named("red"), "a run dyed red");
        dye(helper, player, RUN.get(0), Mc.item("minecraft:blue_dye"), true);
        expectOwn(helper, List.of(RUN.get(0)), StripColours.named("blue"), "a strip dyed blue, sneaking");
        expectOwn(helper, RUN.subList(1, RUN.size()), StripColours.named("red"), "the strips beside it");
        PanelBlockEntity panel = placePanel(helper, SOUTH_PANEL);
        tick(helper, panel);
        dye(helper, player, RUN.get(1), Mc.item("minecraft:lime_dye"), false);
        if (panel.setting().colour() != StripColours.named("lime")) {
            throw new IllegalStateException("a strip a panel lights dyed lime, the panel shows " + panel.setting());
        }
        expectOwn(helper, RUN.subList(1, RUN.size()), StripColours.named("red"), "strips a panel lights, dyed");
        touch(helper, SOUTH_PANEL, new PanelControls.Tab(PanelControls.Page.REDSTONE));
        touch(helper, SOUTH_PANEL, new PanelControls.RedstoneTile(RedstoneSetting.SCENES));
        dye(helper, player, RUN.get(1), Mc.item("minecraft:orange_dye"), false);
        if (panel.setting().colour() != StripColours.named("lime")) {
            throw new IllegalStateException("a panel in scenes dyed orange shows " + panel.setting());
        }
        expectOwn(helper, RUN.subList(1, RUN.size()), StripColours.named("red"), "strips of a panel in scenes, dyed");
    }

    /**
     * A change asked from afar, as a computer asks one, is seen at once by what asks and lights the run on the panel's
     * next tick; one for what redstone sets is refused, as a touch on the face is.
     */
    static void takesAChangeAskedFromAfar(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity panel = placePanel(helper, SOUTH_PANEL);
        tick(helper, panel);
        StripColour red = StripColours.named("red");
        if (!panel.ask(new PanelControls.Swatch(red)) || panel.asked().colour() != red) {
            throw new IllegalStateException("a panel asked for red from afar is asked " + panel.asked());
        }
        tick(helper, panel);
        expectRun(helper, red, Glow.FULL, "red asked from afar, the panel ticked");
        touch(helper, SOUTH_PANEL, new PanelControls.Tab(PanelControls.Page.REDSTONE));
        touch(helper, SOUTH_PANEL, new PanelControls.RedstoneTile(RedstoneSetting.DIMMER));
        if (panel.ask(new PanelControls.Sun(Glow.LOW))) {
            throw new IllegalStateException("a dimmer's brightness asked from afar was taken");
        }
    }

    /**
     * A run's own colours asked from afar, as a computer asks them, show strip by strip from the panel out, the strip
     * beside it first, those past them in the colours they were laid in; the own colours touched on the face replace
     * them.
     */
    static void pixelsColourTheRun(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity panel = placePanel(helper, SOUTH_PANEL);
        tick(helper, panel);
        StripColour red = StripColours.named("red");
        StripColour blue = StripColours.named("blue");
        panel.askPixels(RunPixels.of(List.of(red, blue)));
        tick(helper, panel);
        expectShown(helper, RUN.get(2), red, "pixels red then blue, the strip beside the panel");
        expectShown(helper, RUN.get(1), blue, "pixels red then blue, the next strip");
        expectShown(helper, RUN.get(0), StripColours.WARM_WHITE, "pixels red then blue, the strip past them");
        touch(helper, SOUTH_PANEL, new PanelControls.Swatch(null));
        tick(helper, panel);
        expectShown(helper, RUN.get(2), StripColours.WARM_WHITE, "the own colours touched after pixels");
    }

    /**
     * A run linked to a panel from afar, as its item links one sneaking, lights in the panel's colour though it touches
     * none of its sides; linked again by another of its strips, it is handed back; a strip too far off is refused.
     */
    static void linksARunFromAfar(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity panel = placePanel(helper, ALONE);
        touch(helper, ALONE, new PanelControls.Swatch(StripColours.named("red")));
        expectLinked(panel.link(helper.absolutePos(RUN.get(1))), PanelBlockEntity.Linked.LINKED, "a run linked");
        tick(helper, panel);
        expectRun(helper, StripColours.named("red"), Glow.FULL, "a run linked to a red panel from afar");
        expectLinked(panel.link(helper.absolutePos(RUN.get(0))), PanelBlockEntity.Linked.UNLINKED, "linked again");
        tick(helper, panel);
        expectRun(helper, StripColours.WARM_WHITE, Glow.FULL, "a linked run handed back");
        expectLinked(panel.link(helper.absolutePos(new BlockPos(40, 1, 0))), PanelBlockEntity.Linked.TOO_FAR,
            "a strip 40 blocks off");
    }

    /** A run a panel placed before lights already is refused a link to a later panel, which links nothing. */
    static void linkRefusedWhereAnotherLights(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity earlier = placeFromItem(helper, GameTestKit.creativePlayer(helper), NORTH_PANEL);
        tick(helper, earlier);
        PanelBlockEntity later = placePanel(helper, ALONE);
        expectLinked(later.link(helper.absolutePos(RUN.get(1))), PanelBlockEntity.Linked.TAKEN,
            "a run an earlier panel lights, linked to a later one");
        if (!later.links().isEmpty()) {
            throw new IllegalStateException("a refused link is kept: " + later.links());
        }
    }

    /**
     * Places a panel on the floor at a block from its item, as a player facing north and looking down does, so it is
     * marked placed now, before any placed without its item; its panel.
     */
    private static PanelBlockEntity placeFromItem(GameTestHelper helper, Player player, BlockPos at) {
        player.setYRot(FACING_NORTH);
        player.setXRot(LOOKING_DOWN);
        BlockPos below = helper.absolutePos(at.below());
        GameTestKit.itemUseOn(player, new ItemStack(Controllers.block().asItem()), new BlockHitResult(
            Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false));
        return (PanelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(at));
    }

    private static void expectLinked(PanelBlockEntity.Linked linked, PanelBlockEntity.Linked wanted, String when) {
        if (linked != wanted) {
            throw new IllegalStateException(when + ": " + linked + ", not " + wanted);
        }
    }

    /**
     * A panel's item used sneaking on a panel takes its settings, and glints; placed, the panel it makes shows them.
     */
    static void itemCopiesAPanel(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity panel = placePanel(helper, SOUTH_PANEL);
        touch(helper, SOUTH_PANEL, new PanelControls.Swatch(StripColours.named("lime")));
        Player player = GameTestKit.creativePlayer(helper);
        ItemStack item = new ItemStack(Controllers.block().asItem());
        player.setShiftKeyDown(true);
        BlockPos at = helper.absolutePos(SOUTH_PANEL);
        GameTestKit.itemUseOn(player, item, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
        player.setShiftKeyDown(false);
        if (!item.hasFoil()) {
            throw new IllegalStateException("a panel's item used sneaking on a panel does not glint");
        }
        BlockPos floor = helper.absolutePos(ALONE.below());
        GameTestKit.itemUseOn(player, item, new BlockHitResult(Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP,
            floor, false));
        if (!(helper.getLevel().getBlockEntity(floor.above()) instanceof PanelBlockEntity copy)
            || copy.setting().colour() != StripColours.named("lime")) {
            throw new IllegalStateException("a panel placed from a copy of a lime one shows "
                + helper.getLevel().getBlockEntity(floor.above()));
        }
    }

    /**
     * A wide panel placed from its item stands as two halves; the run beside its right half is its own, as clients
     * find it too, lit in the colour touched on its left half, in the mode touched on its right half; its right half's
     * tabs turn that half's page alone; redstone beside its right half is heard; a panel's item used sneaking on its
     * right half copies it; and its right half gone, its left half goes too, handing the run back.
     */
    static void widePanelSharesItsPages(GameTestHelper helper) {
        layRun(helper);
        Player player = GameTestKit.creativePlayer(helper);
        PanelBlockEntity panel = placeWide(helper, player, WIDE_LEFT, WIDE_RIGHT);
        StripColour red = StripColours.named("red");
        touch(helper, WIDE_LEFT, new PanelControls.Swatch(red));
        tick(helper, panel);
        expectRun(helper, red, Glow.FULL, "a wide panel's colours touched red");
        expectLit(helper, panel, RUN, "a wide panel beside the run by its right half");
        touch(helper, WIDE_RIGHT, new PanelControls.ModeTile(Mode.CHASE));
        touch(helper, WIDE_RIGHT, new PanelControls.Tab(PanelControls.Page.REDSTONE));
        if (panel.setting().mode() != Mode.CHASE || panel.secondPage() != PanelControls.Page.REDSTONE
            || panel.page() != PanelControls.Page.COLOURS) {
            throw new IllegalStateException("touched the chase and the redstone tab on a wide panel's right half, it"
                + " is " + panel.setting().mode() + " showing " + panel.page() + " and " + panel.secondPage());
        }
        touch(helper, WIDE_RIGHT, new PanelControls.RedstoneTile(RedstoneSetting.SWITCH));
        helper.setBlock(POWERING_RIGHT, Blocks.REDSTONE_BLOCK);
        tick(helper, panel);
        if (panel.signal() != FULL_SIGNAL) {
            throw new IllegalStateException("a block of redstone beside a wide panel's right half, it hears "
                + panel.signal());
        }
        ItemStack copy = new ItemStack(Controllers.block().asItem());
        player.setShiftKeyDown(true);
        BlockPos right = helper.absolutePos(WIDE_RIGHT);
        GameTestKit.itemUseOn(player, copy, new BlockHitResult(Vec3.atCenterOf(right), Direction.UP, right, false));
        player.setShiftKeyDown(false);
        if (!copy.hasFoil()) {
            throw new IllegalStateException("a panel's item used sneaking on a wide panel's right half copies nothing");
        }
        helper.setBlock(WIDE_RIGHT, Blocks.AIR);
        if (!helper.getBlockState(WIDE_LEFT).isAir()) {
            throw new IllegalStateException("a wide panel's right half broken, its left half stays");
        }
        expectRun(helper, StripColours.WARM_WHITE, Glow.FULL, "a wide panel broken");
    }

    /**
     * A strip laid beside a lone wide panel's right half alone, far from any lit strip, is the panel's to light.
     */
    static void widePanelFindsAStripLaidLater(GameTestHelper helper) {
        layRun(helper);
        Player player = GameTestKit.creativePlayer(helper);
        PanelBlockEntity panel = placeWide(helper, player, LONE_LEFT, LONE_RIGHT);
        StripColour red = StripColours.named("red");
        touch(helper, LONE_LEFT, new PanelControls.Swatch(red));
        tick(helper, panel);
        BlockPos floor = helper.absolutePos(BESIDE_LONE_RIGHT.below());
        GameTestKit.itemUseOn(player, new ItemStack(Strips.block().asItem()), new BlockHitResult(
            Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        tick(helper, panel);
        expectShown(helper, BESIDE_LONE_RIGHT, red, "a strip laid beside a red wide panel's right half alone");
    }

    /**
     * A wide panel broken by a player in creative mode, by either half, goes whole and drops nothing; broken by its
     * right half otherwise, as by a survival player, it goes whole and drops one wide panel.
     */
    static void widePanelGoesWhole(GameTestHelper helper) {
        layRun(helper);
        Player player = GameTestKit.creativePlayer(helper);
        for (BlockPos half : List.of(WIDE_LEFT, WIDE_RIGHT)) {
            placeWide(helper, player, WIDE_LEFT, WIDE_RIGHT);
            breakInCreative(helper, player, half);
            expectDropped(helper, WIDE_LEFT, 0, 0, "a wide panel broken in creative mode by its "
                + half.toShortString());
        }
        placeWide(helper, player, WIDE_LEFT, WIDE_RIGHT);
        helper.getLevel().destroyBlock(helper.absolutePos(WIDE_RIGHT), true);
        expectDropped(helper, WIDE_LEFT, 0, 1, "a wide panel broken by its right half");
    }

    /**
     * A panel and a wide panel each hang on a wall and on a ceiling as on a floor, placed from their items as a player
     * looking at the wall, or up at the ceiling, places them; and each half's face there takes a touch.
     */
    static void panelsHangOnWallsAndCeilings(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 1, 1), new BlockPos(0, 2, 4))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        BlockPos.betweenClosed(new BlockPos(2, 4, 1), new BlockPos(5, 4, 4))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        Player player = GameTestKit.creativePlayer(helper);
        player.setYRot(FACING_WEST);
        player.setXRot(0);
        expectHung(helper, hang(helper, player, PANEL_ON_WALL, Direction.EAST, false), AttachFace.WALL, null);
        expectHung(helper, hang(helper, player, WIDE_ON_WALL, Direction.EAST, true), AttachFace.WALL,
            WIDE_ON_WALL.north());
        player.setYRot(FACING_SOUTH);
        player.setXRot(LOOKING_UP);
        expectHung(helper, hang(helper, player, PANEL_ON_CEILING, Direction.DOWN, false), AttachFace.CEILING, null);
        expectHung(helper, hang(helper, player, WIDE_ON_CEILING, Direction.DOWN, true), AttachFace.CEILING,
            WIDE_ON_CEILING.west());
    }

    /**
     * A panel turned a quarter round any axis, as a contraption turns it, hangs so its face looks out and runs up the
     * ways the turn takes them, however it hung and was turned before: a wheel stopped sideways leaves its face as it
     * was drawn turning, on a wall as on a floor or a ceiling.
     */
    static void panelTurnsRoundAnyAxis(GameTestHelper helper) {
        List<String> wrong = new ArrayList<>();
        for (BlockState state : Controllers.block().getStateDefinition().getPossibleStates()) {
            for (Direction.Axis axis : Direction.Axis.values()) {
                expectTurned(state, side -> side.getClockWise(axis), wrong);
            }
        }
        if (!wrong.isEmpty()) {
            throw new IllegalStateException(wrong.size() + " panels turned a quarter hang otherwise, as "
                + wrong.get(0));
        }
    }

    /** Notes a panel's state that, turned, does not face and run the ways the turn takes its face's. */
    private static void expectTurned(BlockState state, UnaryOperator<Direction> turn, List<String> wrong) {
        PanelFace before = PanelFace.of(state);
        PanelFace after = PanelFace.of(PanelFace.turned(state, turn));
        if (after.out() != turn.apply(before.out()) || after.up() != turn.apply(before.up())) {
            wrong.add(state + " to " + after);
        }
    }

    /**
     * Places a panel, or a wide panel, at a block from its item, used on the face of the block it hangs on that looks
     * toward it; where it stands.
     */
    private static BlockPos hang(GameTestHelper helper, Player player, BlockPos at, Direction toward, boolean wide) {
        BlockPos holder = helper.absolutePos(at.relative(toward.getOpposite()));
        Vec3 face = Vec3.atCenterOf(holder).add(toward.getStepX() * 0.5, toward.getStepY() * 0.5,
            toward.getStepZ() * 0.5);
        ItemStack item = new ItemStack(wide ? Mc.item("glowline:led_panel_wide") : Controllers.block().asItem());
        GameTestKit.itemUseOn(player, item, new BlockHitResult(face, toward, holder, false));
        return at;
    }

    /**
     * Fails unless a panel hangs at a block so, a wide one with its right half at the block given (or a single one, at
     * none), and unless a touch on its colours, and on a wide one's right half its modes, sets it so.
     */
    private static void expectHung(GameTestHelper helper, BlockPos at, AttachFace face, @Nullable BlockPos right) {
        BlockState state = helper.getBlockState(at);
        PanelPart part = right == null ? PanelPart.SINGLE : PanelPart.LEFT;
        if (!state.is(Controllers.block()) || state.getValue(FaceAttachedHorizontalDirectionalBlock.FACE) != face
            || state.getValue(PanelBlock.PART) != part) {
            throw new IllegalStateException("a panel hung on a " + face + ", " + at.toShortString() + " holds "
                + state);
        }
        PanelBlockEntity panel = (PanelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(at));
        StripColour lime = StripColours.named("lime");
        touch(helper, at, new PanelControls.Swatch(lime));
        if (right != null) {
            expectPart(helper, right, PanelPart.RIGHT);
            touch(helper, right, new PanelControls.ModeTile(Mode.SPARKLE));
        }
        Mode mode = right == null ? Mode.STILL : Mode.SPARKLE;
        if (panel.setting().colour() != lime || panel.setting().mode() != mode) {
            throw new IllegalStateException("a panel hung on a " + face + " at " + at.toShortString()
                + ", touched lime" + (right == null ? "" : " and sparkle") + ", is " + panel.setting());
        }
    }

    /** A panel broken drops itself, and nothing more: never a wide panel as well. */
    static void panelDropsItself(GameTestHelper helper) {
        layRun(helper);
        placePanel(helper, ALONE);
        helper.getLevel().destroyBlock(helper.absolutePos(ALONE), true);
        expectDropped(helper, ALONE, 1, 0, "a panel broken");
    }

    /**
     * Hung in water, a panel lies under it, as a sign does, and each half of a wide panel lies under water as its own
     * block holds it; water poured on a dry panel lies round it; and when the floor holding a panel under water goes,
     * the panel drops itself and its water stays where it was.
     */
    static void panelLiesUnderWater(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(5, 0, 5))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        helper.setBlock(PANEL_IN_WATER, Blocks.WATER);
        helper.setBlock(WIDE_IN_WATER, Blocks.WATER);
        Player player = GameTestKit.creativePlayer(helper);
        player.setYRot(FACING_SOUTH);
        player.setXRot(LOOKING_DOWN);
        expectUnderWater(helper, hang(helper, player, PANEL_IN_WATER, Direction.UP, false), true, "hung in water");
        expectUnderWater(helper, hang(helper, player, DRY_PANEL, Direction.UP, false), false, "hung dry");
        expectUnderWater(helper, hang(helper, player, WIDE_IN_WATER, Direction.UP, true), true,
            "a wide panel's left half hung in water");
        expectUnderWater(helper, WIDE_IN_WATER.west(), false, "a wide panel's right half hung dry beside it");
        BlockPos poured = helper.absolutePos(DRY_PANEL);
        BlockState dry = helper.getLevel().getBlockState(poured);
        ((PanelBlock) dry.getBlock()).placeLiquid(helper.getLevel(), poured, dry, Fluids.WATER.getSource(false));
        expectUnderWater(helper, DRY_PANEL, true, "with water poured on it");
        helper.setBlock(PANEL_IN_WATER.below(), Blocks.AIR);
        if (!helper.getBlockState(PANEL_IN_WATER).is(Blocks.WATER)) {
            throw new IllegalStateException("a panel under water, its floor gone, left "
                + helper.getBlockState(PANEL_IN_WATER));
        }
        expectDropped(helper, PANEL_IN_WATER, 1, 0, "a panel under water, its floor gone");
    }

    /**
     * Water round a panel flows as round a sign: a panel under water, any water tick already due there cleared (one
     * can be left from an earlier test or run), told of a change beside it has its water flow on;
     * water flowing from a source beside a dry panel goes round it, leaving it hung; and a wide panel under water
     * broken by its right half in creative mode leaves its water at both halves.
     */
    static void panelUnderWaterFlowsOn(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(5, 0, 5))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        helper.setBlock(PANEL_SET_IN_WATER, onFloor().setValue(PanelBlock.WATERLOGGED, true));
        BlockPos underWater = helper.absolutePos(PANEL_SET_IN_WATER);
        helper.getLevel().getFluidTicks().clearArea(new BoundingBox(underWater));
        boolean flowingBefore = helper.getLevel().getFluidTicks().hasScheduledTick(underWater, Fluids.WATER);
        helper.setBlock(BESIDE_SET_IN_WATER, Blocks.STONE);
        if (flowingBefore || !helper.getLevel().getFluidTicks().hasScheduledTick(underWater, Fluids.WATER)) {
            throw new IllegalStateException("a panel under water, told of a change beside it, has its water flow on "
                + (flowingBefore ? "before the change" : "not at all"));
        }
        helper.setBlock(DRY_PANEL, onFloor());
        helper.setBlock(SOURCE_BESIDE_DRY, Blocks.WATER);
        GameTestKit.tickFluid(helper, SOURCE_BESIDE_DRY);
        expectUnderWater(helper, DRY_PANEL, false, "dry, with water flowing from a source beside it");
        helper.setBlock(WIDE_IN_WATER, Blocks.WATER);
        helper.setBlock(WIDE_IN_WATER.west(), Blocks.WATER);
        Player player = GameTestKit.creativePlayer(helper);
        player.setYRot(FACING_SOUTH);
        player.setXRot(LOOKING_DOWN);
        hang(helper, player, WIDE_IN_WATER, Direction.UP, true);
        BlockPos right = helper.absolutePos(WIDE_IN_WATER.west());
        BlockState rightHalf = helper.getLevel().getBlockState(right);
        rightHalf.getBlock().playerWillDestroy(helper.getLevel(), right, rightHalf, player);
        helper.getLevel().removeBlock(right, false);
        for (BlockPos half : List.of(WIDE_IN_WATER, WIDE_IN_WATER.west())) {
            if (!helper.getBlockState(half).is(Blocks.WATER)) {
                throw new IllegalStateException("a wide panel under water broken in creative mode by its right half "
                    + "left " + helper.getBlockState(half) + " at " + half.toShortString());
            }
        }
    }

    /** A panel's state on the floor, facing north, dry. */
    private static BlockState onFloor() {
        return Controllers.block().defaultBlockState()
            .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.FLOOR)
            .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, Direction.NORTH);
    }

    /** Fails unless a panel hangs at a block, under water or not as wanted, saying when. */
    private static void expectUnderWater(GameTestHelper helper, BlockPos at, boolean wanted, String when) {
        BlockState state = helper.getBlockState(at);
        if (!state.is(Controllers.block()) || state.getValue(PanelBlock.WATERLOGGED) != wanted
            || state.getFluidState().is(Fluids.WATER) != wanted) {
            throw new IllegalStateException("a panel " + when + ", " + at.toShortString() + " holds " + state
                + (wanted ? ", not under water" : ", under water"));
        }
    }

    /**
     * Places a wide panel from its item, its left half at a block, as a player facing south and looking down does, its
     * right half then the block west of it; its left half's panel.
     */
    private static PanelBlockEntity placeWide(GameTestHelper helper, Player player, BlockPos left, BlockPos right) {
        player.setYRot(FACING_SOUTH);
        player.setXRot(LOOKING_DOWN);
        BlockPos floor = helper.absolutePos(left.below());
        GameTestKit.itemUseOn(player, new ItemStack(Mc.item("glowline:led_panel_wide")), new BlockHitResult(
            Vec3.atCenterOf(floor).add(0, 0.5, 0), Direction.UP, floor, false));
        expectPart(helper, left, PanelPart.LEFT);
        expectPart(helper, right, PanelPart.RIGHT);
        return (PanelBlockEntity) helper.getLevel().getBlockEntity(helper.absolutePos(left));
    }

    /** Breaks a wide panel's half as a player in creative mode does: told it is about to break, then removed. */
    private static void breakInCreative(GameTestHelper helper, Player player, BlockPos half) {
        BlockPos at = helper.absolutePos(half);
        BlockState state = helper.getLevel().getBlockState(at);
        state.getBlock().playerWillDestroy(helper.getLevel(), at, state, player);
        helper.getLevel().removeBlock(at, false);
        if (!helper.getBlockState(WIDE_LEFT).isAir() || !helper.getBlockState(WIDE_RIGHT).isAir()) {
            throw new IllegalStateException("a wide panel broken in creative mode by " + half.toShortString()
                + " leaves a half behind");
        }
    }

    /**
     * Fails unless so many panels and so many wide panels lie dropped round a block, saying when, and where any lies;
     * then clears them away.
     */
    private static void expectDropped(GameTestHelper helper, BlockPos around, int panels, int widePanels,
        String when) {
        List<ItemEntity> dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, AABB.ofSize(
            Vec3.atCenterOf(helper.absolutePos(around)), DROP_REACH, DROP_REACH, DROP_REACH));
        int single = count(dropped, Controllers.block().asItem());
        int wide = count(dropped, Mc.item("glowline:led_panel_wide"));
        String where = dropped.stream().map(item -> item.getItem() + " at "
            + helper.relativePos(item.blockPosition()).toShortString()).collect(Collectors.joining("; "));
        dropped.forEach(Entity::discard);
        if (single != panels || wide != widePanels) {
            throw new IllegalStateException(when + ", dropped " + where + ": not " + panels + " panels and "
                + widePanels + " wide panels");
        }
    }

    /** How many of an item lie among those dropped. */
    private static int count(List<ItemEntity> dropped, Item item) {
        return dropped.stream().filter(entity -> entity.getItem().is(item))
            .mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    private static void expectPart(GameTestHelper helper, BlockPos at, PanelPart part) {
        BlockState state = helper.getBlockState(at);
        if (!state.is(Controllers.block()) || state.getValue(PanelBlock.PART) != part) {
            throw new IllegalStateException("a wide panel placed, " + at.toShortString() + " holds " + state);
        }
    }

    /** Fails unless the strip at a block shows a colour, saying when. */
    private static void expectShown(GameTestHelper helper, BlockPos at, StripColour colour, String when) {
        StripColour shown = StripBlockEntity.shownOf(helper.getLevel().getBlockEntity(helper.absolutePos(at)));
        if (shown != colour) {
            throw new IllegalStateException(when + ", the strip at " + at.toShortString() + " shows " + shown.name());
        }
    }

    /** Uses a dye on the strip at a block, as a player does, sneaking or not. */
    private static void dye(GameTestHelper helper, Player player, BlockPos at, Item dye, boolean sneaking) {
        player.setShiftKeyDown(sneaking);
        BlockPos absolute = helper.absolutePos(at);
        GameTestKit.useOn(helper, player, new ItemStack(dye), new BlockHitResult(Vec3.atCenterOf(absolute),
            Direction.UP, absolute, false));
        player.setShiftKeyDown(false);
    }

    /** Fails unless each strip at the blocks given was laid in a colour, saying when. */
    private static void expectOwn(GameTestHelper helper, List<BlockPos> strips, StripColour colour, String when) {
        for (BlockPos at : strips) {
            StripColour own = StripBlockEntity.colourOf(helper.getLevel().getBlockEntity(helper.absolutePos(at)));
            if (own != colour) {
                throw new IllegalStateException(when + ", the strip at " + at.toShortString() + " is " + own.name());
            }
        }
    }

    /** A panel touching no strip says so: its lamp shows a strip with a gap. */
    static void saysWhenItTouchesNoRun(GameTestHelper helper) {
        layRun(helper);
        PanelBlockEntity alone = placePanel(helper, ALONE);
        tick(helper, alone);
        expectStatus(alone, PanelStatus.NO_RUN, "a panel touching no strip");
    }

    /** Fails unless a panel says a status, its lamp showing it, saying which panel. */
    static void expectStatus(PanelBlockEntity panel, PanelStatus status, String which) {
        if (panel.status() != status) {
            throw new IllegalStateException(which + " says " + panel.status() + ", not " + status);
        }
    }

    /** Lays the run on a stone floor, the strips warm white. */
    static void layRun(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(5, 0, 5))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        BlockState strip = Strips.block().defaultBlockState();
        RUN.forEach(at -> helper.setBlock(at, strip));
    }

    /** Places a panel on the floor at a block, facing north, as a player facing north would. */
    static PanelBlockEntity placePanel(GameTestHelper helper, BlockPos at) {
        helper.setBlock(at, onFloor());
        if (!(helper.getLevel().getBlockEntity(helper.absolutePos(at)) instanceof PanelBlockEntity entity)) {
            throw new IllegalStateException("a panel placed has no block entity");
        }
        return entity;
    }

    /** Touches the tile of a control on the face of the panel at a block, as a player with nothing in hand does. */
    static void touch(GameTestHelper helper, BlockPos at, PanelControls.Control control) {
        BlockState state = helper.getBlockState(at);
        PanelPart part = state.getValue(PanelBlock.PART);
        BlockPos controller = part == PanelPart.RIGHT ? PanelBlock.partner(state, helper.absolutePos(at))
            : helper.absolutePos(at);
        PanelBlockEntity panel = (PanelBlockEntity) helper.getLevel().getBlockEntity(controller);
        PanelControls.Page page = part == PanelPart.RIGHT ? panel.secondPage() : panel.page();
        int tile = PanelControls.controls(page, part).indexOf(control);
        if (tile < 0) {
            throw new IllegalStateException(control + " is not on the " + part + " panel's page " + page);
        }
        PanelTiles.Tile on = PanelControls.layout(page, part).get(tile);
        PanelFace face = PanelFace.of(state);
        Vector3f point = face.frame().transformPosition((float) on.middleX(), (float) on.middleY(), 0, new Vector3f());
        BlockPos absolute = helper.absolutePos(at);
        Vec3 hit = Vec3.atLowerCornerOf(absolute).add(point.x, point.y, point.z);
        GameTestKit.use(helper, GameTestKit.creativePlayer(helper), new BlockHitResult(hit, face.out(), absolute,
            false));
    }

    /** Ticks a panel enough to light its run and set its glow. */
    static void tick(GameTestHelper helper, PanelBlockEntity panel) {
        for (int tick = 0; tick < TICKS; tick++) {
            panel.serverTick(helper.getLevel());
        }
    }

    /** Fails unless every strip of the run shows a colour and glows so, saying when. */
    static void expectRun(GameTestHelper helper, StripColour colour, Glow glow, String when) {
        expectStrips(helper, RUN, colour, glow, when);
    }

    /** Fails unless every strip of either kind at the blocks given shows a colour and glows so, saying when. */
    static void expectStrips(GameTestHelper helper, List<BlockPos> strips, StripColour colour, Glow glow,
        String when) {
        for (BlockPos at : strips) {
            StripColour shown = StripBlockEntity.shownOf(helper.getLevel().getBlockEntity(helper.absolutePos(at)));
            Glow glowing = helper.getBlockState(at).getValue(StripStates.GLOW);
            if (shown != colour || glowing != glow) {
                throw new IllegalStateException(when + ", the strip at " + at.toShortString() + " shows "
                    + shown.name() + " glowing " + glowing + ", not " + colour.name() + " glowing " + glow);
            }
        }
    }
}

package dev.glowline.gametest;

import dev.glowline.strip.StripBlock;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.EndKind;
import dev.glowline.strip.rules.Glow;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The strip's GameTests beside its scenarios: what a strip is as a block, whatever way it was laid. */
final class StripGameTests {
    /** Where on a floor block's top a strip is laid from: its middle, in the block's fractions. */
    private static final double[] TOP = {0.5, 1, 0.5};
    /**
     * Where the cube of stone a strip is turned in stands on the site, with room on every side for it turned or
     * mirrored, and the strip's place in it: its middle, which turning goes round.
     */
    private static final BlockPos TURNED_AT = new BlockPos(4, 1, 4);
    private static final BlockPos MIDDLE = new BlockPos(1, 1, 1);

    private StripGameTests() {
    }

    /**
     * How many block states a strip has: its frozen paths, each end's kind, under water or not, and its glow. More
     * would cost memory on 1.20.1 and 1.21.1 without FerriteCore (see {@link StripStates}), so one added fails here
     * first.
     */
    private static final int STATES = StripPath.ALL.size() * 3 * 3 * 2 * Glow.values().length;

    /**
     * A strip gives off the light its glow says, none when dark; laid, it glows full, as every strip did before it had
     * a glow; and it has no more states than counted.
     */
    static void glowsAsItsStateSays(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 0, 1);
        helper.setBlock(floor, Blocks.STONE);
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(floor, Direction.UP, TOP, 180, 40, false));
        BlockState laid = helper.getBlockState(floor.above());
        if (laid.getValue(StripStates.GLOW) != Glow.FULL) {
            throw new IllegalStateException("a strip is laid glowing " + laid.getValue(StripStates.GLOW));
        }
        for (Glow glow : Glow.values()) {
            int light = laid.setValue(StripStates.GLOW, glow).getLightEmission();
            if (light != glow.light()) {
                throw new IllegalStateException("a strip glowing " + glow + " gives off light " + light);
            }
        }
        int states = Strips.block().getStateDefinition().getPossibleStates().size();
        if (states != STATES) {
            throw new IllegalStateException("a strip has " + states + " block states, not " + STATES);
        }
    }

    /**
     * Redstone dust used on a strip makes it its own indicator: dark while the block it lies on is unpowered, glowing
     * full while powered and its neighbours hear of it (as a lever on that block tells them); dust used again makes it
     * an ordinary strip, glowing full.
     */
    static void indicatorFollowsItsHolder(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 0, 1);
        BlockPos power = new BlockPos(2, 0, 1);
        helper.setBlock(floor, Blocks.STONE);
        Player player = GameTestKit.creativePlayer(helper);
        ScenarioGameTest.lay(helper, player, new Scenario.Lay(floor, Direction.UP, TOP, 180, 40, false));
        BlockPos strip = floor.above();
        dust(helper, player, strip);
        expectGlow(helper, strip, Glow.DARK, "an indicator on an unpowered block");
        helper.setBlock(power, Blocks.REDSTONE_BLOCK);
        helper.getLevel().updateNeighborsAt(helper.absolutePos(floor), Blocks.STONE);
        expectGlow(helper, strip, Glow.FULL, "an indicator on a powered block");
        helper.setBlock(power, Blocks.AIR);
        helper.getLevel().updateNeighborsAt(helper.absolutePos(floor), Blocks.STONE);
        expectGlow(helper, strip, Glow.DARK, "an indicator whose block lost its power");
        dust(helper, player, strip);
        expectGlow(helper, strip, Glow.FULL, "a strip dusted again");
    }

    /** Uses redstone dust on the strip at a block, as a player does. */
    private static void dust(GameTestHelper helper, Player player, BlockPos at) {
        BlockPos absolute = helper.absolutePos(at);
        GameTestKit.useOn(helper, player, new ItemStack(Items.REDSTONE), new BlockHitResult(Vec3.atCenterOf(absolute),
            Direction.UP, absolute, false));
    }

    private static void expectGlow(GameTestHelper helper, BlockPos at, Glow glow, String when) {
        Glow now = helper.getBlockState(at).getValue(StripStates.GLOW);
        if (now != glow) {
            throw new IllegalStateException(when + ", the strip glows " + now + ", not " + glow);
        }
    }

    /** A strip is walked over and through as rails are, nothing bumping into it, yet keeps its outline to aim at. */
    static void walkedThrough(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 0, 1);
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(floor.above(), Strips.block().defaultBlockState());
        BlockState strip = helper.getBlockState(floor.above());
        BlockPos at = helper.absolutePos(floor.above());
        if (!strip.getCollisionShape(helper.getLevel(), at).isEmpty()) {
            throw new IllegalStateException("a strip is bumped into, where rails are walked through");
        }
        if (strip.getShape(helper.getLevel(), at).isEmpty()) {
            throw new IllegalStateException("a strip has no outline to aim at and break");
        }
    }

    /** When the floor holding a strip goes, the strip goes too and gives one strip back. */
    static void goesWithItsHolder(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 0, 1);
        helper.setBlock(floor, Blocks.STONE);
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(floor, Direction.UP, TOP, 180, 40, false));
        helper.setBlock(floor, Blocks.AIR);
        if (!helper.getBlockState(floor.above()).isAir()) {
            throw new IllegalStateException("a strip, its floor gone, left " + helper.getBlockState(floor.above()));
        }
        helper.assertItemEntityCountIs(Strips.item(), floor.above(), 2, 1);
    }

    /**
     * Laid in water a strip lies under it, as a rail does; and when the floor holding it goes, it gives one strip back
     * and the water stays where it was.
     */
    static void liesUnderWater(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 0, 1);
        BlockPos pool = floor.above();
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(pool, Blocks.WATER);
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(floor, Direction.UP, TOP, 180, 40, false));
        BlockState laid = helper.getBlockState(pool);
        if (!laid.is(Strips.block()) || !laid.getValue(StripStates.WATERLOGGED)) {
            throw new IllegalStateException("a strip laid in water does not lie under it: " + laid);
        }
        helper.setBlock(floor, Blocks.AIR);
        if (!helper.getBlockState(pool).is(Blocks.WATER)) {
            throw new IllegalStateException("a strip in water, its floor gone, left " + helper.getBlockState(pool));
        }
        helper.assertItemEntityCountIs(Strips.item(), pool, 2, 1);
    }

    /**
     * A strip laid from a red strip's item is red, and stays red when an undyed strip laid beside its end turns it to
     * join; the undyed one is warm white.
     */
    static void keepsItsColour(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 0, 1);
        BlockPos laid = floor.above();
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(floor.east(), Blocks.STONE);
        Player player = GameTestKit.creativePlayer(helper);
        ScenarioGameTest.lay(helper, player, new Scenario.Lay(floor, Direction.UP, TOP, 180, 40, false),
            Strips.item(StripColours.named("red")));
        int laidPath = StripStates.path(helper.getBlockState(laid)).number();
        ScenarioGameTest.lay(helper, player, new Scenario.Lay(floor.east(), Direction.UP, TOP, 90, 40, false));
        if (StripStates.path(helper.getBlockState(laid)).number() == laidPath) {
            throw new IllegalStateException("a strip laid beside a lone strip's end did not turn it");
        }
        String colours = colourAt(helper, laid).name() + ", " + colourAt(helper, laid.east()).name();
        if (!colours.equals("red, warm_white")) {
            throw new IllegalStateException("a red strip turned by an undyed one laid beside it, and that one: "
                + colours);
        }
    }

    /** A red strip middle-clicked picks a red strip, and broken drops one. */
    static void dropsItsColour(GameTestHelper helper) {
        Item redStrip = Strips.item(StripColours.named("red"));
        BlockPos floor = new BlockPos(1, 0, 1);
        BlockPos laid = floor.above();
        helper.setBlock(floor, Blocks.STONE);
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(floor, Direction.UP, TOP, 180, 40, false), redStrip);
        if (GameTestKit.picked(helper, laid).getItem() != redStrip) {
            throw new IllegalStateException("a red strip picked gives " + GameTestKit.picked(helper, laid));
        }
        helper.getLevel().destroyBlock(helper.absolutePos(laid), true);
        helper.assertItemEntityCountIs(redStrip, laid, 1, 1);
    }

    /**
     * Placed in a structure turned or mirrored, as schematics and contraptions place it, a strip turns with it and each
     * end keeps its kind wherever it now lies: the end cut stays cut, the end filling a corner stays round. The strip
     * is one whose ends some turn swaps, first for second, so the kinds must move with them.
     */
    static void keepsItsEndsWhenTurned(GameTestHelper helper) {
        StripPath path = StripPath.ALL.stream().filter(StripGameTests::swappedBySomeTurn).findFirst().orElseThrow();
        BlockState strip = Strips.block().defaultBlockState().setValue(StripStates.PATH, path.number())
            .setValue(StripStates.FIRST_END, EndKind.CUT).setValue(StripStates.SECOND_END, EndKind.ROUND);
        CompoundTag saved = walledIn(helper, strip);
        List<String> wrong = turnings().stream().map(turning -> placedOtherwise(helper, saved, turning, path))
            .filter(Objects::nonNull).toList();
        if (!wrong.isEmpty()) {
            throw new IllegalStateException("a strip turned with its structure lost its ends' kinds: " + wrong);
        }
    }

    /** Whether turning or mirroring a path makes its first end, turned, its second. */
    private static boolean swappedBySomeTurn(StripPath path) {
        return turnings().stream().map(Turning::turn)
            .anyMatch(turn -> !path.turned(turn).first().equals(path.first().turned(turn)));
    }

    /** A way a structure is placed, turned or mirrored round its middle, and where that takes each side of a block. */
    record Turning(StructurePlaceSettings settings, UnaryOperator<Direction> turn) {
        /** The turning, as a failure names it. */
        @Override
        public String toString() {
            return settings.getRotation() + "/" + settings.getMirror();
        }
    }

    /** Every way a structure is placed turned round its middle, or mirrored. */
    static List<Turning> turnings() {
        List<Turning> turnings = new ArrayList<>();
        Arrays.stream(Rotation.values()).forEach(rotation -> turnings.add(new Turning(
            new StructurePlaceSettings().setRotation(rotation).setRotationPivot(MIDDLE), rotation::rotate)));
        Arrays.stream(Mirror.values()).forEach(mirror -> turnings.add(new Turning(
            new StructurePlaceSettings().setMirror(mirror).setRotationPivot(MIDDLE), mirror::mirror)));
        return turnings;
    }

    /**
     * A strip of either kind in the middle of a cube of stone, every face held, saved as a structure; the site cleared
     * after.
     */
    static CompoundTag walledIn(GameTestHelper helper, BlockState strip) {
        BlockPos.betweenClosed(TURNED_AT, TURNED_AT.offset(2, 2, 2))
            .forEach(at -> helper.setBlock(at.immutable(), Blocks.STONE));
        helper.setBlock(TURNED_AT.offset(MIDDLE), strip);
        CompoundTag saved = GameTestKit.saveStructure(helper, TURNED_AT, new BlockPos(3, 3, 3));
        GlowlineTests.clearSite(helper);
        return saved;
    }

    /** Places the walled-in strip turned as a turning says; the state of the block it then lies in. */
    static BlockState placedTurned(GameTestHelper helper, CompoundTag saved, Turning turning) {
        GlowlineTests.clearSite(helper);
        GameTestKit.placeStructure(helper, saved, TURNED_AT, turning.settings());
        return helper.getBlockState(TURNED_AT.offset(StructureTemplate.calculateRelativePosition(turning.settings(),
            MIDDLE)));
    }

    /**
     * Places the walled-in strip turned as a turning says, and says how it lies otherwise than its path and its ends'
     * kinds turned the same way; nothing when it lies so.
     */
    @Nullable
    private static String placedOtherwise(GameTestHelper helper, CompoundTag saved, Turning turning, StripPath path) {
        BlockState placed = placedTurned(helper, saved, turning);
        if (!placed.is(Strips.block())) {
            return turning + ": no strip";
        }
        UnaryOperator<Direction> turn = turning.turn();
        Strip strip = StripStates.strip(placed);
        boolean kept = strip.path().equals(path.turned(turn)) && strip.cuts().equals(List.of(path.first().turned(turn)))
            && strip.wraps().equals(List.of(path.second().turned(turn)));
        return kept ? null : turning + ": " + strip;
    }

    /** The colour of the strip in a block of the site, by its block entity. */
    private static StripColour colourAt(GameTestHelper helper, BlockPos at) {
        return StripBlockEntity.colourOf(helper.getLevel().getBlockEntity(helper.absolutePos(at)));
    }

    /** A face with no sturdy middle holds no strip: laid against a fence's side, none is laid. */
    static void refusedWhereNothingHolds(GameTestHelper helper) {
        BlockPos fence = new BlockPos(2, 1, 2);
        helper.setBlock(fence, Blocks.OAK_FENCE);
        double[] side = {0.375, 0.5, 0.5};
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(fence, Direction.WEST, side, -90, 0, false));
        if (helper.getBlockState(fence.west()).getBlock() instanceof StripBlock) {
            throw new IllegalStateException("a strip was laid against a fence's side, which cannot hold it");
        }
    }
}

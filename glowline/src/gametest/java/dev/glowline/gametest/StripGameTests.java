package dev.glowline.gametest;

import dev.glowline.strip.LedStripBlock;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** The strip's GameTests beside its scenarios: what a strip is as a block, whatever way it was laid. */
final class StripGameTests {
    /** Where on a floor block's top a strip is laid from: its middle, in the block's fractions. */
    private static final double[] TOP = {0.5, 1, 0.5};

    private StripGameTests() {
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

    /**
     * Laid in water a strip lies under it, as a rail does; and when the floor holding it goes, the water stays where
     * the strip was.
     */
    static void liesUnderWater(GameTestHelper helper) {
        BlockPos floor = new BlockPos(1, 0, 1);
        BlockPos pool = floor.above();
        helper.setBlock(floor, Blocks.STONE);
        helper.setBlock(pool, Blocks.WATER);
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(floor, Direction.UP, TOP, 180, 40, false));
        BlockState laid = helper.getBlockState(pool);
        if (!(laid.getBlock() instanceof LedStripBlock) || !laid.getValue(StripStates.WATERLOGGED)) {
            throw new IllegalStateException("a strip laid in water does not lie under it: " + laid);
        }
        helper.setBlock(floor, Blocks.AIR);
        if (!helper.getBlockState(pool).is(Blocks.WATER)) {
            throw new IllegalStateException("a strip in water, its floor gone, left " + helper.getBlockState(pool));
        }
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
        helper.assertItemEntityPresent(redStrip, laid, 1);
        AABB site = new AABB(helper.absolutePos(laid)).inflate(2);
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, site).forEach(Entity::discard);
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
        if (helper.getBlockState(fence.west()).getBlock() instanceof LedStripBlock) {
            throw new IllegalStateException("a strip was laid against a fence's side, which cannot hold it");
        }
    }
}

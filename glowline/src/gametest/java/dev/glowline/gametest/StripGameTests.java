package dev.glowline.gametest;

import dev.glowline.strip.LedStripBlock;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The strip's GameTests beside its scenarios: what a strip is as a block, whatever way it was laid. */
final class StripGameTests {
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
        double[] top = {0.5, 1, 0.5};
        ScenarioGameTest.lay(helper, GameTestKit.creativePlayer(helper),
            new Scenario.Lay(floor, Direction.UP, top, 180, 40, false));
        BlockState laid = helper.getBlockState(pool);
        if (!(laid.getBlock() instanceof LedStripBlock) || !laid.getValue(StripStates.WATERLOGGED)) {
            throw new IllegalStateException("a strip laid in water does not lie under it: " + laid);
        }
        helper.setBlock(floor, Blocks.AIR);
        if (!helper.getBlockState(pool).is(Blocks.WATER)) {
            throw new IllegalStateException("a strip in water, its floor gone, left " + helper.getBlockState(pool));
        }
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

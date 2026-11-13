package dev.glowline.gametest;

import dev.glowline.strip.LedStripBlock;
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

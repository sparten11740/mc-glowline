package dev.glowline.gametest;

import dev.glowline.mc.Mc;
import dev.glowline.strip.LedStripBlock;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.Strips;
import dev.glowline.strip.rules.Strip;
import java.util.List;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Plays every scenario through the game itself, one after another on a cleared site: blocks set and broken as the
 * game sets and breaks them, strips laid as a player lays them, clicking a face with a strip in hand, and shears used
 * on strips as a player uses them.
 */
final class ScenarioGameTest {
    private ScenarioGameTest() {
    }

    /** Plays every scenario, and fails saying each expectation any of them missed. */
    static void playAll(GameTestHelper helper) {
        List<String> missed = Scenario.all().stream().flatMap(scenario -> play(helper, scenario).stream()).toList();
        if (!missed.isEmpty()) {
            throw new IllegalStateException(String.join("\n", missed));
        }
    }

    /** Plays one scenario on a cleared site; what it missed, each named by the scenario. */
    private static List<String> play(GameTestHelper helper, Scenario scenario) {
        GlowlineTests.clearSite(helper);
        InGame inGame = new InGame(helper, GameTestKit.creativePlayer(helper));
        scenario.steps().forEach(step -> step.playOn(inGame));
        return scenario.expectations().stream().map(expected -> expected.missed(stripAt(helper, expected.at())))
            .filter(Objects::nonNull).map(missed -> scenario.name() + ": " + missed).toList();
    }

    /** Plays a scenario's steps through the game, as a make-believe player on the site. */
    private record InGame(GameTestHelper helper, Player player) implements Scenario.StepPlayer {
        @Override
        public void fill(Scenario.Fill fill) {
            BlockState block = Mc.block(fill.block()).defaultBlockState();
            BlockPos.betweenClosed(fill.from(), fill.to()).forEach(at -> helper.setBlock(at.immutable(), block));
        }

        @Override
        public void breakBlock(Scenario.Break broken) {
            helper.getLevel().destroyBlock(helper.absolutePos(broken.at()), false);
        }

        @Override
        public void lay(Scenario.Lay lay) {
            ScenarioGameTest.lay(helper, player, lay);
        }

        @Override
        public void shear(Scenario.Shear shear) {
            ScenarioGameTest.shear(helper, player, shear);
        }
    }

    /** Lays a strip as a player does: facing and looking as the step says, clicking a face with a strip in hand. */
    static void lay(GameTestHelper helper, Player player, Scenario.Lay lay) {
        lay(helper, player, lay, Strips.item());
    }

    /** Lays a strip as a player does, as {@link #lay(GameTestHelper, Player, Scenario.Lay)}, from a strip's item. */
    static void lay(GameTestHelper helper, Player player, Scenario.Lay lay, Item item) {
        player.setYRot(lay.yaw());
        player.setXRot(lay.pitch());
        player.setShiftKeyDown(lay.sneak());
        ItemStack strip = new ItemStack(item);
        player.setItemInHand(InteractionHand.MAIN_HAND, strip);
        BlockPos click = helper.absolutePos(lay.click());
        Vec3 point = Vec3.atLowerCornerOf(click).add(lay.hit()[0], lay.hit()[1], lay.hit()[2]);
        BlockHitResult hit = new BlockHitResult(point, lay.face(), click, false);
        strip.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    /** Uses shears on a strip as a player does, clicking it at the step's point. */
    private static void shear(GameTestHelper helper, Player player, Scenario.Shear shear) {
        BlockPos at = helper.absolutePos(shear.at());
        Vec3 point = Vec3.atLowerCornerOf(at).add(shear.hit()[0], shear.hit()[1], shear.hit()[2]);
        BlockHitResult hit = new BlockHitResult(point, Direction.UP, at, false);
        GameTestKit.useOn(helper, player, new ItemStack(Items.SHEARS), hit);
    }

    /** The strip lying in a block of the site, or nothing. */
    @Nullable
    private static Strip stripAt(GameTestHelper helper, BlockPos at) {
        BlockState state = helper.getBlockState(at);
        return state.getBlock() instanceof LedStripBlock ? StripStates.strip(state) : null;
    }
}

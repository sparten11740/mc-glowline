package dev.glowline.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
//? if >=1.21.5
/*import net.minecraft.network.chat.Component;*/
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
//? if >=1.21.1
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The GameTest helper's calls that differ between Minecraft versions, so the tests themselves never branch on one. */
final class GameTestKit {
    private GameTestKit() {
    }

    /** A make-believe player in creative mode, on the test's level, as a test lays strips with. */
    static Player creativePlayer(GameTestHelper helper) {
        //? if >=1.21.1 {
        return helper.makeMockPlayer(GameType.CREATIVE);
        //?} else
        /*return helper.makeMockPlayer();*/
    }

    /** Uses an item on a block as a player clicking it does, the block's own use of the item first. */
    static void useOn(GameTestHelper helper, Player player, ItemStack stack, BlockHitResult hit) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockState state = helper.getLevel().getBlockState(hit.getBlockPos());
        //? if >=1.20.5 {
        state.useItemOn(stack, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        //?} else
        /*state.use(helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);*/
    }

    /** What picking a block of the site gives, as middle-clicking it in creative mode does. */
    static ItemStack picked(GameTestHelper helper, BlockPos at) {
        BlockPos pos = helper.absolutePos(at);
        BlockState state = helper.getLevel().getBlockState(pos);
        //? if >=1.21.4 {
        /*return state.getCloneItemStack(helper.getLevel(), pos, true);
        *///?} else
        return state.getBlock().getCloneItemStack(helper.getLevel(), pos, state);
    }

    /** Fails the test, saying why. */
    static void fail(GameTestHelper helper, String why) {
        //? if >=1.21.5 {
        /*helper.fail(Component.literal(why));
        *///?} else
        helper.fail(why);
    }
}

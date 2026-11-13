package dev.glowline.gametest;

import net.minecraft.gametest.framework.GameTestHelper;
//? if >=1.21.5
/*import net.minecraft.network.chat.Component;*/
import net.minecraft.world.entity.player.Player;
//? if >=1.21.1
import net.minecraft.world.level.GameType;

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

    /** Fails the test, saying why. */
    static void fail(GameTestHelper helper, String why) {
        //? if >=1.21.5 {
        /*helper.fail(Component.literal(why));
        *///?} else
        helper.fail(why);
    }
}

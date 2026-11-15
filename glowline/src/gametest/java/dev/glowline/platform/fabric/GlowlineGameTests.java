package dev.glowline.platform.fabric;

import dev.glowline.Glowline;
import dev.glowline.gametest.GlowlineTests;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.gametest.framework.GameTestHelper;
//? if <1.21.5 {
import net.minecraft.gametest.framework.GameTest;
//?} else
/*import net.fabricmc.fabric.api.gametest.v1.GameTest;*/

/**
 * Glowline's GameTests on Fabric, the {@code fabric-gametest} entry point of the GameTest mod's fabric.mod.json, run on
 * Fabric API's GameTest server, each standing in Glowline's empty site.
 */
public final class GlowlineGameTests {
    //? if <1.21.5 {
    @GameTest(template = Glowline.MOD_ID + ":" + GlowlineTests.SITE, timeoutTicks = GlowlineTests.MAX_TICKS)
    //?} else
    /*@GameTest(structure = Glowline.MOD_ID + ":" + GlowlineTests.SITE, maxTicks = GlowlineTests.MAX_TICKS)*/
    public void all(GameTestHelper helper) {
        GlowlineTests.all(helper, FakePlayer::get);
    }
}

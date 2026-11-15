package dev.glowline.platform.forge;

import dev.glowline.Glowline;
import dev.glowline.gametest.GlowlineTests;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Glowline's GameTests on Forge, which finds them by their holder and runs them on its GameTest server, each standing
 * in Glowline's empty site, Forge's own energy tests after the rest.
 */
@GameTestHolder(Glowline.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GlowlineGameTests {
    private GlowlineGameTests() {
    }

    @GameTest(template = GlowlineTests.SITE, timeoutTicks = GlowlineTests.MAX_TICKS)
    public static void all(GameTestHelper helper) {
        GlowlineTests.all(helper, FakePlayerFactory::getMinecraft, EnergyGameTests.TESTS);
    }
}

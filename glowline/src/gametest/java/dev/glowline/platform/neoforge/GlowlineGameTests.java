package dev.glowline.platform.neoforge;

import dev.glowline.Glowline;
import dev.glowline.gametest.GlowlineTests;
import net.minecraft.gametest.framework.GameTestHelper;
//? if <1.21.5 {
import net.minecraft.gametest.framework.GameTest;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
//?} else {
/*import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.TestData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.RegisterEvent;
*///?}

/**
 * Glowline's GameTests on NeoForge, run on its GameTest server, each standing in Glowline's empty site. Up to 1.21.4
 * NeoForge finds them by their holder; from 1.21.5, where a GameTest is a test function and a test instance in the
 * game's registries, they are registered as each.
 */
//? if <1.21.5 {
@GameTestHolder(Glowline.MOD_ID)
@PrefixGameTestTemplate(false)
//?} else
/*@EventBusSubscriber(modid = Glowline.MOD_ID)*/
public final class GlowlineGameTests {
    private GlowlineGameTests() {
    }

    //? if <1.21.5 {
    @GameTest(template = GlowlineTests.SITE, timeoutTicks = GlowlineTests.MAX_TICKS)
    public static void loads(GameTestHelper helper) {
        GlowlineTests.loads(helper);
    }
    //?} else {
    /*/^* The test's name, and its function's. ^/
    private static final ResourceLocation LOADS_NAME = ResourceLocation.fromNamespaceAndPath(Glowline.MOD_ID, "loads");
    private static final ResourceKey<Consumer<GameTestHelper>> LOADS =
        ResourceKey.create(Registries.TEST_FUNCTION, LOADS_NAME);

    /^* Registers the test functions. ^/
    @SubscribeEvent
    static void registerFunctions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, functions -> functions.register(LOADS_NAME, GlowlineTests::loads));
    }

    /^* Registers a test for each function, in an environment that changes nothing, on the empty site. ^/
    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var environment = event.registerEnvironment(ResourceLocation.fromNamespaceAndPath(Glowline.MOD_ID, "plain"));
        var site = ResourceLocation.fromNamespaceAndPath(Glowline.MOD_ID, GlowlineTests.SITE);
        event.registerTest(LOADS_NAME, data -> new FunctionGameTestInstance(LOADS, data),
            new TestData<>(environment, site, GlowlineTests.MAX_TICKS, 0, true));
    }
    *///?}
}

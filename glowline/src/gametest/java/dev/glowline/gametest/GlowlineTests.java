package dev.glowline.gametest;

import dev.glowline.strip.LedStripBlock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Glowline's GameTests, the same on every node. Each loader's glue ({@code GlowlineGameTests} in
 * {@code dev.glowline.platform.<loader>}, in this source set too) hands the game one GameTest, {@link #all}, the way
 * its Minecraft version runs GameTests; it plays every test of {@link #TESTS} on a freshly cleared site and fails
 * saying each that failed. A test added there runs on every node with no glue changed. They run on a headless GameTest
 * server, so they also show that nothing of the client's loads on a dedicated server. This source set never reaches
 * the jar.
 */
public final class GlowlineTests {
    /** The empty site the GameTest stands in, in Glowline's namespace: tools/generate_resources.mjs writes it. */
    public static final String SITE = "empty";
    /** The site's far corner, from its near one, in blocks. */
    private static final BlockPos SITE_FAR_CORNER = new BlockPos(7, 5, 7);
    /** How long the GameTest may run before it fails, in ticks. */
    public static final int MAX_TICKS = 100;
    /** Every test, by name, each played on a cleared site and failing by throwing, as the helper's checks do. */
    private static final Map<String, Consumer<GameTestHelper>> TESTS = tests();

    private GlowlineTests() {
    }

    private static Map<String, Consumer<GameTestHelper>> tests() {
        Map<String, Consumer<GameTestHelper>> tests = new LinkedHashMap<>();
        tests.put("loads", GlowlineTests::loads);
        tests.put("scenarios", ScenarioGameTest::playAll);
        tests.put("strip_walked_through", StripGameTests::walkedThrough);
        return tests;
    }

    /** Plays every test, and fails saying each that failed and why; else succeeds. */
    public static void all(GameTestHelper helper) {
        List<String> failed = new ArrayList<>();
        TESTS.forEach((name, test) -> play(helper, name, test, failed));
        clearSite(helper);
        if (failed.isEmpty()) {
            helper.succeed();
        } else {
            GameTestKit.fail(helper, String.join("\n", failed));
        }
    }

    private static void play(GameTestHelper helper, String name, Consumer<GameTestHelper> test, List<String> failed) {
        clearSite(helper);
        try {
            test.accept(helper);
        } catch (RuntimeException e) {
            failed.add(name + ": " + (e.getMessage() != null ? e.getMessage() : e));
        }
    }

    /** Clears the site: its strips first, so none drops as what holds it goes, then every other block. */
    static void clearSite(GameTestHelper helper) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.betweenClosed(BlockPos.ZERO, SITE_FAR_CORNER).forEach(at -> clearStrip(helper, at.immutable()));
        BlockPos.betweenClosed(BlockPos.ZERO, SITE_FAR_CORNER).forEach(at -> helper.setBlock(at.immutable(), air));
    }

    private static void clearStrip(GameTestHelper helper, BlockPos at) {
        if (helper.getBlockState(at).getBlock() instanceof LedStripBlock) {
            helper.setBlock(at, Blocks.AIR.defaultBlockState());
        }
    }

    /** Glowline loads on a server and its GameTests run there: a block set on the site stands where it was set. */
    private static void loads(GameTestHelper helper) {
        BlockPos spot = new BlockPos(1, 1, 1);
        helper.setBlock(spot, Blocks.STONE);
        helper.assertBlockPresent(Blocks.STONE, spot);
    }
}

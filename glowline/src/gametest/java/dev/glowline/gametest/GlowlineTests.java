package dev.glowline.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;

/**
 * Glowline's GameTests, the same on every node. Each loader's glue ({@code GlowlineGameTests} in
 * {@code dev.glowline.platform.<loader>}, in this source set too) hands them to the game the way its Minecraft version
 * runs GameTests, each standing in an empty site of the generator's. They run on a headless GameTest server, so they
 * also show that nothing of the client's loads on a dedicated server. This source set never reaches the jar.
 */
public final class GlowlineTests {
    /** The empty site each test stands in, in Glowline's namespace: tools/generate_resources.mjs writes it. */
    public static final String SITE = "empty";
    /** How long a test may run before it fails, in ticks. */
    public static final int MAX_TICKS = 100;

    private GlowlineTests() {
    }

    /** Glowline loads on a server and its GameTests run there: a block set on the site stands where it was set. */
    public static void loads(GameTestHelper helper) {
        BlockPos spot = new BlockPos(1, 1, 1);
        helper.setBlock(spot, Blocks.STONE);
        helper.assertBlockPresent(Blocks.STONE, spot);
        helper.succeed();
    }
}

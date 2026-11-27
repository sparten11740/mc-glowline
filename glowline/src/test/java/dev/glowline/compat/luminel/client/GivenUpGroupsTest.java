package dev.glowline.compat.luminel.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.controller.client.RunLights;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * The light groups owners give up, kept a moment for what casts the same run's light next: taken on once by lights over
 * any of the same strips in the same level, by no other, and let go once {@link GivenUpGroups#KEPT_TICKS} have passed;
 * and the blocks a run's pieces of light lie over, the same whichever corner they are laid out from.
 */
class GivenUpGroupsTest {
    /** Two levels, as the sink tells them apart: by what they are. */
    private static final Object LEVEL = new Object();
    private static final Object OTHER_LEVEL = new Object();

    @Test
    void aGroupGivenUpIsTakenOnOnceByLightsOverAnyOfTheSameStrips() {
        GivenUpGroups<String> givenUp = new GivenUpGroups<>();
        givenUp.add("loose run's", LEVEL, Set.of(new BlockPos(0, 64, 0), new BlockPos(0, 64, 1)), 100);
        assertEquals("loose run's", givenUp.take(LEVEL, Set.of(new BlockPos(0, 64, 1), new BlockPos(0, 64, 2)), 101),
            "the panel taking the run over takes its lights on");
        assertNull(givenUp.take(LEVEL, Set.of(new BlockPos(0, 64, 1)), 101), "and nothing else takes them again");
    }

    @Test
    void lightsOverOtherStripsOrInAnotherLevelTakeNothing() {
        GivenUpGroups<String> givenUp = new GivenUpGroups<>();
        givenUp.add("panel's", LEVEL, Set.of(new BlockPos(0, 64, 0)), 100);
        assertNull(givenUp.take(LEVEL, Set.of(new BlockPos(1, 64, 0)), 100.5), "a run a block over");
        assertNull(givenUp.take(OTHER_LEVEL, Set.of(new BlockPos(0, 64, 0)), 100.5), "the same place in another level");
        assertEquals("panel's", givenUp.take(LEVEL, Set.of(new BlockPos(0, 64, 0)), 100.5), "still kept for its own");
    }

    @Test
    void aGroupFoundForAHaloIsKeptStillForItsTaker() {
        GivenUpGroups<String> givenUp = new GivenUpGroups<>();
        assertFalse(givenUp.any(100), "none given up, so a halo looks no further");
        givenUp.add("loose run's", LEVEL, Set.of(new BlockPos(0, 64, 0)), 100);
        assertTrue(givenUp.any(100.5));
        assertEquals("loose run's", givenUp.find(LEVEL, Set.of(new BlockPos(0, 64, 0)), 100.5), "the halo fades by it");
        assertEquals("loose run's", givenUp.take(LEVEL, Set.of(new BlockPos(0, 64, 0)), 101), "and its taker takes it");
        assertFalse(givenUp.any(101), "after which none is kept");
    }

    @Test
    void aGroupNotTakenOnInTimeIsLetGo() {
        GivenUpGroups<String> givenUp = new GivenUpGroups<>();
        givenUp.add("panel's", LEVEL, Set.of(new BlockPos(0, 64, 0)), 100);
        assertNull(givenUp.take(LEVEL, Set.of(new BlockPos(0, 64, 0)), 100 + GivenUpGroups.KEPT_TICKS),
            "Luminel's lease has taken its lights away by then");
        givenUp.add("panel's", LEVEL, Set.of(new BlockPos(0, 64, 0)), 100);
        assertNull(givenUp.take(LEVEL, Set.of(new BlockPos(0, 64, 0)), 50), "nor once the clock has started again");
    }

    @Test
    void theBlocksUnderARunsLightAreTheSameWhicheverCornerItIsLaidOutFrom() {
        BlockPos panelCorner = new BlockPos(11, 64, 20);
        BlockPos runCorner = new BlockPos(10, 64, 20);
        Set<BlockPos> fromPanel = GivenUpGroups.blocksUnder(panelCorner,
            List.of(shine(new Vec3(-0.5, 1 / 32.0, 4), new Vec3(-0.5, 1 / 32.0, 0))));
        Set<BlockPos> fromRun = GivenUpGroups.blocksUnder(runCorner,
            List.of(shine(new Vec3(0.5, 1 / 32.0, 0), new Vec3(0.5, 1 / 32.0, 4))));
        assertEquals(Set.of(new BlockPos(10, 64, 20), new BlockPos(10, 64, 21), new BlockPos(10, 64, 22),
            new BlockPos(10, 64, 23)), fromRun, "every strip of the run, and no block past its ends");
        assertEquals(fromRun, fromPanel, "the same strips, laid out from the panel beside them");
        Set<BlockPos> next = GivenUpGroups.blocksUnder(runCorner,
            List.of(shine(new Vec3(0.5, 1 / 32.0, 4), new Vec3(0.5, 1 / 32.0, 8))));
        assertTrue(next.stream().noneMatch(fromRun::contains), "a run ending against it shares no block with it");
    }

    private static RunLights.Shine shine(Vec3 from, Vec3 to) {
        return new RunLights.Shine(from, to, null, 0xFF0000, 0xFF0000);
    }
}

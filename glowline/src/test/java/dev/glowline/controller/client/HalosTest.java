package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

/** A strip's halo lies on the face its bar lies on, either side of it, as long as it, reaching three pixels out. */
class HalosTest {
    private static final float PIXEL = 1 / 16f;
    private static final float DELTA = 0.0001f;

    /**
     * A floor strip's bar running north, past the strip's middle by a pixel as its outline is: halos on the floor
     * beside it, west and east, from the strip's middle to its north edge.
     */
    @Test
    void floorBarCastsHalosEitherSide() {
        AABB bar = new AABB(7 * PIXEL, 0, 0, 9 * PIXEL, PIXEL, 9 * PIXEL);
        List<float[]> halos = Halos.beside(bar, Direction.DOWN, Direction.NORTH);
        assertEquals(2, halos.size());
        float lift = 0.002f;
        assertArrayEquals(new float[] {7 * PIXEL, lift, 0, 7 * PIXEL, lift, 8 * PIXEL, 4 * PIXEL, lift, 8 * PIXEL,
            4 * PIXEL, lift, 0}, halos.get(0), DELTA);
        assertArrayEquals(new float[] {9 * PIXEL, lift, 0, 9 * PIXEL, lift, 8 * PIXEL, 12 * PIXEL, lift, 8 * PIXEL,
            12 * PIXEL, lift, 0}, halos.get(1), DELTA);
    }

    /** A ceiling strip's bar running east: its halo hangs just below the ceiling, from the middle to the east edge. */
    @Test
    void ceilingBarCastsItsHaloBelowTheCeiling() {
        AABB bar = new AABB(7 * PIXEL, 15 * PIXEL, 7 * PIXEL, 1, 1, 9 * PIXEL);
        float[] halo = Halos.beside(bar, Direction.UP, Direction.EAST).get(0);
        assertEquals(1 - 0.002f, halo[1], DELTA);
        assertEquals(0.5f, halo[0], DELTA);
        assertEquals(1f, halo[3], DELTA);
    }
}

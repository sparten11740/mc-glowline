package dev.glowline.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Glowline's own glows drawn a hair nearer the camera than they lie: by two steps of a 24-bit depth at a corner's
 * distance, up to a 32nd of a block, along the corner's own line of sight, so it stays where it was on the screen.
 */
class DrawnNearerTest {
    /** How close two lengths in blocks must come to count as the same, for floats some 100 blocks off. */
    private static final double SAME = 1e-5;

    /** A sink keeping every corner written into it. */
    private static final class Kept implements VertexSink {
        private final List<Vector3f> corners = new ArrayList<>();
        private final List<Integer> colours = new ArrayList<>();

        @Override
        public void vertex(float x, float y, float z, int argb) {
            corners.add(new Vector3f(x, y, z));
            colours.add(argb);
        }

        @Override
        public boolean room(int quads) {
            return quads <= 2;
        }
    }

    /** One step of a 24-bit depth at that distance, in blocks, with the game's near plane 0.05 blocks off. */
    private static double depthStep(double distance) {
        return Math.scalb(1.0, -24) * distance * distance / 0.05;
    }

    @Test
    void aCornerIsPulledByTwoDepthStepsAtItsDistance() {
        assertEquals(2 * depthStep(5), DrawnNearer.pull(5), 1e-12);
        assertEquals(2 * depthStep(60), DrawnNearer.pull(60), 1e-12);
        assertTrue(depthStep(60) > 0.002, "a halo's lift is under a step at 60 blocks, so it ties with its face");
    }

    @Test
    void thePullStopsAtA32ndOfABlock() {
        assertTrue(DrawnNearer.pull(110) < DrawnNearer.MOST_PULL);
        assertEquals(DrawnNearer.MOST_PULL, DrawnNearer.pull(120), 0);
        assertEquals(DrawnNearer.MOST_PULL, DrawnNearer.pull(500), 0);
        assertTrue(DrawnNearer.MOST_PULL + 0.002 < 1.0 / 16, "a halo pulled stays under a carpet's top");
    }

    @Test
    void aCornerStaysOnItsLineOfSightAndKeepsItsColour() {
        Kept kept = new Kept();
        DrawnNearer.into(kept).vertex(30, -80, 40, 0x80FF2010);
        Vector3f corner = kept.corners.get(0);
        double before = Math.sqrt(30 * 30 + 80 * 80 + 40 * 40);
        double after = corner.length();
        assertEquals(DrawnNearer.pull(before), before - after, SAME);
        assertEquals(30 / before, corner.x / after, SAME);
        assertEquals(-80 / before, corner.y / after, SAME);
        assertEquals(40 / before, corner.z / after, SAME);
        assertEquals(0x80FF2010, kept.colours.get(0));
    }

    @Test
    void aCornerAtTheCameraStaysAndTheSinksRoomIsItsOwn() {
        Kept kept = new Kept();
        VertexSink nearer = DrawnNearer.into(kept);
        nearer.vertex(0, 0, 0, 0xFFFFFFFF);
        assertEquals(new Vector3f(), kept.corners.get(0));
        assertTrue(nearer.room(2));
        assertFalse(nearer.room(3), "the pulling sink has the room of the sink it writes into");
    }
}

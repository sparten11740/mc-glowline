package dev.glowline.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/**
 * Boxes of light, as the laying ghost is drawn (docs/plan.md 4.6, decision 15): within the frame
 * every face, as the game's layer takes them; over a light renderer's light, which draws both sides of a quad alike,
 * only the faces turned to the camera, so a translucent box shows no far face through its near ones, and the nearest
 * box first, each box whole while the sink has room for all its faces, else none.
 */
class BoxesTest {
    /** How many corners a quad has, and how many faces a box. */
    private static final int CORNERS = 4;
    private static final int FACES = 6;
    /** The colors of a box near the camera and one farther off. */
    private static final int NEAR = 0x99FF0000;
    private static final int FAR = 0x990000FF;

    /** A sink taking quads up to a number of them, keeping each corner and each quad's color. */
    private static final class Capped implements VertexSink {
        private final int most;
        private final List<Vector3f> corners = new ArrayList<>();
        private final List<Integer> colors = new ArrayList<>();

        Capped(int most) {
            this.most = most;
        }

        @Override
        public void vertex(float x, float y, float z, int argb) {
            if (corners.size() % CORNERS == 0) {
                colors.add(argb);
            }
            corners.add(new Vector3f(x, y, z));
        }

        @Override
        public boolean room(int more) {
            return colors.size() + more <= most;
        }

        /** Whether every quad's front, as its corners wind counterclockwise, faces the camera at the origin. */
        boolean allFaceTheCamera() {
            for (int quad = 0; quad < corners.size(); quad += CORNERS) {
                Vector3f first = corners.get(quad);
                Vector3f along = new Vector3f(corners.get(quad + 1)).sub(first);
                Vector3f across = new Vector3f(corners.get(quad + 2)).sub(corners.get(quad + 1));
                if (along.cross(across).dot(new Vector3f(first).negate()) <= 0) {
                    return false;
                }
            }
            return true;
        }
    }

    /** Within the frame a box is drawn whole, every face, as the game's layer takes them. */
    @Test
    void aBoxIsDrawnWholeWithinTheFrame() {
        Capped sink = new Capped(Integer.MAX_VALUE);
        Boxes.draw(sink, new Matrix4f(), new AABB(-0.5, -3, 2, 0.5, -2, 3), NEAR);
        assertEquals(FACES * CORNERS, sink.corners.size());
    }

    /**
     * A box below and ahead of the camera shows its top and its near side, both facing the camera, and nothing else;
     * one beside it, its near side alone; one round the camera, nothing.
     */
    @Test
    void aBoxShowsOnlyTheFacesTurnedToTheCamera() {
        assertFacing(new AABB(-0.5, -3, 2, 0.5, -2, 3), 2);
        assertFacing(new AABB(2, -0.5, -0.5, 3, 0.5, 0.5), 1);
        assertFacing(new AABB(-1, 1, -4, 1, 1.0625, -2), 2);
        assertFacing(new AABB(-1, -1, -1, 1, 1, 1), 0);
    }

    /**
     * Over a light renderer's light, the nearest box is written first, and a box only while the sink takes all its
     * faces, so none shows with a face missing.
     */
    @Test
    void overTheLightTheNearestBoxComesFirstAndEachWholeOrNotAtAll() {
        Vec3 camera = new Vec3(100, 64, -200);
        LitQuads boxes = Boxes.inLevel(List.of(new Boxes.Lit(new AABB(110, 60, -200, 111, 61, -199), FAR),
            new Boxes.Lit(new AABB(102, 60, -200, 103, 61, -199), NEAR)));
        Capped whole = new Capped(Integer.MAX_VALUE);
        boxes.drawOverLight(whole, new Matrix4f(), camera);
        assertEquals(List.of(NEAR, NEAR, FAR, FAR), whole.colors, "each its top and its west side, nearest first");
        assertTrue(whole.allFaceTheCamera(), "each face turned to the camera");
        Capped roomForOneAndAHalf = new Capped(3);
        boxes.drawOverLight(roomForOneAndAHalf, new Matrix4f(), camera);
        assertEquals(List.of(NEAR, NEAR), roomForOneAndAHalf.colors, "the far box left out, with room for one face");
        Capped roomForHalf = new Capped(1);
        boxes.drawOverLight(roomForHalf, new Matrix4f(), camera);
        assertEquals(List.of(), roomForHalf.colors, "not even the near box, with room for one of its two faces");
    }

    /** That a box from the camera shows so many faces over the light, each facing the camera. */
    private static void assertFacing(AABB box, int faces) {
        Capped sink = new Capped(Integer.MAX_VALUE);
        Boxes.drawFacingCamera(sink, new Matrix4f(), box, NEAR);
        assertEquals(faces * CORNERS, sink.corners.size(), box + " shows " + faces + " faces");
        assertTrue(sink.allFaceTheCamera(), box + " shows only faces turned to the camera");
    }
}

package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.glowline.client.VertexSink;
import dev.glowline.strip.rules.Glow;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/**
 * Every panel's halos written together each frame (docs/plan.md 4.6, decision 15): the nearest panel's first, whatever
 * order the game drew the panels in, and no more once the sink has no room, so past the most quads a light renderer
 * draws over its light in a frame it is the farthest panels' halos that are left out, and the same ones frame after
 * frame.
 */
class HaloDrawingTest {
    /** How many quads of halo a bar has, one either side of it, and how many numbers place a quad's corners. */
    private static final int QUADS_A_BAR = 2;
    private static final int QUAD_NUMBERS = 12;
    /** How many corners a quad has. */
    private static final int CORNERS = 4;
    /** The halo colours of the near panel's run and the far one's, opaque at the bar. */
    private static final int NEAR = 0xFFFF0000;
    private static final int FAR = 0xFF0000FF;

    /** A sink taking quads up to a number of them, keeping the colour of each quad's first corner. */
    private static final class Capped implements VertexSink {
        private final int most;
        private final List<Integer> quads = new ArrayList<>();
        private int corners;

        Capped(int most) {
            this.most = most;
        }

        @Override
        public void vertex(float x, float y, float z, int argb) {
            if (corners++ % CORNERS == 0) {
                quads.add(argb);
            }
        }

        @Override
        public boolean room(int more) {
            return quads.size() + more <= most;
        }
    }

    @Test
    void theNearestPanelsHalosAreWrittenFirstWhicheverWayTheyWereHandedOver() {
        Capped sink = new Capped(Integer.MAX_VALUE);
        frame().draw(sink, new Matrix4f(), Vec3.ZERO);
        assertEquals(List.of(NEAR, NEAR, FAR, FAR), sink.quads);
    }

    @Test
    void noMoreHalosAreWrittenOnceTheSinkHasNoRoomSoTheFarthestAreLeftOut() {
        Capped sink = new Capped(QUADS_A_BAR);
        frame().draw(sink, new Matrix4f(), Vec3.ZERO);
        assertEquals(List.of(NEAR, NEAR), sink.quads);
    }

    /** A frame's halos as handed over: a panel's run ten blocks off first, then one a block off, each of one bar. */
    private static HaloDrawing.FrameHalos frame() {
        return new HaloDrawing.FrameHalos(List.of(panel(10, FAR), panel(1, NEAR)), List.of());
    }

    /** A panel a number of blocks east of the camera, whose run of one bar has a halo in a colour, none of it cast. */
    private static HaloDrawing.Drawn panel(float east, int argb) {
        List<RunLights.Halo> halos = new ArrayList<>();
        for (int quad = 0; quad < QUADS_A_BAR; quad++) {
            halos.add(new RunLights.Halo(new float[QUAD_NUMBERS], argb, 0, new float[] {1, 1, 0, 0}));
        }
        RunLights.Frame lights = new RunLights.Frame(List.of(), halos, Glow.FULL, List.of(), new int[1]);
        return new HaloDrawing.Drawn(new Matrix4f().translation(east, 0, 0), lights, GlowLights.Shown.NONE);
    }
}

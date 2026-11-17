package dev.glowline.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * What glows of itself is written over a light renderer's light while it draws over it, and otherwise drawn within
 * the frame (docs/plan.md 4.6, decision 15): a drawing there that fails leaves everything to the frame's pass for good,
 * whatever the renderer goes on saying, and has the renderer stop calling it.
 */
class OverLightTest {
    /** Where the frame's camera is in the level, in blocks. */
    private static final Vec3 CAMERA = new Vec3(100, 64, -200);
    /** Where the one corner handed over lies in the level, in blocks. */
    private static final Vec3 CORNER = new Vec3(101, 65, -198);

    /**
     * A light renderer that always says it draws over its light, calling what it was given as a test asks, told to stop
     * or not.
     */
    private static final class Renderer implements OverLight.Renderer {
        private BiConsumer<VertexSink, Vec3> drawing;
        /** Whether it has been told to stop calling what it was given. */
        private boolean stopped;

        @Override
        public boolean drawsOverLight() {
            return true;
        }

        @Override
        public void drawingOverLight(BiConsumer<VertexSink, Vec3> drawing) {
            this.drawing = drawing;
        }

        @Override
        public void stopDrawingOverLight() {
            stopped = true;
        }

        /** The corners written over its light in a frame, each as x, y and z from the camera. */
        List<Float> frame() {
            List<Float> corners = new ArrayList<>();
            drawing.accept((x, y, z, argb) -> corners.addAll(List.of(x, y, z)), CAMERA);
            return corners;
        }
    }

    /** One corner in the level, written from the camera by the pose the level is drawn in. */
    private static final class OneCorner implements LitQuads {
        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            Vec3 at = CORNER.subtract(camera);
            sink.vertex((float) at.x, (float) at.y, (float) at.z, 0xFFFFFFFF);
        }
    }

    /** Leaves OverLight as the test found it, for the tests after it in the same JVM. */
    @AfterEach
    void putBack() {
        OverLight.reset();
    }

    @Test
    void whatIsHandedOverIsWrittenOverTheLightUntilThatFailsThenDrawnWithinTheFrame() {
        AtomicBoolean breaking = new AtomicBoolean();
        Supplier<LitQuads> inFrame = OverLight.orInFrame(OneCorner::new);
        OverLight.orInFrame(() -> oneCornerUnless(breaking));
        Renderer renderer = new Renderer();
        OverLight.drawThrough(renderer);

        assertTrue(inFrame.get().isEmpty(), "what is handed over waits for the renderer's light");
        assertEquals(List.of(1F, 1F, 2F, 1F, 1F, 2F), renderer.frame(), "each written from the frame's camera");
        assertFalse(renderer.stopped, "the renderer calling the drawing on");

        breaking.set(true);
        renderer.frame();
        assertFalse(inFrame.get().isEmpty(), "once a drawing over the light fails, it is drawn within the frame");
        assertTrue(renderer.stopped, "the renderer told to stop calling the drawing");
        assertEquals(List.of(), renderer.frame(), "and nothing written over the light should it call it still");
    }

    /** One corner, unless breaking, when it fails as a renderer missing what Glowline calls does. */
    private static LitQuads oneCornerUnless(AtomicBoolean breaking) {
        if (breaking.get()) {
            throw new NoSuchMethodError("LitFrame.quads");
        }
        return new OneCorner();
    }
}

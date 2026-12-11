package dev.glowline.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.controller.client.HaloDrawing;
import dev.glowline.strip.client.ChevronDrawing;
import dev.glowline.strip.client.StripGhost;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * What glows of itself is written over a light renderer's light while it draws over it, into the batch each feature
 * names, and otherwise drawn within the frame (docs/plan.md 4.6, decision 15), by the drawing that batch belongs to
 * there: the halos lie on faces, drawn within the frame's pass otherwise, and the laying ghost and the chevrons stand
 * over the world, drawn after translucent blocks otherwise. A drawing over the light that fails leaves everything to
 * the frame's pass for good, whatever the renderer goes on saying, and has the renderer stop calling it.
 */
class OverLightTest {
    /** Where the frame's camera is in the level, in blocks. */
    private static final Vec3 CAMERA = new Vec3(100, 64, -200);
    /** Where the corner handed over to lie on faces lies in the level, and the one handed over to stand over it. */
    private static final Vec3 ON_FACES = new Vec3(101, 65, -198);
    private static final Vec3 OVERLAY = new Vec3(103, 64, -199);
    /** The alpha a renderer keeping a full-bright mark takes for it, Luminel's. */
    private static final int MARK = 253;

    /** The corners written over a renderer's light in a frame, into each batch, each as x, y and z from the camera. */
    private record Written(List<Float> onFaces, List<Float> overlay) {
        /** Nothing written into either batch. */
        static final Written NOTHING = new Written(List.of(), List.of());
    }

    /**
     * A light renderer that always says it draws over its light, calling what it was given as a test asks, told to stop
     * or not.
     */
    private static final class Renderer implements OverLight.Renderer {
        private BiConsumer<OverLight.Batches, Vec3> drawing;
        /** Whether it has been told to stop calling what it was given. */
        private boolean stopped;
        /** The full-bright alpha it keeps, 0 for none. */
        private int mark;

        @Override
        public boolean drawsOverLight() {
            return true;
        }

        @Override
        public void drawingOverLight(BiConsumer<OverLight.Batches, Vec3> drawing) {
            this.drawing = drawing;
        }

        @Override
        public void stopDrawingOverLight() {
            stopped = true;
        }

        @Override
        public int fullBrightAlpha() {
            return mark;
        }

        /** The corners written over its light in a frame, into each batch. */
        Written frame() {
            Written written = new Written(new ArrayList<>(), new ArrayList<>());
            drawing.accept(new OverLight.Batches(into(written.onFaces()), into(written.overlay())), CAMERA);
            return written;
        }

        /** A batch keeping each corner written into it, as x, y and z from the camera. */
        private static VertexSink into(List<Float> corners) {
            return (x, y, z, argb) -> corners.addAll(List.of(x, y, z));
        }
    }

    /**
     * A client platform keeping the name of each of its methods a feature's client half calls as it starts, in order,
     * and doing nothing more: made for the platform's methods of whichever Minecraft version the test runs on, whose
     * drawing hooks take what each version draws by.
     */
    private record Hooks(List<String> called) implements InvocationHandler {
        /** A platform keeping the hooks called on it. */
        static Hooks kept() {
            return new Hooks(new ArrayList<>());
        }

        /** The hooks called on a platform as something starts on it. */
        static List<String> calledBy(Consumer<ClientPlatform> starting) {
            Hooks hooks = kept();
            starting.accept(hooks.platform());
            return hooks.called();
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            called.add(method.getName());
            return null;
        }

        /** The platform that keeps them. */
        ClientPlatform platform() {
            return (ClientPlatform) Proxy.newProxyInstance(ClientPlatform.class.getClassLoader(),
                new Class<?>[] {ClientPlatform.class}, this);
        }
    }

    /** One corner in the level, written from the camera by the pose the level is drawn in. */
    private record OneCorner(Vec3 at) implements LitQuads {
        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            Vec3 fromCamera = at.subtract(camera);
            sink.vertex((float) fromCamera.x, (float) fromCamera.y, (float) fromCamera.z, 0xFFFFFFFF);
        }
    }

    /** Leaves OverLight as the test found it, for the tests after it in the same JVM. */
    @AfterEach
    void putBack() {
        OverLight.reset();
    }

    /**
     * What a renderer draws at full brightness within the frame's pass is drawn as it is while the light renderer keeps
     * no full-bright mark, and the face is copied over its light; once it keeps one, every opaque corner is written at
     * its alpha, a see-through one as it was, and the face is no longer copied, as the mark leaves it as drawn beneath.
     */
    @Test
    void opaqueCornersAreMarkedFullBrightWhereTheRendererKeepsTheMarkInPlaceOfTheCopy() {
        List<Integer> drawn = new ArrayList<>();
        VertexSink inFrame = (x, y, z, argb) -> drawn.add(argb);
        Renderer renderer = new Renderer();
        OverLight.drawThrough(renderer);
        OverLight.markedFullBright(inFrame).vertex(0, 0, 0, 0xFF336699);
        assertEquals(List.of(0xFF336699), drawn, "drawn as it is where the renderer keeps no mark");
        assertTrue(OverLight.copying(), "and the face copied over its light");

        renderer.mark = MARK;
        drawn.clear();
        VertexSink marked = OverLight.markedFullBright(inFrame);
        marked.vertex(0, 0, 0, 0xFF336699);
        marked.vertex(0, 0, 0, 0x80336699);
        assertEquals(List.of(MARK << 24 | 0x336699, 0x80336699), drawn,
            "an opaque corner at the mark's alpha, a see-through one as it was");
        assertFalse(OverLight.copying(), "and the face no longer copied, left as drawn beneath");
    }

    @Test
    void whatIsHandedOverIsWrittenOverTheLightUntilThatFailsThenDrawnWithinTheFrame() {
        AtomicBoolean breaking = new AtomicBoolean();
        Supplier<LitQuads> inFrame = TestHandOver.onFaces(() -> new OneCorner(ON_FACES));
        TestHandOver.overlay(() -> overlayUnless(breaking));
        Renderer renderer = new Renderer();
        OverLight.drawThrough(renderer);

        assertTrue(inFrame.get().isEmpty(), "what is handed over waits for the renderer's light");
        assertEquals(new Written(List.of(1F, 1F, 2F), List.of(3F, 0F, 1F)), renderer.frame(),
            "each written from the frame's camera into the batch it was handed over for");
        assertFalse(renderer.stopped, "the renderer calling the drawing on");

        breaking.set(true);
        renderer.frame();
        assertFalse(inFrame.get().isEmpty(), "once a drawing over the light fails, it is drawn within the frame");
        assertTrue(renderer.stopped, "the renderer told to stop calling the drawing");
        assertEquals(Written.NOTHING, renderer.frame(), "and nothing written over the light should it call it still");
    }

    /**
     * What lies on faces is written into that batch over the light, else drawn within the frame's pass, before
     * translucent terrain; what stands over the world into the overlay, else drawn after translucent blocks.
     */
    @Test
    void eachBatchIsDrawnWithinTheFrameWhereItsOwnDrawingBelongs() {
        Hooks hooks = Hooks.kept();
        OverLight.onFaces(hooks.platform(), () -> new OneCorner(ON_FACES));
        OverLight.overlay(hooks.platform(), () -> new OneCorner(OVERLAY));
        Renderer renderer = new Renderer();
        OverLight.drawThrough(renderer);

        assertEquals(List.of("worldDrawingInPass", "worldDrawing"), hooks.called(),
            "what lies on faces drawn within the frame's pass, what stands over the world after translucent blocks");
        assertEquals(new Written(List.of(1F, 1F, 2F), List.of(3F, 0F, 1F)), renderer.frame(),
            "each written over the light into its own batch");
    }

    /**
     * The halos lie on the faces of blocks, so water and stained glass in front of them show them through; the laying
     * ghost and the chevrons stand over the world, so they show in front of the water and stained glass behind them,
     * but what of the ghost lies in water lies on faces too, so the water over it shows it through.
     */
    @Test
    void theHalosAndTheGhostInWaterLieOnFacesAndTheRestStandsOverTheWorld() {
        assertEquals(List.of("frameBeginning", "worldDrawingInPass"), Hooks.calledBy(HaloDrawing::register),
            "the halos handed over as lying on faces");
        assertEquals(List.of("worldDrawingInPass", "worldDrawing"), Hooks.calledBy(StripGhost::register),
            "the laying ghost handed over as lying on faces where it lies in water, else standing over the world");
        assertEquals(List.of("worldDrawing"), Hooks.calledBy(ChevronDrawing::register),
            "the chevrons handed over as standing over the world");
    }

    /** The corner standing over the level, unless breaking, when it fails as a renderer missing what Glowline calls. */
    private static LitQuads overlayUnless(AtomicBoolean breaking) {
        if (breaking.get()) {
            throw new NoSuchMethodError("LitFrame.overlayQuads");
        }
        return new OneCorner(OVERLAY);
    }
}

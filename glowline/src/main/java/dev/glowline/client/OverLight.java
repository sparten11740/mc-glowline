package dev.glowline.client;

import dev.glowline.Glowline;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * What glows of itself drawn over the light a light renderer lays on the picture (docs/plan.md 4.6, decision 15):
 * Luminel lays its coloured light once the level, or a part of it, is drawn, taking what the picture shows then for
 * the surfaces there and lighting it, so a glow drawn before it would be lit as the floor beneath it is. Each feature's
 * client half hands over what it draws ({@link #orInFrame}), which is written into the quads the light renderer draws
 * over its light once it has laid it, while it says it calls Glowline's drawing there; otherwise, and where no light
 * renderer takes the place of none, it is drawn within the frame as it always was. A light renderer takes that place as
 * the client starts, where its mod is loaded ({@link dev.glowline.compat.Compat}). Luminel says so by its handle on the
 * drawing, which says no once Luminel has stopped calling it, so what waited for that call goes back to the frame's
 * pass. Should what a feature handed over fail as it is written over the light, Glowline catches that itself, whatever
 * the renderer goes on saying: everything is drawn within the frame for the rest of the session, said once in the log,
 * and the renderer stops calling the drawing ({@link Renderer#stopDrawingOverLight}), which would write nothing more.
 * What was handed over first is written first, so past the most quads a renderer draws over its light in a frame, it is
 * what was handed over last that loses its quads first: the halos, after the laying ghost and the chevrons, in the
 * order {@link GlowlineClient} starts the features; all but the last quad or two, which a box left out whole, as the
 * sink has no room for all its faces turned to the camera ({@link Boxes}), leaves to what is handed over after it.
 */
public final class OverLight {
    /** What lays light on the picture of a frame and then draws the quads it is handed over that light. */
    public interface Renderer {
        /**
         * Whether it lays light on the picture of the frame being drawn and then calls the drawing it was handed for
         * that light ({@link #drawingOverLight}), asked as the frame is drawn, so what is handed over waits for that
         * moment: drawn within the frame's pass, it would be in the picture as the light is laid over it, taken for the
         * colour of what lies beneath and lit too. An answer for the whole frame, and false once the renderer will not
         * call that drawing again, so what is handed over is drawn in one place a frame, but for the one frame the
         * drawing fails in: what was written over the light before the failure shows there, and within the frame's
         * pass as well where the pass asks after the renderer's call, while where it asks before, what was not written
         * shows nowhere in that frame.
         */
        boolean drawsOverLight();

        /**
         * Has the corners of quads written each frame it lays light on the picture, once it has, while {@link
         * #drawsOverLight} holds, into the quads it then draws over that light, blended by their opacity: each corner
         * in blocks from the camera, as the level's renderers place what they draw from 1.21.1, the oldest Minecraft a
         * light renderer draws on, where the view's turn is left to the game; told where the frame's camera is in the
         * level, in blocks.
         */
        void drawingOverLight(BiConsumer<VertexSink, Vec3> drawing);

        /**
         * Stops calling the drawing it was handed for its light, from the next frame, once writing there has failed and
         * what was handed over is drawn within the frame for good, so it no longer readies a frame each frame for a
         * drawing that writes nothing; nothing for a renderer that readies none.
         */
        default void stopDrawingOverLight() {
        }
    }

    /** The light renderer that lays no light, so everything handed over is drawn within the frame. */
    private static final Renderer NONE = new Renderer() {
        @Override
        public boolean drawsOverLight() {
            return false;
        }

        @Override
        public void drawingOverLight(BiConsumer<VertexSink, Vec3> drawing) {
        }
    };

    /** Nothing to draw, for the frame's pass while what is handed over waits to be drawn over a renderer's light. */
    private static final LitQuads NOTHING = new LitQuads() {
        @Override
        public boolean isEmpty() {
            return true;
        }

        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
        }
    };

    /** The light renderer in use: set as the client starts, on whichever thread its loader starts mods on. */
    private static volatile Renderer renderer = NONE;
    /** Whether writing over the renderer's light has failed this session, so everything is drawn within the frame. */
    private static volatile boolean failed;
    /** What the features' client halves handed over, each giving what it draws in the frame as it is asked. */
    private static final List<Supplier<? extends LitQuads>> HANDED_OVER = new CopyOnWriteArrayList<>();

    private OverLight() {
    }

    /**
     * Puts it back as a client starts it, with no light renderer, nothing handed over and nothing failed: for each unit
     * test, which share one JVM, to start afresh.
     */
    public static void reset() {
        renderer = NONE;
        failed = false;
        HANDED_OVER.clear();
    }

    /** Has a light renderer draw what is handed over over the light it lays from now on, in place of none. */
    public static void drawThrough(Renderer lights) {
        renderer = lights;
        lights.drawingOverLight(OverLight::write);
    }

    /**
     * Hands over what a supplier gives each frame, to be written over the light a light renderer lays while it says it
     * will draw over that light; and what draws it within the frame otherwise, for each version's {@link LitDrawing}
     * where the feature has it drawn, which gives nothing while it waits to be drawn over the light.
     */
    public static Supplier<LitQuads> orInFrame(Supplier<? extends LitQuads> light) {
        HANDED_OVER.add(light);
        return () -> drawsOverLight() ? NOTHING : light.get();
    }

    /** Whether what is handed over is written over the renderer's light this frame: never once that has failed. */
    private static boolean drawsOverLight() {
        return !failed && renderer.drawsOverLight();
    }

    /**
     * Writes what each feature handed over gives now into what the renderer draws over its light, once it has laid it,
     * from where the frame's camera is; should that fail, has it drawn within the frame from then on, and the renderer
     * stop calling this; nothing once that has failed, should the renderer call it still.
     */
    private static void write(VertexSink corners, Vec3 camera) {
        if (failed) {
            return;
        }
        try {
            HANDED_OVER.forEach(light -> light.get().drawOverLight(corners, camera));
        } catch (RuntimeException | LinkageError failure) {
            failed = true;
            Glowline.LOG.error("Drawing over the light renderer's light failed: what Glowline drew there is drawn "
                + "within the frame from now on", failure);
            renderer.stopDrawingOverLight();
        }
    }
}

package dev.glowline.client;

import dev.glowline.Glowline;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * What glows of itself drawn over the light a light renderer lays on the picture (docs/plan.md 4.6, decision 15):
 * Luminel lays its colored light once the level, or a part of it, is drawn, taking what the picture shows then for
 * the surfaces there and lighting it, so a glow drawn before it would be lit as the floor beneath it is. Each feature's
 * client half hands over what it draws, as lying on faces ({@link #onFaces}) or standing over the world ({@link
 * #overlay}), which is written into that batch of the quads the light renderer draws over its light once it has laid
 * it ({@link Batches}), while the renderer says it calls Glowline's drawing there; otherwise, and where no light
 * renderer takes the place of none, it is drawn within the frame as it always was, where that batch's drawing belongs.
 * What a renderer draws within the frame's pass in any case at full brightness, as the panel's face and the lit bars
 * it shows on its runs, it draws marked full-bright where the light renderer keeps that mark
 * ({@link #markedFullBright}), so the renderer leaves it as drawn; and the face it hands over as a copy as well
 * ({@link #copyOnFaces}), written over the light where the renderer draws over its light but keeps no such mark, and
 * nowhere else.
 * A light renderer takes that place as the client starts, where its mod is loaded ({@link
 * dev.glowline.compat.Compat}). Luminel says so by its handle on the drawing, which says no once Luminel has stopped
 * calling it, so what waited for that call goes back to the frame's pass. Should what a feature handed over fail as it
 * is written over the light, Glowline catches that itself, whatever the renderer goes on saying: everything is drawn
 * within the frame for the rest of the session, said once in the log, and the renderer stops calling the drawing
 * ({@link Renderer#stopDrawingOverLight}), which would write nothing more. What was handed over first is written
 * first, whichever batch it goes into, as the batches share the most quads a renderer draws over its light in a frame,
 * so past that it is what was handed over last that loses its quads first: the panels' faces, after the halos, after
 * the laying ghost, in the order {@link GlowlineClient} starts the features; all but the last quad or
 * two, which a box left out whole, as the sink has no room for all its faces turned to the camera ({@link Boxes}),
 * leaves to what is handed over after it.
 */
public final class OverLight {
    /**
     * The batches of quads a light renderer draws over its light in a frame, each taking corners as {@link
     * Renderer#drawingOverLight} says, with room for no more quads than the frame takes in both together: what lies on
     * the faces of blocks, as the halos do, drawn before translucent blocks, so water and stained glass in front of it
     * show it through, as they show the face beneath; and what stands over the world, as the laying ghost does,
     * drawn once translucent blocks are, so it shows in its own color in front of the water and stained
     * glass behind it, and stays hidden behind those in front of it, as behind any block. Where Luminel lays its light
     * last (26.3 without its mixin, a shader pack's picture), both go on after translucent blocks, by its word: the
     * overlay still shows in front of glass, and the halos stop showing through water. With them comes the pose the
     * level is drawn in, which both take corners by.
     */
    public record Batches(VertexSink onFaces, VertexSink overlay, Matrix4f pose) {
    }

    /** What a feature's client half handed over: what it draws each frame, and the batch that goes into. */
    private record HandedOver(Function<Batches, VertexSink> batch, Supplier<? extends LitQuads> light) {
        /** Writes what it draws now into its batch, from where the frame's camera is. */
        void write(Batches batches, Vec3 camera) {
            light.get().drawOverLight(batch.apply(batches), batches.pose(), camera);
        }
    }

    /** What lays light on the picture of a frame and then draws the quads it is handed over that light. */
    public interface Renderer {
        /**
         * Whether it lays light on the picture of the frame being drawn and then calls the drawing it was handed for
         * that light ({@link #drawingOverLight}), asked as the frame is drawn, so what is handed over waits for that
         * moment: drawn within the frame's pass, it would be in the picture as the light is laid over it, taken for the
         * color of what lies beneath and lit too. An answer for the whole frame, and false once the renderer will not
         * call that drawing again, so what is handed over is drawn in one place a frame, but for the one frame the
         * drawing fails in: what was written over the light before the failure shows there, and within the frame's
         * pass as well where the pass asks after the renderer's call, while where it asks before, what was not written
         * shows nowhere in that frame.
         */
        boolean drawsOverLight();

        /**
         * Has the corners of quads written each frame it lays light on the picture, once it has, while {@link
         * #drawsOverLight} holds, into the batches of quads it then draws over that light, blended by their opacity:
         * each corner as the level's renderers place what they draw, by the pose the level is drawn in ({@link
         * Batches#pose}), which the renderer takes off again; told where the frame's camera is in the level, in
         * blocks.
         */
        void drawingOverLight(BiConsumer<Batches, Vec3> drawing);

        /**
         * Stops calling the drawing it was handed for its light, from the next frame, once writing there has failed and
         * what was handed over is drawn within the frame for good, so it no longer readies a frame each frame for a
         * drawing that writes nothing; nothing for a renderer that readies none.
         */
        default void stopDrawingOverLight() {
        }

        /**
         * The alpha, out of 255, that marks a pixel full-bright in the frame being drawn: drawn opaque, unblended and
         * at full brightness at that alpha, the renderer leaves it as drawn rather than lighting it. 0 where it keeps
         * no such mark, under a shader pack, say, or none at all.
         */
        default int fullBrightAlpha() {
            return 0;
        }
    }

    /** The light renderer that lays no light, so everything handed over is drawn within the frame. */
    private static final Renderer NONE = new Renderer() {
        @Override
        public boolean drawsOverLight() {
            return false;
        }

        @Override
        public void drawingOverLight(BiConsumer<Batches, Vec3> drawing) {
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

    /** A corner's alpha when it is opaque, out of 255. */
    private static final int OPAQUE = 0xFF;
    /** The light renderer in use: set as the client starts, on whichever thread its loader starts mods on. */
    private static volatile Renderer renderer = NONE;
    /** Whether writing over the renderer's light has failed this session, so everything is drawn within the frame. */
    private static volatile boolean failed;
    /** What the features' client halves handed over, in the order they did, each to be asked as the frame is drawn. */
    private static final List<HandedOver> HANDED_OVER = new CopyOnWriteArrayList<>();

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
     * Hands over what lies on the faces of blocks, as the halos do, for a supplier to give each frame: written into
     * {@link Batches#onFaces} while a light renderer draws over its light, else drawn within the frame's pass, before
     * translucent terrain ({@link ClientPlatform#worldDrawingInPass}), by each version's {@link LitDrawing}.
     */
    public static void onFaces(ClientPlatform platform, Supplier<? extends LitQuads> light) {
        platform.worldDrawingInPass(LitDrawing.drawing(orInFrame(Batches::onFaces, light)));
    }

    /**
     * Hands over what stands over the world, as the laying ghost does, for a supplier to give each
     * frame: written into {@link Batches#overlay} while a light renderer draws over its light, else drawn after the
     * level's translucent blocks ({@link ClientPlatform#worldDrawing}), by each version's {@link LitDrawing}.
     */
    public static void overlay(ClientPlatform platform, Supplier<? extends LitQuads> light) {
        platform.worldDrawing(LitDrawing.drawing(orInFrame(Batches::overlay, light)));
    }

    /**
     * Hands over a copy of what a feature's renderer draws on the faces of blocks within the frame's pass anyway, as
     * the panel's face is, for a supplier to give each frame: written into {@link Batches#onFaces} as well while a
     * light renderer draws over its light but keeps no full-bright mark ({@link #copying}), so it shows there in its
     * own colors over the light laid on the drawing beneath, and nowhere else, as the renderer's own drawing shows
     * where none draws, as it always did, and where the mark keeps it as drawn.
     */
    public static void copyOnFaces(Supplier<? extends LitQuads> copy) {
        HANDED_OVER.add(new HandedOver(Batches::onFaces, copy));
    }

    /**
     * The hand-over {@link #onFaces} and {@link #overlay} make, each with the drawing of its own batch within the
     * frame: what a supplier gives each frame, to be written into a batch of the quads a light renderer draws over the
     * light it lays, while it says it will draw over that light; and what the frame's pass is given for it otherwise,
     * which is nothing while it waits to be drawn over the light. Kept to this package, so a feature hands over only by
     * those two and its batch and its drawing within the frame never part.
     */
    static Supplier<LitQuads> orInFrame(Function<Batches, VertexSink> batch, Supplier<? extends LitQuads> light) {
        HANDED_OVER.add(new HandedOver(batch, light));
        return () -> drawsOverLight() ? NOTHING : light.get();
    }

    /**
     * Whether a copy handed over ({@link #copyOnFaces}) is written over the renderer's light in the frame being drawn,
     * so a renderer hands over nothing that would be dropped unread: while the renderer draws over its light, an
     * answer for the whole frame, and keeps no full-bright mark, which would leave the face beneath as drawn already.
     */
    public static boolean copying() {
        return drawsOverLight() && renderer.fullBrightAlpha() == 0;
    }

    /**
     * A sink for what a renderer draws within the frame's pass, opaque and unblended at full brightness, that glows of
     * itself, as the panel's face and the lit bars it shows on its runs: where the light renderer keeps a full-bright
     * mark this frame, every opaque corner is written at its alpha, so the renderer leaves those pixels as drawn
     * instead of lighting them with the runs' light round them; else the sink as it is.
     */
    public static VertexSink markedFullBright(VertexSink sink) {
        int mark = renderer.fullBrightAlpha();
        return mark == 0 ? sink : (x, y, z, argb) -> sink.vertex(x, y, z, marked(argb, mark));
    }

    /** A corner's color marked full-bright, if opaque: its alpha the mark's, its color as it was. */
    private static int marked(int argb, int mark) {
        return argb >>> 24 == OPAQUE ? mark << 24 | argb & 0xFFFFFF : argb;
    }

    /** Whether what is handed over is written over the renderer's light this frame: never once that has failed. */
    private static boolean drawsOverLight() {
        return !failed && renderer.drawsOverLight();
    }

    /**
     * Writes what each feature handed over gives now into its batch of what the renderer draws over its light, once it
     * has laid it, from where the frame's camera is; should that fail, has it drawn within the frame from then on, and
     * the renderer stop calling this; nothing once that has failed, should the renderer call it still.
     */
    private static void write(Batches batches, Vec3 camera) {
        if (failed) {
            return;
        }
        try {
            HANDED_OVER.forEach(handed -> handed.write(batches, camera));
        } catch (RuntimeException | LinkageError failure) {
            failed = true;
            Glowline.LOG.error("Drawing over the light renderer's light failed: what Glowline drew there is drawn "
                + "within the frame from now on", failure);
            renderer.stopDrawingOverLight();
        }
    }
}

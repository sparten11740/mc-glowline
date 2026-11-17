package dev.glowline.controller.client;

import dev.glowline.client.DrawingClock;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.PanelBlockEntity;
import java.util.function.Consumer;

/**
 * Where controllers' runs cast real coloured light (docs/plan.md 4.6, decision 12): one sink on a client, Glowline's
 * own casting none, until an integration whose mod draws coloured light takes its place where that mod is loaded. Each
 * client tick of a panel, whether or not it is in view, the light its runs give is handed to the sink, so that light
 * goes on falling on what is in view though the panel and its runs are not; each frame a panel is drawn, the halo is
 * drawn round each piece as strongly as the sink did not show its light, asked once that light is drawn ({@link
 * HaloDrawing}), so the halo fades out as the light fades in and back: as quads the sink draws over the light it lays
 * on the picture, while it lays any, else within the frame's pass. A panel leaving the client's level, broken or
 * unloaded, has its light taken away.
 */
public final class GlowLights {
    /** What casts the light of controllers' runs. */
    public interface Sink {
        /** Casts the light a panel's runs give now, as a frame of them has it, each client tick of the panel. */
        void cast(PanelBlockEntity panel, RunLights.Frame frame);

        /** How strongly the light cast for each piece of a panel's runs shows in the frame being drawn, when asked. */
        Shown shown(PanelBlockEntity panel);

        /** Takes the light of a panel's runs away, the panel gone from the client's level. */
        void gone(PanelBlockEntity panel);

        /**
         * Whether it lays light on the picture of the frame being drawn and then draws the quads it is given over that
         * light ({@link #drawingOverLight}), so the halos wait for that moment: drawn within the frame's pass, they
         * would be in the picture as the light is laid over it, taken for the colour of the floor beneath and lit too.
         */
        boolean drawsOverLight();

        /**
         * Has the corners of quads written each frame it lays light on the picture, once it has, while {@link
         * #drawsOverLight} holds, into the quads it then draws over that light, blended by their opacity: each corner
         * in blocks from the camera, as the level's renderers place what they draw from 1.21.1, the oldest Minecraft
         * a light renderer draws on, where the view's turn is left to the game.
         */
        void drawingOverLight(Consumer<VertexSink> drawing);
    }

    /**
     * How strongly a sink showed the light of each piece of a panel's runs, each by its place among a frame's pieces
     * ({@link RunLights.Frame#pieces}), so the halo is drawn round each piece as strongly as its light is missing: a
     * light renderer may draw some of a run's light and not the rest, as when it has more lights to draw than it takes,
     * and fades each light in and out as it takes it up or leaves it out.
     */
    @FunctionalInterface
    public interface Shown {
        /** No piece's light shown, so the whole run keeps its halo. */
        Shown NONE = piece -> 0;

        /** How strongly the light of the piece at that place showed, from 0 (not at all) to 1 (whole). */
        float shown(int piece);
    }

    /** The sink that casts no light, so every panel draws its halo within the frame's pass. */
    private static final Sink NONE = new Sink() {
        @Override
        public void cast(PanelBlockEntity panel, RunLights.Frame frame) {
        }

        @Override
        public Shown shown(PanelBlockEntity panel) {
            return Shown.NONE;
        }

        @Override
        public void gone(PanelBlockEntity panel) {
        }

        @Override
        public boolean drawsOverLight() {
            return false;
        }

        @Override
        public void drawingOverLight(Consumer<VertexSink> drawing) {
        }
    };

    /** No corners to write, until something is handed over to be drawn over a sink's light. */
    private static final Consumer<VertexSink> NOTHING = corners -> {
    };

    /** The sink in use: set as the client starts, on whichever thread its loader starts mods on, read as it draws. */
    private static volatile Sink sink = NONE;
    /**
     * What writes the corners of what is drawn over the light a sink lays on the picture, each frame it does: the
     * halos', handed over as the client starts, whether before or after a sink takes the place of none.
     */
    private static volatile Consumer<VertexSink> overLight = NOTHING;

    private GlowLights() {
    }

    /** Has a sink cast the light of every panel's runs from now on, in place of none, and draw over that light. */
    public static void castThrough(Sink lights) {
        sink = lights;
        lights.drawingOverLight(GlowLights::drawOverLight);
    }

    /**
     * Each client tick of a panel, whether or not it is in view: the light its runs give now, as they are drawn at this
     * moment, handed to the sink, where one casts any.
     */
    static void tick(PanelBlockEntity panel) {
        Sink casting = sink;
        if (casting != NONE) {
            casting.cast(panel, RunLights.of(panel, PanelLook.of(panel).control(), DrawingClock.ticks()));
        }
    }

    /** How strongly the light cast for each piece of a panel's runs shows in the frame being drawn, when asked. */
    static Shown shown(PanelBlockEntity panel) {
        return sink.shown(panel);
    }

    /** Takes the light of a panel's runs away, the panel gone from the client's level. */
    static void gone(PanelBlockEntity panel) {
        sink.gone(panel);
    }

    /**
     * Whether the sink lays light on the frame being drawn and draws what is handed over to be drawn over that light
     * then, not within the frame's pass: never where only halos show runs' light.
     */
    static boolean drawsOverLight() {
        return sink.drawsOverLight();
    }

    /**
     * Has corners written into what the sink draws over the light it lays on the picture, each frame it does, each in
     * blocks from the camera: the halos'.
     */
    static void drawingOverLight(Consumer<VertexSink> drawing) {
        overLight = drawing;
    }

    /** Writes what was handed over into what the sink draws over its light, once it has laid that light. */
    private static void drawOverLight(VertexSink corners) {
        overLight.accept(corners);
    }
}

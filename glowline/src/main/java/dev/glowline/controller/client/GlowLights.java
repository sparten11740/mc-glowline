package dev.glowline.controller.client;

import dev.glowline.client.DrawingClock;
import dev.glowline.controller.PanelBlockEntity;

/**
 * Where controllers' runs cast real coloured light (docs/plan.md 4.6, decision 12): one sink on a client, Glowline's
 * own casting none, until an integration whose mod draws coloured light takes its place where that mod is loaded. Each
 * client tick of a panel, whether or not it is in view, the light its runs give is handed to the sink, so that light
 * goes on falling on what is in view though the panel and its runs are not; each frame a panel is drawn, its renderer
 * asks the sink which pieces' light it shows and draws the halo round the rest; a panel leaving the client's level,
 * broken or unloaded, has its light taken away.
 */
public final class GlowLights {
    /** What casts the light of controllers' runs. */
    public interface Sink {
        /** Casts the light a panel's runs give now, as a frame of them has it, each client tick of the panel. */
        void cast(PanelBlockEntity panel, RunLights.Frame frame);

        /** Which pieces of the light cast for a panel's runs showed in the last frame drawn. */
        Cast shown(PanelBlockEntity panel);

        /** Takes the light of a panel's runs away, the panel gone from the client's level. */
        void gone(PanelBlockEntity panel);

        /**
         * How far beyond a panel's runs the light it casts may fall, in blocks, so the panel goes on being drawn, and
         * its light cast, while any of that light may be seen, though the runs themselves are out of view.
         */
        default double reach() {
            return 0;
        }
    }

    /**
     * Which pieces of a frame's light a sink shows, each by its place among the frame's pieces ({@link
     * RunLights.Frame#pieces}), so the halo is drawn round the rest: a light renderer may draw some of a run's light
     * and not the rest, as when it has more lights to draw than it takes.
     */
    @FunctionalInterface
    public interface Cast {
        /** No piece's light shown, so the whole run keeps its halo. */
        Cast NONE = piece -> false;

        /** Whether the light of the piece at that place shows. */
        boolean shows(int piece);
    }

    /** The sink that casts no light, so every panel draws its halo. */
    private static final Sink NONE = new Sink() {
        @Override
        public void cast(PanelBlockEntity panel, RunLights.Frame frame) {
        }

        @Override
        public Cast shown(PanelBlockEntity panel) {
            return Cast.NONE;
        }

        @Override
        public void gone(PanelBlockEntity panel) {
        }
    };

    /** The sink in use: set as the client starts, on whichever thread its loader starts mods on, read as it draws. */
    private static volatile Sink sink = NONE;

    private GlowLights() {
    }

    /** Has a sink cast the light of every panel's runs from now on, in place of none. */
    public static void castThrough(Sink lights) {
        sink = lights;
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

    /** Which pieces of the light cast for a panel's runs showed in the last frame drawn. */
    static Cast shown(PanelBlockEntity panel) {
        return sink.shown(panel);
    }

    /** How far beyond a panel's runs the light cast for them may fall, in blocks; none where none is cast. */
    static double reach() {
        return sink.reach();
    }

    /** Takes the light of a panel's runs away, the panel gone from the client's level. */
    static void gone(PanelBlockEntity panel) {
        sink.gone(panel);
    }
}

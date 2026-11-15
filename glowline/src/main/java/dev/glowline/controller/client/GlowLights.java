package dev.glowline.controller.client;

import dev.glowline.controller.PanelBlockEntity;

/**
 * Where controllers' runs cast real coloured light (docs/plan.md 4.6, decision 12): one sink on a client, Glowline's
 * own casting none, until an integration whose mod draws coloured light takes its place where that mod is loaded. Each
 * frame a panel is drawn, its renderer hands the sink the light its runs give and draws their halo only where the sink
 * cast none; a panel leaving the client's level, broken or unloaded, has its light taken away.
 */
public final class GlowLights {
    /** What casts the light of controllers' runs. */
    public interface Sink {
        /** Casts the light a panel's runs give now, as a frame of them has it; whether it cast any. */
        boolean cast(PanelBlockEntity panel, RunLights.Frame frame);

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

    /** The sink that casts no light, so every panel draws its halo. */
    private static final Sink NONE = new Sink() {
        @Override
        public boolean cast(PanelBlockEntity panel, RunLights.Frame frame) {
            return false;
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

    /** Casts the light a panel's runs give now, as a frame of them has it; whether any was cast. */
    public static boolean cast(PanelBlockEntity panel, RunLights.Frame frame) {
        return sink.cast(panel, frame);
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

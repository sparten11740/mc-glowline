package dev.glowline.controller.client;

import dev.glowline.client.DrawingClock;
import dev.glowline.controller.PanelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Where controllers' runs cast real colored light (docs/plan.md 4.6, decision 12): one sink on a client, Glowline's
 * own casting none, until an integration whose mod draws colored light takes its place where that mod is loaded. Each
 * client tick of a panel, whether or not it is in view, the light its runs give is handed to the sink, so that light
 * goes on falling on what is in view though the panel and its runs are not; each frame a panel is drawn, the halo is
 * drawn round each piece as strongly as the sink did not show its light, asked once that light is drawn ({@link
 * HaloDrawing}), so the halo fades out as the light fades in and back. A panel leaving the client's level, broken or
 * unloaded, has its light taken away. A run nothing lights casts its light the same way, each tick it is near, owned by
 * the run in place of a panel ({@link LooseRuns}).
 */
public final class GlowLights {
    /**
     * What casts the light of runs: each owned by what lights it, a panel or the run itself where nothing does, kept by
     * the sink no longer than its owner.
     */
    public interface Sink {
        /**
         * Casts the light an owner's runs give now, as a frame of them has it, laid out from a corner in a level, each
         * client tick of the owner.
         */
        void cast(Object owner, Level level, BlockPos corner, RunLights.Frame frame);

        /**
         * How strongly the light cast for each piece of an owner's runs shows in the frame being drawn, when asked: the
         * owner's, as a frame of its runs laid out from a corner in a level has them, so that before its first cast, a
         * run changing hands, the light the last owner gave up over the same strips counts, still lit.
         */
        Shown shown(Object owner, Level level, BlockPos corner, RunLights.Frame frame);

        /** Takes the light of an owner's runs away: the panel gone from the client's level, or the run broken. */
        void gone(Object owner);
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

    /** The sink that casts no light, so every panel keeps its whole halo. */
    private static final Sink NONE = new Sink() {
        @Override
        public void cast(Object owner, Level level, BlockPos corner, RunLights.Frame frame) {
        }

        @Override
        public Shown shown(Object owner, Level level, BlockPos corner, RunLights.Frame frame) {
            return Shown.NONE;
        }

        @Override
        public void gone(Object owner) {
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

    /** Puts it back as a client starts it, casting through no sink: for each unit test, which share one JVM. */
    public static void reset() {
        sink = NONE;
    }

    /**
     * Each client tick of a panel, whether or not it is in view: the light its runs give now, as they are drawn at this
     * moment, handed to the sink, where one casts any, the runs nothing lights walked again first where they changed,
     * so a run the panel takes over has given its light up for the panel to take on ({@link LooseRuns#walkBefore}).
     */
    static void tick(PanelBlockEntity panel) {
        Sink casting = sink;
        Level level = panel.getLevel();
        if (casting != NONE && level != null) {
            LooseRuns.walkBefore(level);
            casting.cast(panel, level, panel.getBlockPos(),
                RunLights.of(panel, PanelLook.of(panel).control(), DrawingClock.ticks()));
        }
    }

    /** Casts the light a run nothing lights gives now, each tick it is near, owned by the run itself. */
    static void cast(Object run, Level level, BlockPos corner, RunLights.Frame frame) {
        sink.cast(run, level, corner, frame);
    }

    /** How strongly the light cast for each piece of a panel's runs shows in the frame being drawn, when asked. */
    static Shown shown(PanelBlockEntity panel, RunLights.Frame frame) {
        Level level = panel.getLevel();
        return level == null ? Shown.NONE : sink.shown(panel, level, panel.getBlockPos(), frame);
    }

    /**
     * How strongly the light cast for each piece of a run nothing lights shows in the frame being drawn, when asked:
     * the run's, as its frame laid out from its corner in a level has them.
     */
    static Shown shown(Object run, Level level, BlockPos corner, RunLights.Frame frame) {
        return sink.shown(run, level, corner, frame);
    }

    /** Takes the light of an owner's runs away: the panel gone from the client's level, or the run broken or far. */
    static void gone(Object owner) {
        sink.gone(owner);
    }
}

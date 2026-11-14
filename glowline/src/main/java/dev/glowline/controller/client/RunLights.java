package dev.glowline.controller.client;

import dev.glowline.client.CalmLights;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.RunPixels;
import dev.glowline.controller.rules.Alarm;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.StripRuns;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * The light a controller draws over its runs each frame (docs/plan.md 4.3 to 4.6), over every bar of every strip a box
 * a hair larger, in the colour the run shows that strip now, as bright as the controller's glow looks, covering the
 * strip's own mesh, which therefore never changes: while its mode moves; while a wave of light runs out along its runs
 * from the panel, as it is placed and after every change, so a player sees what it drives; and while the player's
 * crosshair has rested a moment on a swatch, a sun or a mode, previewing it on the run for that player alone, until a
 * touch sets it. The client walks the runs itself, from the strips beside the controller, on its own level, again every
 * second, so a strip laid or broken joins in; each strip is known by how far along its run from the controller it lies,
 * as modes and waves count. What it watches of each controller is kept while the controller is.
 */
public final class RunLights {
    /** A bar lit, as a box in blocks from the controller's corner, and its colour now, opaque. */
    public record Lit(AABB box, int argb) {
    }

    /**
     * A bar of a run: its box from the controller's corner, how far along the run its strip lies, and its own colour.
     */
    private record Bar(AABB box, int step, int own) {
    }

    /**
     * A controller's runs as last walked: its bars, how long the longest run is, when, by the drawing clock, and the
     * runs' own colours a computer had set then.
     */
    private record Walked(List<Bar> bars, int length, double at, RunPixels pixels) {
    }

    /**
     * What is watched of a controller: the touches on it and the pulses redstone had sent it as last seen, when the
     * last wave set out, the tile last looked at and since when, all by the drawing clock.
     */
    private record Watch(int touches, int pulses, double waveFrom, int looked, double lookedSince) {
    }

    /** How far a lit box stands out from the bar it covers, in blocks, so it is drawn over the strip's own mesh. */
    private static final double COVER = 0.002;
    /** How often a controller's runs are walked again, in ticks. */
    private static final double WALK_TICKS = 20;
    /** How many ticks of the clock apart controllers' modes may start, so parallel runs never move as one stripe. */
    private static final int PHASES = 997;
    /**
     * A wave: how long it takes to run the length of its run, in ticks, and the fewest strips it runs a tick; how many
     * ticks its band takes to pass a strip, rising and falling, so it never flashes; how far toward white it brightens
     * a strip, as a share; and how long after a panel is placed a client first seeing it still shows its wave, in
     * ticks.
     */
    private static final double WAVE_TICKS = 30;
    private static final double WAVE_LEAST_SPEED = 0.5;
    private static final double WAVE_RISE_TICKS = 4;
    private static final double WAVE_WHITE = 0.55;
    private static final long WAVE_FRESH = 20;
    /** How long the crosshair rests on a control before the run previews it, in ticks. */
    private static final double PREVIEW_TICKS = 10;

    private static final Map<PanelBlockEntity, Walked> WALKED = new WeakHashMap<>();
    private static final Map<PanelBlockEntity, Watch> WATCHED = new WeakHashMap<>();

    private RunLights() {
    }

    /**
     * The bars a controller lights now, at so many ticks of the drawing clock, the player's crosshair resting on one of
     * its tiles (or none, -1); none while its run is still and settled, its own mesh showing it.
     */
    public static List<Lit> of(PanelBlockEntity panel, int looked, double ticks) {
        Level level = panel.getLevel();
        if (level == null) {
            return List.of();
        }
        Watch watch = watch(panel, level, looked, ticks);
        LightSetting shown = previewed(panel, watch, ticks);
        boolean drawnOver = shown.redstone() == RedstoneSetting.GAUGE || shown.redstone() == RedstoneSetting.DIMMER;
        boolean still = !shown.mode().moving() && shown.equals(panel.shown()) && !drawnOver && !panel.alarmed();
        double waved = ticks - watch.waveFrom();
        if (still && waved > WAVE_TICKS * 2 + WALK_TICKS) {
            return List.of();
        }
        Walked walked = walked(panel, level, ticks);
        if (still && waved > waveTicks(walked.length())) {
            return List.of();
        }
        double time = ticks + Math.floorMod(panel.getBlockPos().hashCode(), PHASES);
        boolean calm = CalmLights.on() || panel.calmWorld();
        int partner = PanelControls.partner(shown.colour()).rgb();
        float looks = shown.redstone() == RedstoneSetting.DIMMER
            ? panel.signal() / (float) RedstoneSetting.STRONGEST : shown.glow().looks();
        double gauge = shown.redstone() == RedstoneSetting.GAUGE
            ? panel.signal() / (double) RedstoneSetting.STRONGEST * (walked.length() + 1) : Double.MAX_VALUE;
        List<Lit> lit = new ArrayList<>(walked.bars().size());
        for (Bar bar : walked.bars()) {
            int colour = shown.colour() == null ? bar.own() : shown.colour().rgb();
            double gauged = bar.step() < gauge ? 1 : Mode.FLOOR;
            int rgb = panel.alarmed() ? Alarm.light(time, calm)
                : Mode.scaled(shown.mode().light(time, bar.step(), walked.length(), colour, partner, calm),
                    looks * gauged);
            double wave = WAVE_WHITE * band(waved, bar.step(), walked.length());
            lit.add(new Lit(bar.box(), 0xFF000000 | Mode.mixed(rgb, 0xFFFFFF, wave)));
        }
        return lit;
    }

    /**
     * What is watched of a controller, brought up to now: a new wave set out where its face was touched or redstone
     * sent a pulse, never for a change asked from afar, so a computer cannot set waves running, or where it was placed
     * a moment ago and this client sees it for the first time; the tile looked at, and since when.
     */
    private static Watch watch(PanelBlockEntity panel, Level level, int looked, double ticks) {
        Watch was = WATCHED.get(panel);
        double waveFrom;
        if (was == null) {
            boolean fresh = level.getGameTime() - panel.placedTime() <= WAVE_FRESH;
            waveFrom = fresh ? ticks : Double.NEGATIVE_INFINITY;
        } else {
            boolean same = was.touches() == panel.touches() && was.pulses() == panel.pulses();
            waveFrom = same ? was.waveFrom() : ticks;
        }
        double since = was != null && was.looked() == looked ? was.lookedSince() : ticks;
        Watch now = new Watch(panel.touches(), panel.pulses(), waveFrom, looked, since);
        WATCHED.put(panel, now);
        return now;
    }

    /**
     * What the run shows: the controller's setting as redstone has it, or what the control the crosshair has rested on
     * would make it.
     */
    private static LightSetting previewed(PanelBlockEntity panel, Watch watch, double ticks) {
        List<PanelControls.Control> controls = PanelControls.controls(panel.page());
        boolean resting = watch.looked() >= 0 && watch.looked() < controls.size()
            && ticks - watch.lookedSince() >= PREVIEW_TICKS && !controls.get(watch.looked()).locked(panel.setting());
        return resting ? panel.shownWith(controls.get(watch.looked()).changed(panel.setting())) : panel.shown();
    }

    /** How far a wave so many ticks out brightens a strip so many joints along a run so long: 0 to 1. */
    private static double band(double waved, int step, int length) {
        double speed = Math.max(WAVE_LEAST_SPEED, length / WAVE_TICKS);
        double width = WAVE_RISE_TICKS * speed;
        double front = waved * speed - width;
        return Math.max(0, 1 - Math.abs(front - step) / width);
    }

    /** How long a wave takes to run past the end of a run so long, its band and all, in ticks. */
    private static double waveTicks(int length) {
        double speed = Math.max(WAVE_LEAST_SPEED, length / WAVE_TICKS);
        return (length + 2 * WAVE_RISE_TICKS * speed) / speed;
    }

    /** A controller's runs, walked again where they were last walked over a second ago. */
    private static Walked walked(PanelBlockEntity panel, Level level, double ticks) {
        Walked walked = WALKED.get(panel);
        boolean stale = walked == null || ticks - walked.at() > WALK_TICKS || ticks < walked.at()
            || !walked.pixels().equals(panel.pixels());
        if (stale) {
            walked = walk(level, panel, ticks);
            WALKED.put(panel, walked);
        }
        return walked;
    }

    /** Walks a controller's runs on a client's level: every bar of each strip, from the controller's corner. */
    private static Walked walk(Level level, PanelBlockEntity panel, double ticks) {
        Map<BlockPos, Integer> steps = new HashMap<>();
        int length = 0;
        for (Direction side : Direction.values()) {
            StripRuns.Run run = StripLights.runOf(level, panel.getBlockPos().relative(side),
                GlowlineConfig.get().runLength());
            length = Math.max(length, run.length());
            run.steps().forEach((strip, step) -> steps.merge(strip, step, Math::min));
        }
        List<Bar> bars = new ArrayList<>();
        steps.forEach((strip, step) -> addBars(level, panel, strip, step, bars));
        return new Walked(List.copyOf(bars), length, ticks, panel.pixels());
    }

    /**
     * Adds a strip's bars, by its fewest joints from the controller however many of its sides the run is reached from,
     * in its own colour: the one a computer set for its place along the run, else the one it was laid in.
     */
    private static void addBars(Level level, PanelBlockEntity panel, BlockPos strip, int step, List<Bar> bars) {
        StripColour pixel = panel.pixels().colour(step);
        int own = (pixel != null ? pixel : StripLights.ownColour(level, strip)).rgb();
        BlockPos offset = strip.subtract(panel.getBlockPos());
        StripLights.bars(level, strip).forEach(box -> bars.add(new Bar(box.inflate(COVER)
            .move(offset.getX(), offset.getY(), offset.getZ()), step, own)));
    }
}

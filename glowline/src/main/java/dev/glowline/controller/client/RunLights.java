package dev.glowline.controller.client;

import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.rules.Mode;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.StripRuns;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * The light a controller's moving mode draws over its runs each frame (docs/plan.md 4.6): over every bar of every strip
 * a box a hair larger, in the colour the mode gives that strip now, as bright as the controller's glow looks, covering
 * the strip's own mesh, which therefore never changes while the mode runs. The client walks the runs itself, from the
 * strips beside the controller, on its own level, again every second, so a strip laid or broken joins in; each strip is
 * known by how far it lies along its run from the controller, as the mode counts. Each controller's runs are kept while
 * the controller is.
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

    /** A controller's runs as last walked: its bars, how long the longest run is, and when, by the drawing clock. */
    private record Walked(List<Bar> bars, int length, double at) {
    }

    /** How far a lit box stands out from the bar it covers, in blocks, so it is drawn over the strip's own mesh. */
    private static final double COVER = 0.002;
    /** How often a controller's runs are walked again, in ticks. */
    private static final double WALK_TICKS = 20;
    /** How many ticks of the clock apart controllers' modes may start, so parallel runs never move as one stripe. */
    private static final int PHASES = 997;

    private static final Map<PanelBlockEntity, Walked> WALKED = new WeakHashMap<>();

    private RunLights() {
    }

    /** The bars a controller's mode lights now, at so many ticks of the drawing clock; none while it is still. */
    public static List<Lit> of(PanelBlockEntity panel, double ticks) {
        LightSetting setting = panel.setting();
        Level level = panel.getLevel();
        if (!setting.mode().moving() || level == null) {
            return List.of();
        }
        Walked walked = WALKED.get(panel);
        if (walked == null || ticks - walked.at() > WALK_TICKS || ticks < walked.at()) {
            walked = walk(level, panel.getBlockPos(), ticks);
            WALKED.put(panel, walked);
        }
        double time = ticks + Math.floorMod(panel.getBlockPos().hashCode(), PHASES);
        int partner = PanelControls.partner(setting.colour()).rgb();
        float looks = setting.glow().looks();
        List<Lit> lit = new ArrayList<>(walked.bars().size());
        for (Bar bar : walked.bars()) {
            int colour = setting.colour() == null ? bar.own() : setting.colour().rgb();
            int rgb = setting.mode().light(time, bar.step(), walked.length(), colour, partner);
            lit.add(new Lit(bar.box(), 0xFF000000 | Mode.scaled(rgb, looks)));
        }
        return lit;
    }

    /** Walks a controller's runs on a client's level: every bar of each strip, from the controller's corner. */
    private static Walked walk(Level level, BlockPos panel, double ticks) {
        List<Bar> bars = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        int length = 0;
        for (Direction side : Direction.values()) {
            StripRuns.Run run = StripLights.runOf(level, panel.relative(side), GlowlineConfig.get().runLength());
            length = Math.max(length, run.length());
            run.steps().forEach((strip, step) -> addBars(level, panel, strip, step, seen, bars));
        }
        return new Walked(List.copyOf(bars), length, ticks);
    }

    /** Adds a strip's bars, once, however many of the controller's sides its run is reached from. */
    private static void addBars(Level level, BlockPos panel, BlockPos strip, int step, Set<BlockPos> seen,
        List<Bar> bars) {
        if (!seen.add(strip)) {
            return;
        }
        int own = StripLights.ownColour(level, strip).rgb();
        BlockPos offset = strip.subtract(panel);
        StripLights.bars(level, strip).forEach(box -> bars.add(new Bar(box.inflate(COVER)
            .move(offset.getX(), offset.getY(), offset.getZ()), step, own)));
    }
}

package dev.glowline.controller.client;

import dev.glowline.client.CalmLights;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelStatus;
import dev.glowline.controller.RunPixels;
import dev.glowline.controller.rules.LookFade;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.controller.rules.RunLook;
import dev.glowline.strip.StripColor;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.Glow;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The light a controller draws over its runs each frame (docs/plan.md 4.3 to 4.6), over every bar of every strip, and
 * every bit filling a corner where one goes on round the outside of a block, a box a hair larger, in the color the run
 * shows that strip now, as bright as the controller's glow looks, covering the strip's own mesh, which therefore never
 * changes: while its mode moves; while a wave of light runs out along its runs from the panel, as it is placed and
 * after every change, so a player sees what it drives; and while the player's crosshair has rested a moment on a
 * swatch, a sun or a mode, previewing it on the run for that player alone, until a touch sets it; and after any change
 * to what the run shows, whatever made it (a touch, redstone, a computer, power or the alarm), which fades in over a
 * few ticks ({@link LookFade}) rather than switching in a frame (plan 4.5), until the strips' own meshes have surely
 * followed it from the server. The client walks the runs itself, from the strips beside the controller, on its own
 * level, again every second, so a strip laid or broken joins in, and at once when strips tell it what lights them
 * changed, so a panel placed beside strips nothing lit takes their halo and light over in the frame they are told it
 * lights them, with no gap; each strip is known by how far along its run from the controller it lies, as modes and
 * waves count. Each frame also carries the light the runs cast, from straight pieces of them worked out once a walk
 * ({@link RunStretches}), for a sink of real colored light ({@link GlowLights}), fading as the bars do. What it watches
 * of each controller is kept while the controller is.
 */
public final class RunLights {
    /** A bar lit, as a box in blocks from the controller's corner, and its color now, opaque. */
    public record Lit(AABB box, int argb) {
    }

    /**
     * A bar of a run: the boxes it is lit by from the controller's corner, its own and, with a strip's first bar, those
     * of the bits the strip fills corners with; how far along the run its strip lies, its own color, the quads of its
     * halo ({@link Halos}), and the bar as it lies, for the pieces its light comes from.
     */
    private record Bar(List<AABB> boxes, int step, int own, List<Halos.Quad> halo, RunStretches.Bar laid) {
    }

    /**
     * What a frame draws of a controller's runs: the bars lit over its strips, and the halo round each bar; and for a
     * sink of real colored light, how brightly the runs glow (the brighter look's glow while one fades into another),
     * the straight pieces of them their light comes from, and each bar's light now, as red, green and blue, by its
     * place among the bars walked.
     */
    public record Frame(List<Lit> lit, List<Halo> halos, Glow glow, List<RunStretches.Piece> pieces, int[] lights) {
        /** A frame of no runs at all. */
        public static final Frame NONE = new Frame(List.of(), List.of(), Glow.DARK, List.of(), new int[0]);

        /**
         * The light the runs cast now: each straight piece of them, its light running from its bars' at one end to
         * theirs at the other, so pieces meeting along a stretch meet in one light.
         */
        public List<Shine> shines() {
            return pieces.stream().map(piece -> new Shine(piece.from(), piece.to(), piece.facing(),
                RunStretches.color(piece.fromBars(), lights), RunStretches.color(piece.toBars(), lights))).toList();
        }

        /**
         * The halo of each bar as strongly as a sink did not show the light of the piece it lies in: whole round every
         * bar of a piece whose light it leaves out, none round a piece whose light it shows whole, and fading between
         * as the light fades in or out, so each bar shows its light one way or the other with no dark gap between.
         */
        public List<Halo> uncastHalos(GlowLights.Shown cast) {
            float[] shown = new float[lights.length];
            for (int piece = 0; piece < pieces.size(); piece++) {
                float strength = cast.shown(piece);
                for (int bar : pieces.get(piece).bars()) {
                    shown[bar] = strength;
                }
            }
            return halos.stream().map(halo -> halo.faded(1 - shown[halo.bar()])).filter(Halo::shows).toList();
        }
    }

    /**
     * A straight piece of a run's light now: its two ends, in blocks from the controller's corner; the way it faces,
     * one block long, out of the face its strips lie on or straight out of the corner corner strips lie in, or nothing
     * where it joins strips lying otherwise (see {@link RunStretches.Piece#facing}); and its light at each end, as red,
     * green and blue, running straight from the one to the other along it.
     */
    public record Shine(Vec3 from, Vec3 to, @Nullable Vec3 facing, int fromRgb, int toRgb) {
    }

    /**
     * A quad of a bar's halo, as {@link Halos} lays it out from the controller's corner, its color at the bar, the
     * bar's place among the bars walked, and how strongly it shows at each corner, as shares of that color.
     */
    public record Halo(float[] quad, int argb, int bar, float[] shares) {
        /** The same quad as strong as a share of it, from 0 for none to 1 for whole, by its color's opacity. */
        Halo faded(float share) {
            if (share >= 1) {
                return this;
            }
            int alpha = Math.round((argb >>> 24) * Math.max(0, share));
            return new Halo(quad, alpha << 24 | argb & 0xFFFFFF, bar, shares);
        }

        /** Whether it shows at all: not wholly clear. */
        boolean shows() {
            return argb >>> 24 > 0;
        }
    }

    /**
     * How a frame lights a controller's bars: the look it fades into from the one before, so far through, by the
     * drawing clock and the controller's phase, how long ago its last wave set out, and its longest run.
     */
    private record Look(LookFade<RunLook> fade, double share, double time, double waved, int length) {
        /** A bar's light now, as red, green and blue, a passing wave mixed in. */
        int light(Bar bar) {
            return withWave(RunLook.light(fade, share, time, bar.step(), length, bar.own()), bar);
        }

        /** A bar's color as it is painted over its strip now, a passing wave mixed in. */
        int paint(Bar bar) {
            return withWave(RunLook.paint(fade, share, time, bar.step(), length, bar.own()), bar);
        }

        /** A bar's color with a passing wave mixed in, brightening it toward white. */
        private int withWave(int rgb, Bar bar) {
            return Mode.mixed(rgb, 0xFFFFFF, WAVE_WHITE * band(waved, bar.step(), length));
        }
    }

    /**
     * A controller's runs as last walked: its bars, the most joints any strip it lights lies from it, when, by the
     * drawing clock, the runs' own colors a computer had set, whether it lit a run then and how many changes to what
     * lights strips its level had told then ({@link StripLights#litByChanges}); the straight pieces their light comes
     * from, each stretch whole and cut short; and whether the strips' own colors differ.
     */
    private record Walked(List<Bar> bars, int length, double at, RunPixels pixels, PanelStatus status, int litByChange,
        List<RunStretches.Piece> stretches, List<RunStretches.Piece> pieces, boolean ownColorsDiffer) {
        /**
         * The pieces the runs' light comes from as a look fades into another, so far through: short where either lights
         * them strip by strip until the fade is done, so what moves along them moves in their light too; else whole.
         */
        List<RunStretches.Piece> castBy(LookFade<RunLook> fade, double share) {
            boolean stripByStrip = fade.to().stripByStrip(ownColorsDiffer)
                || share < 1 && fade.from().stripByStrip(ownColorsDiffer);
            return stripByStrip ? pieces : stretches;
        }
    }

    /**
     * What is watched of a controller: the touches on it and the pulses redstone had sent it as last seen, when the
     * last wave set out, the tile last looked at and since when, all by the drawing clock.
     */
    private record Watch(int touches, int pulses, double waveFrom, @Nullable PanelControls.Control looked,
        double lookedSince) {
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
    /** How strongly a halo shows a run's color at the bar, at full brightness: 0 for none, 1 for opaque. */
    private static final double HALO_ALPHA = 0.4;
    /**
     * The most pieces of light a controller's runs cast, so one panel never takes more than its share of what a light
     * renderer draws at once; and the most strips a piece covers where the runs are lit strip by strip.
     */
    private static final int MOST_LIGHTS = 32;
    private static final int PIECE_STRIPS = 4;
    /**
     * The order a run's strips are taken in, by their packed positions: the same each walk, so its bars, and the pieces
     * its light is cast from, come in the same order, as a light renderer matches each light to the last by its place
     * in the list and would ease one across into another's place and color.
     */
    static final Comparator<BlockPos> BLOCK_ORDER = Comparator.comparingLong(BlockPos::asLong);
    /**
     * How long after the server has given strips their light their meshes are drawn anew in it, in ticks: the update
     * on its way and the strips' sections rebuilt, with time to spare.
     */
    private static final double REMESH_TICKS = 10;

    private static final Map<PanelBlockEntity, Walked> WALKED = new WeakHashMap<>();
    private static final Map<PanelBlockEntity, Watch> WATCHED = new WeakHashMap<>();
    private static final Map<PanelBlockEntity, LookFade<RunLook>> FADES = new WeakHashMap<>();

    private RunLights() {
    }

    /**
     * What a controller draws of its runs now, at so many ticks of the drawing clock, the player's crosshair resting on
     * one of its controls (or nothing): its bars lit, none while its run is still and settled, its own mesh showing it;
     * the halo round each bar, and the light the runs cast, always. Settled means its look has not changed for long
     * enough that its strips' meshes, which the server relights as it may, show it as the bars would.
     */
    public static Frame of(PanelBlockEntity panel, @Nullable PanelControls.Control looked, double ticks) {
        Level level = panel.getLevel();
        if (level == null) {
            return Frame.NONE;
        }
        Watch watch = watch(panel, level, looked, ticks);
        LightSetting shown = previewed(panel, watch, ticks);
        Walked walked = walked(panel, level, ticks);
        LookFade<RunLook> fade = faded(panel, look(panel, shown), ticks);
        double share = fade.share(ticks);
        double waved = ticks - watch.waveFrom();
        boolean drawnOver = shown.redstone() == RedstoneSetting.GAUGE || shown.redstone() == RedstoneSetting.DIMMER;
        boolean settled = !shown.mode().moving() && shown.equals(panel.shown()) && !drawnOver && !panel.alarmed()
            && waved > waveTicks(walked.length()) && fade.since(ticks) > meshesFollowTicks(walked);
        Look look = new Look(fade, share, ticks + Math.floorMod(panel.getBlockPos().hashCode(), PHASES), waved,
            walked.length());
        return framed(walked.bars(), look::light, look::paint, !settled, RunLook.glow(fade, share),
            walked.castBy(fade, share));
    }

    /**
     * What a run nothing lights draws, as a controller's still run in its strips' own colors would at a glow: no bars
     * lit over its strips, whose own meshes show it; the halo round each bar, and the light it casts from straight
     * pieces of it, strip by strip where its strips' colors differ. Its strips are known by how far along the run each
     * lies; its bars, halos and pieces are laid out from a corner, as a controller's are from its own.
     */
    public static Frame still(Level level, BlockPos corner, Map<BlockPos, Integer> strips, Glow glow) {
        List<Bar> bars = barsOf(level, corner, RunPixels.NONE, strips);
        List<RunStretches.Bar> laid = bars.stream().map(Bar::laid).toList();
        boolean ownColorsDiffer = bars.stream().map(Bar::own).distinct().count() > 1;
        RunLook look = new RunLook(RunLook.OWN_COLORS, Mode.STILL, PanelControls.partner(null).rgb(), glow,
            glow.looks(), RunLook.NO_GAUGE, CalmLights.on(), false);
        LookFade<RunLook> fade = LookFade.showing(look);
        int length = strips.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        ToIntFunction<Bar> light = bar -> RunLook.light(fade, 1, 0, bar.step(), length, bar.own());
        return framed(bars, light, light, false, glow,
            RunStretches.of(laid, ownColorsDiffer ? PIECE_STRIPS : Integer.MAX_VALUE, MOST_LIGHTS));
    }

    /**
     * A frame of bars in their light now: each bar's light and its halo in it, and its boxes over its strip in the
     * color it is painted where it is drawn over, with how brightly the runs glow and the pieces their light comes
     * from.
     */
    private static Frame framed(List<Bar> bars, ToIntFunction<Bar> light, ToIntFunction<Bar> paint, boolean drawnOver,
        Glow glow, List<RunStretches.Piece> pieces) {
        int[] lights = new int[bars.size()];
        List<Lit> lit = new ArrayList<>(drawnOver ? lights.length : 0);
        List<Halo> halos = new ArrayList<>(lights.length * 2);
        for (int at = 0; at < lights.length; at++) {
            Bar bar = bars.get(at);
            int rgb = light.applyAsInt(bar);
            lights[at] = rgb;
            if (drawnOver) {
                int painted = 0xFF000000 | paint.applyAsInt(bar);
                bar.boxes().forEach(box -> lit.add(new Lit(box, painted)));
            }
            for (Halos.Quad quad : bar.halo()) {
                halos.add(new Halo(quad.corners(), haloColor(rgb), at, quad.shares()));
            }
        }
        return new Frame(lit, halos, glow, pieces, lights);
    }

    /**
     * How a controller lights its runs as it shows a setting, as {@link RunLook} has it: as bright as a dimmer's
     * signal, unless the controller cannot pay for its light, else as its glow looks.
     */
    private static RunLook look(PanelBlockEntity panel, LightSetting shown) {
        boolean dimmed = shown.redstone() == RedstoneSetting.DIMMER && panel.status() != PanelStatus.UNPOWERED;
        double looks = dimmed ? panel.signal() / (double) RedstoneSetting.STRONGEST : shown.glow().looks();
        double gauge = shown.redstone() == RedstoneSetting.GAUGE ? panel.gaugeShare() : RunLook.NO_GAUGE;
        int color = shown.color() == null ? RunLook.OWN_COLORS : shown.color().rgb();
        return new RunLook(color, shown.mode(), PanelControls.partner(shown.color()).rgb(), shown.glow(), looks,
            gauge, CalmLights.on() || panel.calmWorld(), panel.alarmed());
    }

    /**
     * The fade a controller's runs are drawn by, brought up to now as they show a look: the look shown whole where this
     * client first sees the controller.
     */
    private static LookFade<RunLook> faded(PanelBlockEntity panel, RunLook look, double ticks) {
        LookFade<RunLook> fade = FADES.getOrDefault(panel, LookFade.showing(look)).asked(look, ticks);
        FADES.put(panel, fade);
        return fade;
    }

    /**
     * How long after a change to what a controller's runs show their strips' own meshes surely show it too, in ticks:
     * as long as the server may take to give every strip its light, counting each bar as a strip, and then for their
     * meshes to be drawn anew.
     */
    private static double meshesFollowTicks(Walked walked) {
        return PanelBlockEntity.glowFollowsTicks(walked.bars().size()) + REMESH_TICKS;
    }

    /** A halo's color at the bar: the bar's light, as clear as it is dim, so a dark run casts none. */
    private static int haloColor(int rgb) {
        int brightest = Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF));
        int alpha = (int) Math.round(HALO_ALPHA * brightest);
        return alpha << 24 | rgb;
    }

    /**
     * What is watched of a controller, brought up to now: a new wave set out where its face was touched or redstone
     * sent a pulse, never for a change asked from afar, so a computer cannot set waves running, or where it was placed
     * a moment ago and this client sees it for the first time; the tile looked at, and since when.
     */
    private static Watch watch(PanelBlockEntity panel, Level level, @Nullable PanelControls.Control looked,
        double ticks) {
        Watch was = WATCHED.get(panel);
        double waveFrom;
        if (was == null) {
            boolean fresh = level.getGameTime() - panel.placedTime() <= WAVE_FRESH;
            waveFrom = fresh ? ticks : Double.NEGATIVE_INFINITY;
        } else {
            boolean same = was.touches() == panel.touches() && was.pulses() == panel.pulses();
            waveFrom = same ? was.waveFrom() : ticks;
        }
        double since = was != null && Objects.equals(was.looked(), looked) ? was.lookedSince() : ticks;
        Watch now = new Watch(panel.touches(), panel.pulses(), waveFrom, looked, since);
        WATCHED.put(panel, now);
        return now;
    }

    /**
     * What the run shows: the controller's setting as redstone has it, or what the control the crosshair has rested on
     * would make it.
     */
    private static LightSetting previewed(PanelBlockEntity panel, Watch watch, double ticks) {
        PanelControls.Control looked = watch.looked();
        boolean resting = looked != null && ticks - watch.lookedSince() >= PREVIEW_TICKS
            && !looked.locked(panel.setting());
        return resting ? panel.shownWith(looked.changed(panel.setting())) : panel.shown();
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

    /**
     * A controller's runs, walked again where they were last walked over a second ago, or before what lights strips in
     * its level last changed.
     */
    private static Walked walked(PanelBlockEntity panel, Level level, double ticks) {
        Walked walked = WALKED.get(panel);
        boolean stale = walked == null || ticks - walked.at() > WALK_TICKS || ticks < walked.at()
            || !walked.pixels().equals(panel.pixels()) || walked.status() != panel.status()
            || walked.litByChange() != StripLights.litByChanges(level);
        if (stale) {
            walked = walk(level, panel, ticks);
            WALKED.put(panel, walked);
        }
        return walked;
    }

    /**
     * Walks the strips a controller lights on the level it is drawn in, as its server told (see
     * {@link PanelBlockEntity#lit}), or, in a copy of the world such as a moving contraption's, whose strips name their
     * controller by its place in the world, every strip its runs reach: every bar of each strip, from the controller's
     * corner, and the straight pieces their light comes from.
     */
    private static Walked walk(Level level, PanelBlockEntity panel, double ticks) {
        Map<BlockPos, Integer> steps = panel.lit(level, level == Minecraft.getInstance().level);
        int length = steps.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        List<Bar> bars = barsOf(level, panel.getBlockPos(), panel.pixels(), steps);
        List<RunStretches.Bar> laid = bars.stream().map(Bar::laid).toList();
        boolean ownColorsDiffer = bars.stream().map(Bar::own).distinct().count() > 1;
        return new Walked(List.copyOf(bars), length, ticks, panel.pixels(), panel.status(),
            StripLights.litByChanges(level), RunStretches.of(laid, Integer.MAX_VALUE, MOST_LIGHTS),
            RunStretches.of(laid, PIECE_STRIPS, MOST_LIGHTS), ownColorsDiffer);
    }

    /** The bars of a run's strips, each by how far along the run it lies, in block order, laid out from a corner. */
    private static List<Bar> barsOf(Level level, BlockPos corner, RunPixels pixels, Map<BlockPos, Integer> strips) {
        List<Bar> bars = new ArrayList<>();
        strips.entrySet().stream().sorted(Map.Entry.comparingByKey(BLOCK_ORDER))
            .forEach(strip -> addBars(level, corner, pixels, strip.getKey(), strip.getValue(), strips.keySet(), bars));
        return bars;
    }

    /**
     * Adds a strip's bars, by its fewest joints from the controller however many of its sides the run is reached from,
     * laid out from a corner, in its own color: the one a computer set for its place along the run, else the one it
     * was laid in. The bits it fills corners with go with its first bar. A strip's halo on each face it lies on goes
     * with its first bar on that face, laid out once round the strip's middle ({@link Halos#around}); a corner strip's
     * beside each of its bars ({@link Halos#spread}).
     */
    private static void addBars(Level level, BlockPos corner, RunPixels pixels, BlockPos strip, int step,
        Set<BlockPos> run, List<Bar> bars) {
        StripColor pixel = pixels.color(step);
        int own = (pixel != null ? pixel : StripLights.ownColor(level, strip)).rgb();
        BlockPos offset = strip.subtract(corner);
        List<StripLights.Bar> laid = StripLights.bars(level, strip);
        Map<Direction, Set<Direction>> arms = new EnumMap<>(Direction.class);
        laid.stream().filter(bar -> bar.faces().size() == 1)
            .forEach(bar -> arms.computeIfAbsent(bar.face(), face -> EnumSet.noneOf(Direction.class)).add(bar.edge()));
        List<AABB> corners = StripLights.corners(level, strip).stream()
            .map(bit -> bit.move(offset.getX(), offset.getY(), offset.getZ())).toList();
        for (StripLights.Bar bar : laid) {
            AABB box = bar.box().move(offset.getX(), offset.getY(), offset.getZ());
            Set<Direction> onFace = bar.faces().size() == 1 ? arms.remove(bar.face()) : null;
            List<Halos.Quad> halo = bar.faces().size() > 1 ? cornerHalo(level, strip, box, bar)
                : onFace == null ? List.of() : around(level, run, strip, offset, bar.face(), onFace);
            bars.add(new Bar(covers(box, bar == laid.get(0) ? corners : List.of()), step, own, halo,
                new RunStretches.Bar(box, bar.faces(), bar.edge(), strip)));
        }
    }

    /** The boxes lit over a bar and the bits filling corners that go with it, each a hair larger than it covers. */
    private static List<AABB> covers(AABB bar, List<AABB> corners) {
        return Stream.concat(Stream.of(bar), corners.stream()).map(box -> box.inflate(COVER)).toList();
    }

    /** A strip of a run's halo on a face it lies on, its bars running out from the face's middle the ways given. */
    private static List<Halos.Quad> around(Level level, Set<BlockPos> run, BlockPos strip, BlockPos offset,
        Direction face, Set<Direction> arms) {
        Set<Direction> open = EnumSet.noneOf(Direction.class);
        for (Direction way : Direction.values()) {
            if (way.getAxis() != face.getAxis() && spreadsOnto(level, strip, face, way)) {
                open.add(way);
            }
        }
        return Halos.around(Vec3.atLowerCornerOf(offset), face, arms, open,
            (one, other) -> spreadsOnto(level, strip.relative(one), face, other),
            (way, side) -> spreadsPlainly(level, run, strip.relative(way).relative(side), face, side.getOpposite()));
    }

    /**
     * Whether a strip of a run spreads its halo on a face onto the block beside it toward a side as it does along a
     * run's side: it lies flat on that face, no bar running out to that side, and the face goes on there.
     */
    private static boolean spreadsPlainly(Level level, Set<BlockPos> run, BlockPos strip, Direction face,
        Direction side) {
        List<StripLights.Bar> bars = StripLights.bars(level, strip);
        return run.contains(strip) && !bars.isEmpty()
            && bars.stream().allMatch(bar -> bar.faces().equals(List.of(face)) && bar.edge() != side)
            && spreadsOnto(level, strip, face, side);
    }

    /** A corner strip's bar's halo on each of the two faces it lies against at its block's edge. */
    private static List<Halos.Quad> cornerHalo(Level level, BlockPos strip, AABB box, StripLights.Bar bar) {
        return bar.faces().stream()
            .flatMap(face -> Halos.spread(box, face, bar.edge(), open(level, strip, face, bar.edge())).stream())
            .toList();
    }

    /**
     * Which sides of a corner strip's bar on a face that face goes on past the strip's block, across the bar, for its
     * halo to spread onto (docs/plan.md 4.6).
     */
    private static Halos.Open open(Level level, BlockPos strip, Direction face, Direction edge) {
        Direction.Axis across = Halos.across(face, edge);
        return new Halos.Open(spreadsOnto(level, strip, face, Direction.get(Direction.AxisDirection.NEGATIVE, across)),
            spreadsOnto(level, strip, face, Direction.get(Direction.AxisDirection.POSITIVE, across)));
    }

    /**
     * Whether a halo on a face of a block spreads onto the block beside it toward a side: that block shows no whole
     * face toward it, as a wall would, and holds no strip, whose own halo covers it, and the block behind that one
     * shows a whole face where the face goes on, as a floor does where no ledge drops away. Read as the run is walked,
     * so a block placed or broken there shows in the halo once the run is walked again, within a second.
     */
    private static boolean spreadsOnto(Level level, BlockPos from, Direction face, Direction side) {
        BlockPos beside = from.relative(side);
        BlockPos behind = beside.relative(face);
        return !level.getBlockState(beside).isFaceSturdy(level, beside, side.getOpposite(), SupportType.FULL)
            && !StripLights.isLaid(level, beside)
            && level.getBlockState(behind).isFaceSturdy(level, behind, face.getOpposite(), SupportType.FULL);
    }
}

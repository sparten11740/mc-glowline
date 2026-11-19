package dev.glowline.controller.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.client.DrawingClock;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.Glow;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The runs nothing lights on a client (docs/plan.md 4.6): strips laid with no panel beside them glow full in their own
 * colours, so they cast the halo and the coloured light a controller's still run in its strips' own colours would,
 * without one. Which strips nothing lights the strip feature tells as their block entities arrive, change and leave
 * ({@link StripLights#loose}); those near the player are walked into runs again as that changes, and once a second, as
 * a controller's runs are, so a strip turned to join one joins in. Once a tick, by the drawing clock, each run near the
 * player hands its light to the sink ({@link GlowLights}) as a panel does, owned by the run itself, and each frame its
 * halo joins the panels' ({@link HaloDrawing}); a run broken, joined to a panel, or left behind has its light taken
 * away. A run keeps its place by its lowest strip, so walking it again as it was changes its light, never its owner,
 * and a light renderer keeps easing it rather than fading it in anew.
 */
public final class LooseRuns {
    /** How far from the player a run nothing lights casts its light and draws its halo, in blocks. */
    private static final double REACH = 64;
    /** How often the runs nothing lights are walked again though nothing told of a change, in ticks. */
    private static final long WALK_TICKS = 20;

    /**
     * A run nothing lights: its lowest strip, which its bars and pieces are laid out from and which it is known by, and
     * what it draws now. It owns its light, so it keeps the same one while it lasts.
     */
    static final class Run {
        private final BlockPos corner;
        private RunLights.Frame frame;

        private Run(BlockPos corner, RunLights.Frame frame) {
            this.corner = corner;
            this.frame = frame;
        }

        /** What it draws over its strips, as a frame of a run has it, laid out from its corner. */
        RunLights.Frame frame() {
            return frame;
        }

        /** Its halos as drawn in a frame, by the pose the level is drawn in and where the camera is in it. */
        HaloDrawing.Drawn drawn(Matrix4f pose, Vec3 camera) {
            Matrix4f placed = new Matrix4f(pose).translate((float) (corner.getX() - camera.x),
                (float) (corner.getY() - camera.y), (float) (corner.getZ() - camera.z));
            return new HaloDrawing.Drawn(placed, frame, GlowLights.shown(this));
        }
    }

    /** The runs nothing lights near the player, by their lowest strips, as last walked, in the level last walked in. */
    private static final Map<BlockPos, Run> RUNS = new HashMap<>();
    @Nullable
    private static Level walkedIn;
    /** How many changes to the strips nothing lights had been told when they were last walked, and in what tick. */
    private static int walkedAtChange = -1;
    private static long walkedAtTick = Long.MIN_VALUE;
    /** The tick of the drawing clock the runs last cast their light in. */
    private static long castInTick = Long.MIN_VALUE;

    private LooseRuns() {
    }

    /** Has the runs nothing lights cast their light once a tick, by the drawing clock, as each frame begins. */
    static void register(ClientPlatform platform) {
        platform.frameBeginning(LooseRuns::frameBeginning);
    }

    /** The runs nothing lights near the player, for the frame's halos. */
    static List<Run> near() {
        return List.copyOf(RUNS.values());
    }

    /** As a frame begins, once a tick: the runs walked again where due, and each one's light cast. */
    private static void frameBeginning() {
        long tick = (long) Math.floor(DrawingClock.ticks());
        if (tick == castInTick) {
            return;
        }
        castInTick = tick;
        Minecraft game = Minecraft.getInstance();
        Level level = game.level;
        if (level == null || game.player == null) {
            forgetAll();
            return;
        }
        if (level != walkedIn || StripLights.looseChanges(level) != walkedAtChange
            || tick - walkedAtTick >= WALK_TICKS) {
            walk(level, game.player.position(), tick);
        }
        RUNS.values().forEach(run -> GlowLights.cast(run, level, run.corner, run.frame));
    }

    /**
     * Walks the strips nothing lights near the player into runs: each run walked from a strip no run has taken yet, as
     * far as a controller's runs reach, keeping only strips nothing lights and no run has taken, so a run longer than
     * that reach is split rather than any strip of it glowing twice; each known by its lowest strip, the same run as
     * before keeping its place with what it draws now, and a run no longer found having its light taken away.
     */
    private static void walk(Level level, Vec3 player, long tick) {
        if (level != walkedIn) {
            forgetAll();
        }
        walkedIn = level;
        walkedAtChange = StripLights.looseChanges(level);
        walkedAtTick = tick;
        Set<BlockPos> untaken = new HashSet<>(StripLights.loose(level));
        untaken.removeIf(strip -> !near(strip, player));
        Map<BlockPos, Run> found = new HashMap<>();
        while (!untaken.isEmpty()) {
            BlockPos strip = untaken.iterator().next();
            Map<BlockPos, Integer> run = runFrom(level, strip, untaken);
            untaken.removeAll(run.keySet());
            BlockPos corner = run.keySet().stream().min(Comparator.comparingLong(BlockPos::asLong)).orElse(strip);
            found.put(corner, placed(level, corner, run));
        }
        RUNS.keySet().stream().filter(corner -> !found.containsKey(corner)).toList()
            .forEach(corner -> GlowLights.gone(RUNS.remove(corner)));
        RUNS.putAll(found);
    }

    /** Whether a strip's block is within reach of the player, measured from its middle. */
    private static boolean near(BlockPos strip, Vec3 player) {
        double dx = strip.getX() + 0.5 - player.x;
        double dy = strip.getY() + 0.5 - player.y;
        double dz = strip.getZ() + 0.5 - player.z;
        return dx * dx + dy * dy + dz * dz <= REACH * REACH;
    }

    /**
     * The strips of the run a strip lies in that are still to be taken, the strip itself among them, each by how far
     * along the run from that strip it lies.
     */
    private static Map<BlockPos, Integer> runFrom(Level level, BlockPos strip, Set<BlockPos> untaken) {
        Map<BlockPos, Integer> steps = new HashMap<>(StripLights.runOf(level, strip, GlowlineConfig.get().runLength())
            .steps());
        steps.keySet().retainAll(untaken);
        steps.putIfAbsent(strip, 0);
        return steps;
    }

    /** The run at a corner, as it was known before with what it draws now, or anew: its owner kept while it lasts. */
    private static Run placed(Level level, BlockPos corner, Map<BlockPos, Integer> strips) {
        RunLights.Frame frame = RunLights.still(level, corner, strips, Glow.FULL);
        Run known = RUNS.get(corner);
        if (known == null) {
            return new Run(corner, frame);
        }
        known.frame = frame;
        return known;
    }

    /** Takes away every run's light, as the client leaves its level. */
    private static void forgetAll() {
        RUNS.values().forEach(GlowLights::gone);
        RUNS.clear();
        walkedIn = null;
        walkedAtChange = -1;
    }
}

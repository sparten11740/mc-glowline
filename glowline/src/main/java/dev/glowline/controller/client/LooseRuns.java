package dev.glowline.controller.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.client.DrawingClock;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.Glow;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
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
 * ({@link StripLights#loose}); those near the player are walked into runs again in the first frame after that changes,
 * so a run a panel takes over has its light let go, and the panel casts to take it on, before that frame is drawn with
 * the panel's, and once a second
 * besides, so a strip turned to join one, which tells its block entity nothing, joins in. Once a tick, by the drawing
 * clock, and as it is walked, each run near the player hands its light to the sink ({@link GlowLights}) as a panel
 * does, owned by the run itself, and each frame its halo joins the panels' ({@link HaloDrawing}); a run broken, taken
 * over by a panel, or left behind has its light taken away. A run near the player is walked whole, its strips far off
 * among it, and keeps its place by its first strip in block order, so walking it again as it was, as the player walks
 * along it or the runs are walked again, changes its light and never its owner, and a light renderer keeps easing it
 * rather than casting it anew, one light fading in over the other.
 */
public final class LooseRuns {
    /** How far from the player a run nothing lights casts its light and draws its halo, in blocks. */
    private static final double REACH = 64;
    /** How often the runs nothing lights are walked again though nothing told of a change, in ticks. */
    private static final long WALK_TICKS = 20;

    /**
     * A run nothing lights: its first strip in block order, which its bars and pieces are laid out from and which it
     * is known by, and what it draws now. It owns its light, so it keeps the same one while it lasts.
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
            return new HaloDrawing.Drawn(placed, frame, GlowLights.shown(this, walkedIn, corner, frame));
        }
    }

    /** The runs nothing lights near the player, by their first strips, as last walked, in the level last walked in. */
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

    /**
     * As a frame begins: once the strips nothing lights have changed, which their block entities tell as the client
     * ticks, or once a second, the runs walked again, and each panel that took over a run let go casts at once
     * ({@link #takersOf}); then, once a tick and as they are walked, each one's light cast.
     */
    private static void frameBeginning() {
        Minecraft game = Minecraft.getInstance();
        Level level = game.level;
        if (level == null || game.player == null) {
            forgetAll();
            return;
        }
        long tick = (long) Math.floor(DrawingClock.ticks());
        boolean changed = level != walkedIn || StripLights.looseChanges(level) != walkedAtChange;
        if (!changed && tick == castInTick) {
            return;
        }
        castInTick = tick;
        if (changed || tick - walkedAtTick >= WALK_TICKS) {
            takersOf(level, walk(level, game.player.position(), tick)).forEach(GlowLights::tick);
        }
        RUNS.values().forEach(run -> GlowLights.cast(run, level, run.corner, run.frame));
    }

    /**
     * Before a panel in a level casts its light: where the strips nothing lights have changed since they were last
     * walked, the runs walked again now, so that a run the panel takes over gives its light up before the panel casts,
     * for the panel to take on, though a client fallen behind runs the panel's tick before the next frame begins; given
     * up after, it found the panel cast anew already, two lights over the run for a moment.
     */
    static void walkBefore(Level level) {
        Minecraft game = Minecraft.getInstance();
        boolean changed = level != walkedIn || StripLights.looseChanges(level) != walkedAtChange;
        if (changed && level == game.level && game.player != null) {
            walk(level, game.player.position(), (long) Math.floor(DrawingClock.ticks()));
        }
    }

    /**
     * Walks the runs nothing lights that come near the player: each from the first of their strips near the player no
     * run has taken yet, as far as a controller's runs reach, whole, its strips far off among it, keeping only strips
     * nothing lights and no run has taken, so no strip glows twice; each known by its first strip in block order, which
     * the player walking along it does not change, the same run as before keeping its place with what it draws now,
     * and a run no longer found having its light taken away, which it answers. Only a run longer than a controller's
     * runs reach is split where the player stands.
     */
    private static List<Run> walk(Level level, Vec3 player, long tick) {
        if (level != walkedIn) {
            forgetAll();
        }
        walkedIn = level;
        walkedAtChange = StripLights.looseChanges(level);
        walkedAtTick = tick;
        Set<BlockPos> untaken = new HashSet<>(StripLights.loose(level));
        TreeSet<BlockPos> nearby = new TreeSet<>(RunLights.BLOCK_ORDER);
        untaken.stream().filter(strip -> near(strip, player)).forEach(nearby::add);
        Map<BlockPos, Run> found = new HashMap<>();
        while (!nearby.isEmpty()) {
            Map<BlockPos, Integer> run = runFrom(level, nearby.first(), untaken);
            untaken.removeAll(run.keySet());
            nearby.removeAll(run.keySet());
            BlockPos first = run.keySet().stream().min(RunLights.BLOCK_ORDER).orElseThrow();
            found.put(first, placed(level, first, run));
        }
        List<Run> letGo = RUNS.keySet().stream().filter(corner -> !found.containsKey(corner)).map(RUNS::get).toList();
        letGo.forEach(run -> GlowLights.gone(RUNS.remove(run.corner)));
        RUNS.putAll(found);
        return letGo;
    }

    /**
     * The panels lighting the runs a walk let go, each once: cast at once as the frame begins, so the light a run let
     * go is taken on in the frame it was let go in, never drawn fading meanwhile. A walk at a frame may come between
     * two of the client's ticks, as the server's word that a panel lights the strips can, and the panel's own tick, a
     * frame or more later, found the light let go faded that far: the floor beside a run a panel took over dipped 2.6
     * to 3.4 of red for a tick, its halo following the fading light (1.21.1-fabric and 1.21.11-neoforge, Luminel
     * 0.1.0-alpha.25, 30 Nov 2026).
     */
    private static Set<PanelBlockEntity> takersOf(Level level, List<Run> letGo) {
        return letGo.stream().map(run -> StripLights.litBy(level, run.corner)).filter(Objects::nonNull)
            .map(level::getBlockEntity).filter(PanelBlockEntity.class::isInstance).map(PanelBlockEntity.class::cast)
            .collect(Collectors.toCollection(LinkedHashSet::new));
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

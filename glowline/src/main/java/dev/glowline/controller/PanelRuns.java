package dev.glowline.controller;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * Which controller lights which strips in a level, on the server (docs/plan.md 4.1): each strip by the controller
 * lighting it, and each loaded controller by the strips it lights, so a change to strips finds the controllers whose
 * runs it touches without walking every controller's runs. Kept only while the game runs, and found again as
 * controllers load and walk their runs.
 */
final class PanelRuns {
    private static final Map<Level, PanelRuns> LEVELS = new WeakHashMap<>();

    private final Map<BlockPos, BlockPos> owners = new HashMap<>();
    private final Map<BlockPos, Set<BlockPos>> lit = new HashMap<>();

    private PanelRuns() {
    }

    /** A level's controllers and the strips they light. */
    static PanelRuns of(Level level) {
        return LEVELS.computeIfAbsent(level, any -> new PanelRuns());
    }

    /** The controller lighting the strip in a block, or nothing. */
    @Nullable
    BlockPos ownerOf(BlockPos strip) {
        return owners.get(strip);
    }

    /** The strips a controller lights now. */
    Set<BlockPos> litBy(BlockPos controller) {
        return lit.getOrDefault(controller, Set.of());
    }

    /** Every loaded controller, by where it is. */
    Set<BlockPos> controllers() {
        return Set.copyOf(lit.keySet());
    }

    /**
     * Sets the strips a controller lights now; those it lit before, lights no longer and still held, so free now: not
     * those another controller took from it meanwhile, which stay that one's.
     */
    Set<BlockPos> light(BlockPos controller, Set<BlockPos> strips) {
        Set<BlockPos> before = lit.getOrDefault(controller, Set.of());
        Set<BlockPos> lost = new HashSet<>(before);
        lost.removeAll(strips);
        lost.removeIf(strip -> !owners.remove(strip, controller));
        strips.forEach(strip -> owners.put(strip, controller));
        lit.put(controller, Set.copyOf(strips));
        return lost;
    }

    /** Forgets a controller, gone or unloaded; the strips it lit. */
    Set<BlockPos> forget(BlockPos controller) {
        Set<BlockPos> strips = lit.getOrDefault(controller, Set.of());
        lit.remove(controller);
        strips.forEach(strip -> owners.remove(strip, controller));
        return strips;
    }

    /** The controllers lighting a strip within a block of one: those whose runs a change there may touch. */
    Set<BlockPos> near(BlockPos pos) {
        Set<BlockPos> near = new HashSet<>();
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            BlockPos owner = owners.get(at);
            if (owner != null) {
                near.add(owner);
            }
        }
        return near;
    }
}

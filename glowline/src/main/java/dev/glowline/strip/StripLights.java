package dev.glowline.strip;

import dev.glowline.strip.rules.Glow;
import dev.glowline.strip.rules.Laid;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripRuns;
import dev.glowline.strip.rules.StripWorld;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * What the strip offers whatever lights it, such as a controller, without that reaching into how strips lie: the runs
 * strips make, never walked into chunks not loaded; the color a strip shows and how brightly it glows, each set apart
 * from the color it was laid in; and word whenever strips change (laid, gone, cut or mended), for whatever watches
 * them, so the strip knows nothing of what lights it.
 */
public final class StripLights {
    /** Something told whenever strips change, by the block where: a run through there may have changed. */
    public interface Watcher {
        void changed(ServerLevel level, BlockPos pos);
    }

    /**
     * Something that may light a strip a dye is used on, and take the dye's color itself, or refuse it while something
     * else sets its color; what it did.
     */
    public interface Dyer {
        DyeTaken dyed(ServerLevel level, BlockPos strip, StripColor color);
    }

    /** What something lighting a strip did with a dye used on it. */
    public enum DyeTaken {
        /** It took the dye's color itself, so the strip keeps its own. */
        TAKEN,
        /** It refused the dye for now: neither it nor the strip changes, and the dye is not used up. */
        REFUSED,
        /** It does not light the strip, so the strip takes the dye. */
        LEFT
    }

    /** What watches strips change, and what takes dyes used on strips it lights. */
    private static final List<Watcher> WATCHERS = new CopyOnWriteArrayList<>();
    private static final List<Dyer> DYERS = new CopyOnWriteArrayList<>();
    /**
     * How a glow is set: told to clients, and with the shape of the blocks round it known to stay, so no neighbor
     * hears of it, no observer clicks and nothing walks a run again for it.
     */
    private static final int GLOW_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private StripLights() {
    }

    /** Tells a watcher, from now on, of every change to strips. */
    public static void watch(Watcher watcher) {
        WATCHERS.add(watcher);
    }

    /** Has a dyer, from now on, take the color of every dye used on a strip it lights. */
    public static void takeDyes(Dyer dyer) {
        DYERS.add(dyer);
    }

    /** What something lighting the strip in a block did with a dye's color used on it; left to the strip by none. */
    static DyeTaken dyeTaken(ServerLevel level, BlockPos strip, StripColor color) {
        return DYERS.stream().map(dyer -> dyer.dyed(level, strip, color)).filter(taken -> taken != DyeTaken.LEFT)
            .findFirst().orElse(DyeTaken.LEFT);
    }

    /** Tells every watcher that strips changed at a block. */
    static void changed(ServerLevel level, BlockPos pos) {
        WATCHERS.forEach(watcher -> watcher.changed(level, pos));
    }

    /** Whether a strip of either kind lies in a block, which draws its own halo there. */
    public static boolean isLaid(BlockGetter level, BlockPos pos) {
        return new LevelStrips(level).laidAt(pos) != null;
    }

    /** Whether a strip lies in a block. */
    public static boolean isStrip(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof StripBlock;
    }

    /**
     * A bar of a strip: the box it fills, from its block's corner; the faces of its block it lies against, the one a
     * strip lies on, or the two meeting at a corner strip's edge, each washed by its halo and its light facing out of
     * them; and the side it runs toward, the edge of a strip's face, or the corner of a corner strip's edge.
     */
    public record Bar(AABB box, List<Direction> faces, Direction edge) {
        public Bar {
            faces = List.copyOf(faces);
        }

        /** The first face it lies against: the face a strip lies on, the first of the two at a corner strip's edge. */
        public Direction face() {
            return faces.get(0);
        }
    }

    /**
     * The bars of the strip of either kind in a block, as its outline has them, for drawing light over them and round
     * them; none where no strip lies.
     */
    public static List<Bar> bars(BlockGetter level, BlockPos pos) {
        return bars(level.getBlockState(pos));
    }

    /** The bars of a strip of either kind lying as a state says, as its outline has them; none for another block. */
    public static List<Bar> bars(BlockState state) {
        return state.getBlock() instanceof StripBlock block ? block.bars(state) : List.of();
    }

    /**
     * The bits past its block that the strip in a block fills corners with, where it goes on round the outside of a
     * block, which its outline leaves out, for drawing light over them as over its bars; none where no strip lies.
     */
    public static List<AABB> corners(BlockGetter level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof StripBlock block ? block.corners(state) : List.of();
    }

    /** The bars of a strip on a face as it would lie, as its outline would have them, from its block's corner. */
    public static List<Bar> bars(Strip strip) {
        return StripShapes.bars(strip);
    }

    /**
     * What a click with a strip's item would change, placed as the item places it, as the laying ghost shows it before
     * the click: the strip of whichever kind the click lays, where it lays it, first, then each strip it joins, each as
     * the state it would have; nothing where the click places nothing, the space where it lays taken, or is refused.
     */
    @Nullable
    public static Map<BlockPos, BlockState> laying(BlockPlaceContext clicked) {
        BlockPlaceContext placing = StripBehavior.placing(clicked);
        return placing.canPlace() ? StripBehavior.laying(placing) : null;
    }

    /** The color the strip in a block was laid in; warm white where none lies. */
    public static StripColor ownColor(BlockGetter level, BlockPos pos) {
        return StripBlockEntity.colorOf(level.getBlockEntity(pos));
    }

    /** The run of the strip in a block, walked both ways to at most so many strips, never into a chunk not loaded. */
    public static StripRuns.Run runOf(Level level, BlockPos from, int bound) {
        return StripRuns.walk(new LoadedStrips(level), from, bound);
    }

    /**
     * Has the strip in a block show a color in place of the one it was laid in, lit so by the block at a position,
     * such as a controller, or (nothing, nothing) its own again: sent to clients, which draw it anew and know it as
     * that block's, but not saved, since whatever set it sets it again once it loads.
     */
    public static void show(Level level, BlockPos pos, @Nullable StripColor color, @Nullable BlockPos by) {
        if (level.getBlockEntity(pos) instanceof StripBlockEntity strip) {
            strip.show(color, by);
        }
    }

    /**
     * On a client, the strips nothing lights in a level, as their block entities have told it: laid with nothing
     * beside them that lights them in a color or look of its own, and not their own indicators, so they glow full in
     * their own colors (see {@link LooseStrips}). A copy.
     */
    public static Set<BlockPos> loose(Level level) {
        return LooseStrips.in(level);
    }

    /** On a client, how many times the strips nothing lights in a level have changed, told by a count. */
    public static int looseChanges(Level level) {
        return LooseStrips.changes(level);
    }

    /**
     * On a client, how many times which block lights a strip in a level has changed, told by a count: a strip arriving,
     * leaving, or lit by another block or none (see {@link StripOwners}).
     */
    public static int litByChanges(Level level) {
        return StripOwners.changes(level);
    }

    /** Where the block lighting the strip in a block is, as the server told; nothing where nothing lights it. */
    @Nullable
    public static BlockPos litBy(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof StripBlockEntity strip ? strip.litBy() : null;
    }

    /**
     * Has the strip in a block glow so brightly, lighting its surroundings so, where it does not already; a strip that
     * is its own indicator keeps the glow its holder's power gives it.
     */
    public static void glow(Level level, BlockPos pos, Glow glow) {
        if (!(level.getBlockEntity(pos) instanceof StripBlockEntity strip && strip.indicator())) {
            setGlow(level, pos, glow);
        }
    }

    /** Sets the glow of the strip in a block, where it is not already so. */
    static void setGlow(Level level, BlockPos pos, Glow glow) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof StripBlock && state.getValue(StripStates.GLOW) != glow) {
            level.setBlock(pos, state.setValue(StripStates.GLOW, glow), GLOW_FLAGS);
        }
    }

    /** A level's strips as the run walker sees them, only in chunks loaded, so walking a run never loads one. */
    private static final class LoadedStrips implements StripWorld {
        private final Level level;
        private final LevelStrips strips;

        LoadedStrips(Level level) {
            this.level = level;
            this.strips = new LevelStrips(level);
        }

        @Nullable
        @Override
        public Laid laidAt(BlockPos pos) {
            return level.isLoaded(pos) ? strips.laidAt(pos) : null;
        }

        @Override
        public boolean holds(BlockPos pos, Direction face) {
            return level.isLoaded(pos.relative(face)) && strips.holds(pos, face);
        }
    }
}

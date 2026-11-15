package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * How strips are laid and how they join, as train track does. A strip laid by hand joins the strips beside it that
 * already run toward it first, then those with an end free to turn to it, two at most that make a way through its
 * block lying on the face it is laid against (and on a face round the corner from it, where a strip there comes down to
 * it); with one, it runs straight on from it; with none, straight on the way whoever lays it looks, or on a wall along
 * it unless they look steeply up or down. The strips it joins that ran elsewhere then turn to meet it, as a straight
 * run of track bends round to a new piece laid beside its end. Laid alone (sneaking), it runs the way its layer looks
 * and turns nothing. A strip cut at an end (see {@link StripShears}) joins nothing there, and is not turned from it.
 *
 * <p>Everything here reads a {@link StripWorld} and answers with the strips that change, so the same rules serve the
 * blocks of every Minecraft version and the unit tests.
 */
public final class StripLaying {
    /**
     * How steeply whoever lays a strip on a wall with nothing to join must look up or down for it to run up the wall,
     * in degrees.
     */
    private static final float STEEP = 45;

    private StripLaying() {
    }

    /**
     * What laying a strip in a block, against one of its faces, changes: the strip itself first, then each strip it
     * joins that turns to meet it or fills a corner round to it, each as it lies afterwards. Nothing where nothing
     * holds a strip on that face.
     *
     * @param face   the face of its block it lies on: the side of the block clicked, seen from the strip
     * @param facing the way its layer faces, level
     * @param pitch  how far its layer looks down, in degrees, negative looking up
     * @param alone  laid sneaking: its way chosen by its layer's look alone, turning nothing
     */
    @Nullable
    public static Map<BlockPos, Strip> lay(StripWorld world, BlockPos pos, Direction face, Direction facing,
        float pitch, boolean alone) {
        if (!world.holds(pos, face)) {
            return null;
        }
        StripPath path = alone ? lookedPath(face, facing, pitch) : chosenPath(world, pos, face, facing, pitch);
        return meet(world, pos, path, alone);
    }

    /**
     * What a strip with a path in a block changes round it: the strip itself first, then each strip it joins, turned to
     * meet it where it had to, then each strip beyond them that now fills a corner round to one of them, each as it
     * lies afterwards. The world may already hold the strip, as it does once the game has placed it, or not yet.
     *
     * @param alone laid sneaking: turning nothing
     */
    public static Map<BlockPos, Strip> meet(StripWorld world, BlockPos pos, StripPath path, boolean alone) {
        Overlay after = new Overlay(world);
        after.put(pos, Strip.plain(path));
        if (!alone) {
            path.ends().forEach(end -> meetAt(after, pos, end));
        }
        Map<BlockPos, Strip> changed = new LinkedHashMap<>();
        after.laid.forEach((at, laid) -> changed.put(at, withEnds(after, at, laid)));
        List<BlockPos> beyond = after.laid.keySet().stream().flatMap(at -> joinedTo(after, at).stream())
            .filter(joined -> !after.laid.containsKey(joined)).distinct().toList();
        for (BlockPos joined : beyond) {
            Strip was = after.stripAt(joined);
            Strip now = withEnds(after, joined, was);
            if (!now.equals(was)) {
                changed.put(joined, now);
            }
        }
        return changed;
    }

    /** The strips a strip's ends go on into, uncut: those whose corners it fills or empties. */
    static List<BlockPos> joinedTo(StripWorld world, BlockPos at) {
        Strip strip = world.stripAt(at);
        return strip.path().ends().stream().filter(end -> !strip.cutAt(end)).flatMap(end -> end.joints(at).stream())
            .filter(joint -> joinsAt(world, joint)).map(StripPath.Joint::at).toList();
    }


    /**
     * Every strip within a block of one that is gone, each with the corners it fills by the strips beside it now: a
     * strip it went on into round the outside of a block stops filling that corner.
     */
    public static Map<BlockPos, Strip> cornersAround(StripWorld world, BlockPos gone) {
        Map<BlockPos, Strip> strips = new LinkedHashMap<>();
        for (BlockPos at : BlockPos.betweenClosed(gone.offset(-1, -1, -1), gone.offset(1, 1, 1))) {
            Strip strip = world.stripAt(at);
            if (strip != null) {
                strips.put(at.immutable(), withEnds(world, at.immutable(), strip));
            }
        }
        return strips;
    }

    /** The ends of a strip that go on into another strip: where it is joined. */
    public static List<StripPath.End> joinedEnds(StripWorld world, BlockPos pos, StripPath path) {
        return path.ends().stream().filter(end -> joins(world, pos, end)).toList();
    }

    /** Whether a strip with a path stays in its block: only while every face it lies on is held. */
    public static boolean survives(StripWorld world, BlockPos pos, StripPath path) {
        return path.faces().stream().allMatch(face -> world.holds(pos, face));
    }

    /**
     * The path a strip laid by hand takes toward the strips it joins: those already running toward it first, then
     * those that can turn to it.
     */
    private static StripPath chosenPath(StripWorld world, BlockPos pos, Direction face, Direction facing, float pitch) {
        List<StripPath.Joint> waiting = new ArrayList<>();
        List<StripPath.Joint> turnable = new ArrayList<>();
        for (StripPath.End end : endsAt(world, pos, face)) {
            end.joints(pos).forEach(joint -> sortJoint(world, joint, waiting, turnable));
        }
        List<StripPath.Joint> joins = new ArrayList<>(waiting);
        joins.addAll(turnable);
        for (int one = 0; one < joins.size(); one++) {
            StripPath pair = firstPairWith(joins, one, face);
            if (pair != null) {
                return pair;
            }
        }
        for (StripPath.Joint joint : joins) {
            StripPath straight = StripPath.straightFrom(joint.meeting(), face);
            if (straight != null) {
                return straight;
            }
        }
        return lookedPath(face, facing, pitch);
    }

    /** Files a joint by whether the strip there already runs toward it, or could turn to; leaves it out otherwise. */
    private static void sortJoint(StripWorld world, StripPath.Joint joint, List<StripPath.Joint> waiting,
        List<StripPath.Joint> turnable) {
        Strip there = world.stripAt(joint.at());
        if (there == null) {
            return;
        }
        if (joinsAt(world, joint)) {
            waiting.add(joint);
        } else if (turnedToward(world, joint.at(), there, joint.end()) != null) {
            turnable.add(joint);
        }
    }

    /**
     * The ends a strip's block could have, lying on the face laid against or on a face round the corner from it that is
     * held; not one at the edge where the two meet.
     */
    private static List<StripPath.End> endsAt(StripWorld world, BlockPos pos, Direction face) {
        List<StripPath.End> ends = new ArrayList<>();
        for (Direction on : Direction.values()) {
            boolean lies = on == face || on.getAxis() != face.getAxis() && world.holds(pos, on);
            if (lies) {
                StripPath.endsOf(on).stream().filter(end -> on == face || end.edge() != face).forEach(ends::add);
            }
        }
        return ends;
    }

    /**
     * The way between one joint wanted and any later one to another strip, lying on the face laid against, if there is
     * one. Two joints to one strip are never both taken: beside a wall, the strip before could otherwise turn up it to
     * meet the new one a second time, closing the two in a ring of their own.
     */
    @Nullable
    private static StripPath firstPairWith(List<StripPath.Joint> joins, int one, Direction face) {
        for (int other = one + 1; other < joins.size(); other++) {
            boolean sameStrip = joins.get(one).at().equals(joins.get(other).at());
            StripPath path = sameStrip ? null : StripPath.between(joins.get(one).meeting(), joins.get(other).meeting());
            if (path != null && path.faces().contains(face)) {
                return path;
            }
        }
        return null;
    }

    /**
     * The path of a strip running the way its layer looks: on a floor or under a ceiling the way they face; on a wall
     * up it if they look steeply up or down, else along it.
     */
    private static StripPath lookedPath(Direction face, Direction facing, float pitch) {
        Direction along;
        if (face.getAxis() == Direction.Axis.Y) {
            along = facing.getAxis() == Direction.Axis.Y ? Direction.NORTH : facing;
        } else {
            along = Math.abs(pitch) > STEEP ? Direction.UP : face.getClockWise();
        }
        return StripPath.straightFrom(new StripPath.End(face, along), face);
    }

    /**
     * Has the strip one of a new strip's ends goes on into meet it there: one already running toward it, else one that
     * can turn to.
     */
    private static void meetAt(Overlay world, BlockPos pos, StripPath.End end) {
        StripPath.Joint met = firstToMeet(world, end.joints(pos));
        if (met == null) {
            return;
        }
        Strip there = world.stripAt(met.at());
        world.put(met.at(), there.path().has(met.end()) ? there : turnedToward(world, met.at(), there, met.end()));
    }

    /** Of the joints an end goes on into, the first whose strip runs toward it, else one that can turn. */
    @Nullable
    private static StripPath.Joint firstToMeet(StripWorld world, List<StripPath.Joint> joints) {
        for (StripPath.Joint joint : joints) {
            if (joinsAt(world, joint)) {
                return joint;
            }
        }
        return joints.stream().filter(joint -> turnable(world, joint)).findFirst().orElse(null);
    }

    /** Whether a strip lies at a joint that could turn to run out toward it. */
    private static boolean turnable(StripWorld world, StripPath.Joint joint) {
        Strip there = world.stripAt(joint.at());
        return there != null && turnedToward(world, joint.at(), there, joint.end()) != null;
    }

    /**
     * The way a strip runs once turned to run out at an end too: on toward a strip it joins at another end, if it joins
     * one, else straight on from the new end; none where that makes no way, or it joins strips at both its ends.
     */
    @Nullable
    private static Strip turnedToward(StripWorld world, BlockPos at, Strip strip, StripPath.End end) {
        List<StripPath.End> fixed = strip.path().ends().stream()
            .filter(own -> strip.cutAt(own) || joins(world, at, own)).toList();
        if (fixed.size() == 2 || !world.holds(at, end.face())) {
            return null;
        }
        StripPath turned = fixed.isEmpty() ? StripPath.straightFrom(end, end.face())
            : StripPath.between(fixed.get(0), end);
        return turned == null ? null : withCutsOf(strip, turned);
    }

    /** A strip turned to a new path, still cut at an end it was cut at and kept, plain at its others. */
    private static Strip withCutsOf(Strip was, StripPath path) {
        EndKind first = was.cutAt(path.first()) ? EndKind.CUT : EndKind.PLAIN;
        EndKind second = was.cutAt(path.second()) ? EndKind.CUT : EndKind.PLAIN;
        return new Strip(path, first, second);
    }

    /** Whether a strip leaving its block at an end goes on into another strip there; never at a cut end. */
    private static boolean joins(StripWorld world, BlockPos at, StripPath.End end) {
        Strip own = world.stripAt(at);
        if (own != null && own.cutAt(end)) {
            return false;
        }
        return end.joints(at).stream().anyMatch(joint -> joinsAt(world, joint));
    }

    /** Whether the strip at a joint, if one lies there, runs out toward it, uncut. */
    private static boolean joinsAt(StripWorld world, StripPath.Joint joint) {
        Strip there = world.stripAt(joint.at());
        return there != null && there.path().has(joint.end()) && !there.cutAt(joint.end());
    }

    /**
     * A strip round at each end it leaves round the outside of a block into another strip, cut where it was cut, and
     * plain at the others.
     */
    static Strip withEnds(StripWorld world, BlockPos at, Strip strip) {
        StripPath path = strip.path();
        return new Strip(path, endAt(world, at, strip, path.first()), endAt(world, at, strip, path.second()));
    }

    /** What a strip does at an end: cut where it was cut, else round where it goes on round a corner into a strip. */
    private static EndKind endAt(StripWorld world, BlockPos at, Strip strip, StripPath.End end) {
        if (strip.cutAt(end)) {
            return EndKind.CUT;
        }
        return wraps(world, at, end) ? EndKind.ROUND : EndKind.PLAIN;
    }

    /** Whether a strip leaving its block at an end goes on round the outside of what it lies on, into another strip. */
    private static boolean wraps(StripWorld world, BlockPos at, StripPath.End end) {
        return end.joints(at).stream().anyMatch(joint -> joint.round() && joinsAt(world, joint));
    }

    /**
     * A world as it will be once strips change: those laid, turned, cut or mended so far over the world as it is, as
     * laying and the shears both ask of it.
     */
    static final class Overlay implements StripWorld {
        private final StripWorld under;
        /** The strips laid or turned, in the order they were, the new strip first. */
        private final Map<BlockPos, Strip> laid = new LinkedHashMap<>();

        Overlay(StripWorld under) {
            this.under = under;
        }

        void put(BlockPos pos, Strip strip) {
            laid.put(pos.immutable(), strip);
        }

        @Nullable
        @Override
        public Strip stripAt(BlockPos pos) {
            Strip strip = laid.get(pos);
            return strip != null ? strip : under.stripAt(pos);
        }

        @Override
        public boolean holds(BlockPos pos, Direction face) {
            return under.holds(pos, face);
        }
    }
}

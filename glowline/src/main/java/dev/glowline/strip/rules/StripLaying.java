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
 * run of track bends round to a new piece laid beside its end. With none of those, it joins the side of a strip lying
 * flat beside it whose ends both join strips, which becomes a junction with an arm out to it (see
 * {@link JunctionStrip}), running straight out from it, or across between two such; and wherever an end of the way it
 * takes runs into such a side, that strip becomes a junction too, so a run laid up to another's middle joins it in a T.
 * Laid alone (sneaking), it runs the way its layer looks and turns nothing. A strip cut at an end (see
 * {@link StripShears}) joins nothing there, and is not turned from it.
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
    public static Map<BlockPos, Laid> lay(StripWorld world, BlockPos pos, Direction face, Direction facing,
        float pitch, boolean alone) {
        if (!world.holds(pos, face)) {
            return null;
        }
        StripPath path = alone ? lookedPath(face, facing, pitch) : chosenPath(world, pos, face, facing, pitch);
        return meet(world, pos, path, alone);
    }

    /**
     * What a strip with a path in a block changes round it: the strip itself first, then each strip it joins, turned to
     * meet it where it had to or made a junction with an arm out to it, then each strip beyond them that now fills a
     * corner round to one of them, each as it lies afterwards. The world may already hold the strip, as it does once
     * the game has placed it, or not yet.
     *
     * @param alone laid sneaking: turning nothing
     */
    public static Map<BlockPos, Laid> meet(StripWorld world, BlockPos pos, StripPath path, boolean alone) {
        Overlay<Laid> after = new Overlay<>(world);
        after.put(pos, Strip.plain(path));
        if (!alone) {
            path.ends().forEach(end -> meetAt(after, pos, end));
        }
        Map<BlockPos, Laid> changed = new LinkedHashMap<>();
        after.laid.forEach((at, laid) -> changed.put(at, laid.settled(after, at)));
        List<BlockPos> beyond = after.laid.entrySet().stream()
            .flatMap(laid -> laid.getValue().joinedTo(after, laid.getKey()).stream())
            .filter(joined -> !after.laid.containsKey(joined)).distinct().toList();
        for (BlockPos joined : beyond) {
            Laid was = after.laidAt(joined);
            Laid now = was.settled(after, joined);
            if (!now.equals(was)) {
                changed.put(joined, now);
            }
        }
        return changed;
    }

    /**
     * Every strip within a block of one that is gone, each as it lies among the strips beside it now: a strip it went
     * on into round the outside of a block stops filling that corner, and a junction with an arm out to it loses that
     * arm.
     */
    public static Map<BlockPos, Laid> cornersAround(StripWorld world, BlockPos gone) {
        Map<BlockPos, Laid> strips = new LinkedHashMap<>();
        for (BlockPos at : BlockPos.betweenClosed(gone.offset(-1, -1, -1), gone.offset(1, 1, 1))) {
            Laid strip = world.laidAt(at);
            if (strip != null) {
                strips.put(at.immutable(), strip.settled(world, at.immutable()));
            }
        }
        return strips;
    }

    /**
     * The path a strip laid by hand takes toward the strips it joins: those already running toward it first, then
     * those that can turn to it; with none, the sides of strips that can take an arm out to it.
     */
    private static StripPath chosenPath(StripWorld world, BlockPos pos, Direction face, Direction facing, float pitch) {
        List<StripPath.Joint> waiting = new ArrayList<>();
        List<StripPath.Joint> turnable = new ArrayList<>();
        List<StripPath.Joint> sides = new ArrayList<>();
        for (StripPath.End end : endsAt(world, pos, face)) {
            end.joints(pos).forEach(joint -> sortJoint(world, joint, waiting, turnable, sides));
        }
        List<StripPath.Joint> joins = new ArrayList<>(waiting);
        joins.addAll(turnable);
        StripPath path = pathThrough(joins.isEmpty() ? sides : joins, face);
        return path != null ? path : lookedPath(face, facing, pitch);
    }

    /**
     * The way through a strip's block between two of the joints given, the earlier first, lying on the face laid
     * against, else straight on from the first that makes one; nothing where none does.
     */
    @Nullable
    private static StripPath pathThrough(List<StripPath.Joint> joins, Direction face) {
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
        return null;
    }

    /**
     * Files a joint by whether the strip there already runs toward it, or could turn to, or could take an arm out to it
     * at its side; leaves it out otherwise.
     */
    private static void sortJoint(StripWorld world, StripPath.Joint joint, List<StripPath.Joint> waiting,
        List<StripPath.Joint> turnable, List<StripPath.Joint> sides) {
        Laid there = world.laidAt(joint.at());
        if (Laid.meetsAt(world, joint)) {
            waiting.add(joint);
        } else if (there instanceof Strip strip && turnedToward(world, joint.at(), strip, joint.end()) != null) {
            turnable.add(joint);
        } else if (branchedToward(world, joint) != null) {
            sides.add(joint);
        }
    }

    /**
     * The ends a strip's block could have, lying on the face laid against first, then on a face round the corner from
     * it that is held, not at the edge where the two meet. A strip beside it that can be met either way is so met
     * along the face laid against: at a room's corner under its ceiling or along its floor, the run along one wall
     * turns onto the other, rather than the two meeting on the ceiling or the floor.
     */
    private static List<StripPath.End> endsAt(StripWorld world, BlockPos pos, Direction face) {
        List<StripPath.End> ends = new ArrayList<>(StripPath.endsOf(face));
        for (Direction on : Direction.values()) {
            if (on.getAxis() != face.getAxis() && world.holds(pos, on)) {
                StripPath.endsOf(on).stream().filter(end -> end.edge() != face).forEach(ends::add);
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
     * can turn to, else one whose side it runs into that can take an arm out to it, which becomes a junction.
     */
    private static void meetAt(Overlay<Laid> world, BlockPos pos, StripPath.End end) {
        StripPath.Joint met = firstToMeet(world, end.joints(pos));
        if (met != null) {
            Laid there = world.laidAt(met.at());
            world.put(met.at(), there.meets(met.end()) ? there
                : turnedToward(world, met.at(), (Strip) there, met.end()));
            return;
        }
        for (StripPath.Joint joint : end.joints(pos)) {
            JunctionStrip branched = branchedToward(world, joint);
            if (branched != null) {
                world.put(joint.at(), branched);
                return;
            }
        }
    }

    /**
     * The junction a strip at a joint becomes with an arm out to it, lying flat beside it on the same face: a strip
     * whose ends both join strips, plain at both, with that arm besides, or a T with its gap there made a cross;
     * nothing for any other strip, or a joint round a corner.
     */
    @Nullable
    static JunctionStrip branchedToward(StripWorld world, StripPath.Joint joint) {
        Laid there = joint.round() ? null : world.laidAt(joint.at());
        if (there instanceof JunctionStrip junction) {
            JunctionStrip wider = junction.withArm(joint.end());
            return wider.equals(junction) ? null : wider;
        }
        if (!(there instanceof Strip strip) || !strip.path().faces().equals(List.of(joint.end().face()))
            || strip.path().has(joint.end())) {
            return null;
        }
        boolean fixed = strip.path().ends().stream()
            .allMatch(own -> strip.at(own) == EndKind.PLAIN && joins(world, joint.at(), own));
        List<StripPath.End> arms = new ArrayList<>(strip.path().ends());
        arms.add(joint.end());
        return fixed ? (JunctionStrip) JunctionStrip.of(arms) : null;
    }

    /** Of the joints an end goes on into, the first whose strip runs toward it, else one that can turn. */
    @Nullable
    private static StripPath.Joint firstToMeet(StripWorld world, List<StripPath.Joint> joints) {
        for (StripPath.Joint joint : joints) {
            if (Laid.meetsAt(world, joint)) {
                return joint;
            }
        }
        return joints.stream().filter(joint -> turnable(world, joint)).findFirst().orElse(null);
    }

    /** Whether a strip lies at a joint that could turn to run out toward it. */
    private static boolean turnable(StripWorld world, StripPath.Joint joint) {
        return world.laidAt(joint.at()) instanceof Strip there
            && turnedToward(world, joint.at(), there, joint.end()) != null;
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
        return end.joints(at).stream().anyMatch(joint -> Laid.meetsAt(world, joint));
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
        return end.joints(at).stream().anyMatch(joint -> joint.round() && Laid.meetsAt(world, joint));
    }
}

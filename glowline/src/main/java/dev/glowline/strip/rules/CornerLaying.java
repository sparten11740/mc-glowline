package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * How corner strips are laid and how they join, as strips do (see {@link StripLaying}), tucked into an edge of their
 * block. A player lays one with a strip's own item. A click lays a corner strip wherever a corner strip beside the
 * block it lays in has a free end running into it, along an edge something holds there, whatever the click aims at, so
 * a cove is laid on without aiming; else where it lands within 3 pixels of an edge of the face clicked whose other face
 * holds a strip too, tucked into the corner between the two; anywhere else it lays a strip on the face. Laid, a corner
 * strip joins the corner strips beside it that already run toward it first, then those with an end free to turn to it,
 * two at most that make a way through its block; with one, it runs on from it; with none, along the edge aimed at. Of
 * the ways it could run, it takes one along the edge aimed at first, then one whose ends both lead on rather than into
 * what holds it, so in a room's corner it turns round the corner by itself, then straight before turning, then as the
 * frozen table lists them, so a cove stays on its ceiling or floor unless aimed down a wall. The corner strips it joins
 * that ran elsewhere then turn to meet it. Laid alone (sneaking), it joins nothing it was not aimed at: it lies only
 * where aimed near an edge, straight along it, and turns nothing. A corner strip cut at an end joins nothing there, and
 * is not turned from it. A click on a corner strip itself, not sneaking, lays the next one past its free end nearest
 * the click (see {@link #freeEndNear}), where the block there is free (see {@link HandLaying#pastCornerEnd}), so a
 * player can lay a cove clicking ahead along it.
 *
 * <p>Everything here reads a {@link StripWorld} and answers with the corner strips that change, as laying strips does.
 */
public final class CornerLaying {
    /**
     * How near an edge of the face clicked a click must land for a corner strip to tuck into it, in blocks: 3 pixels.
     * Either face at the edge takes the click, so a player three blocks off looking up at the line where a ceiling
     * meets a wall has about 4.4 degrees of view to hit, 3.0 of them on the wall and 1.4 on the ceiling; a strip aimed
     * at a face's middle quarter is never near it.
     */
    private static final double NEAR_EDGE = 3 / 16.0;

    private CornerLaying() {
    }

    /**
     * What laying a corner strip by a click on a face of a block changes: the corner strip itself first, in the block
     * beside that face, running on from the corner strips whose free ends run into it, or else tucked into the edge of
     * that face nearest the click; then each corner strip it joins that turns to meet it, each as it lies afterwards.
     * Nothing where no corner strip runs into the block and the click lands more than 3 pixels from every edge whose
     * other face holds a strip, or the face clicked holds none: a strip lies on the face instead, if anything.
     *
     * @param face  the face of its block it lies against: the side of the block clicked, seen from the corner strip
     * @param x     where the click landed, from the corner of the corner strip's block, in blocks; likewise {@code y}
     *              and {@code z}
     * @param alone laid sneaking: only where aimed near an edge, straight along it, turning nothing
     */
    @Nullable
    public static Map<BlockPos, CornerStrip> lay(StripWorld world, BlockPos pos, Direction face, double x, double y,
        double z, boolean alone) {
        CornerPath.Edge aimed = aimedAt(world, pos, face, new double[] {x, y, z});
        CornerPath continued = alone ? null : continuing(world, pos, aimed);
        if (continued != null) {
            return meet(world, pos, continued, false);
        }
        if (aimed == null) {
            return null;
        }
        CornerPath path = alone ? CornerPath.along(aimed) : chosenPath(world, pos, ranked(world, pos, aimed,
            CornerPath.through(aimed)));
        return meet(world, pos, path, alone);
    }

    /**
     * What a corner strip with a path in a block changes round it: the corner strip itself first, then each corner
     * strip it joins, turned to meet it where it had to, each as it lies afterwards. The world may already hold the
     * corner strip, as it does once the game has placed it, or not yet.
     *
     * @param alone laid sneaking: turning nothing
     */
    public static Map<BlockPos, CornerStrip> meet(StripWorld world, BlockPos pos, CornerPath path, boolean alone) {
        Overlay<CornerStrip> after = new Overlay<>(world);
        after.put(pos, CornerStrip.plain(path));
        if (!alone) {
            path.ends().forEach(end -> meetAt(after, pos, end));
        }
        return new LinkedHashMap<>(after.laid);
    }

    /**
     * The free end of the corner strip in a block nearest a point on it, where a click there lays the next corner
     * strip, past that end: one neither cut nor joined to another; nothing where none is, or no corner strip lies
     * there.
     *
     * @param x where the click landed, from the corner of the corner strip's block, in blocks; likewise {@code y} and
     *          {@code z}
     */
    @Nullable
    public static CornerPath.End freeEndNear(StripWorld world, BlockPos at, double x, double y, double z) {
        CornerStrip strip = world.cornerAt(at);
        if (strip == null) {
            return null;
        }
        List<Laid.End> joined = strip.joinedEnds(world, at);
        return strip.ends().stream().filter(end -> !strip.cutAt(end) && !joined.contains(end))
            .min(Comparator.comparingDouble(end -> StripShears.squaredDistance(end, x, y, z))).orElse(null);
    }

    /**
     * The edge a click on a face of a block aims a corner strip into: of the edges of that face whose other face holds
     * a strip, the one nearest the point clicked, within 3 pixels of it; nothing where none is, or the face clicked
     * holds no strip itself.
     *
     * @param point where the click landed, from the corner of the corner strip's block, in blocks, x, y and z
     */
    @Nullable
    static CornerPath.Edge aimedAt(StripWorld world, BlockPos pos, Direction face, double[] point) {
        if (!world.holds(pos, face)) {
            return null;
        }
        return Arrays.stream(Direction.values())
            .filter(side -> side.getAxis() != face.getAxis() && offEdge(side, point) < NEAR_EDGE)
            .filter(side -> world.holds(pos, side)).min(Comparator.comparingDouble(side -> offEdge(side, point)))
            .map(side -> CornerPath.Edge.of(face, side)).orElse(null);
    }

    /** How far a point on a face of a block lies from the edge of the face toward a side, in blocks. */
    private static double offEdge(Direction side, double[] point) {
        double along = point[side.getAxis().ordinal()];
        return side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 - along : along;
    }

    /**
     * The path a corner strip laid by hand in a block takes running on from the corner strips whose free ends run into
     * it, among those held there with such an end, best first (see {@link #ranked}); nothing where none runs in.
     */
    @Nullable
    private static CornerPath continuing(StripWorld world, BlockPos pos, @Nullable CornerPath.Edge aimed) {
        List<CornerPath> continuing = CornerPath.ALL.stream()
            .filter(path -> path.ends().stream().anyMatch(end -> Laid.meetsAt(world, end.joint(pos)))).toList();
        List<CornerPath> held = ranked(world, pos, aimed, continuing);
        return held.isEmpty() ? null : chosenPath(world, pos, held);
    }

    /**
     * The paths given that something holds in a block, best first: along the edge aimed at, if any; then with neither
     * end running into what holds it, so a corner strip in a room's corner turns round it rather than stopping at the
     * wall; then straight before turning; then as the frozen table lists them, which puts floors' and ceilings' edges
     * before walls'.
     */
    private static List<CornerPath> ranked(StripWorld world, BlockPos pos, @Nullable CornerPath.Edge aimed,
        List<CornerPath> paths) {
        Comparator<CornerPath> best = Comparator
            .comparing((CornerPath path) -> aimed == null || !path.edges().contains(aimed))
            .thenComparing(path -> path.ends().stream().anyMatch(end -> world.holds(pos, end.toward())))
            .thenComparingInt(path -> path.edges().size()).thenComparingInt(CornerPath::number);
        return paths.stream().filter(path -> CornerStrip.plain(path).survives(world, pos)).sorted(best).toList();
    }

    /**
     * The path a corner strip laid by hand takes, of those it could take, best first, toward the corner strips it
     * joins: those already running toward it first, then those that can turn to it; with none, the best.
     */
    private static CornerPath chosenPath(StripWorld world, BlockPos pos, List<CornerPath> among) {
        List<CornerPath.Joint> waiting = new ArrayList<>();
        List<CornerPath.Joint> turnable = new ArrayList<>();
        among.stream().flatMap(path -> path.ends().stream()).distinct().map(end -> end.joint(pos))
            .forEach(joint -> sortJoint(world, joint, waiting, turnable));
        List<CornerPath.Joint> joins = new ArrayList<>(waiting);
        joins.addAll(turnable);
        for (int one = 0; one < joins.size(); one++) {
            CornerPath pair = firstPairWith(joins, one, among);
            if (pair != null) {
                return pair;
            }
        }
        return joins.isEmpty() ? among.get(0) : firstWith(among, joins.get(0).meeting());
    }

    /** Files a joint by whether the corner strip there already runs toward it, or could turn to; else leaves it out. */
    private static void sortJoint(StripWorld world, CornerPath.Joint joint, List<CornerPath.Joint> waiting,
        List<CornerPath.Joint> turnable) {
        CornerStrip there = world.cornerAt(joint.at());
        if (there == null) {
            return;
        }
        if (there.meets(joint.end())) {
            waiting.add(joint);
        } else if (turnedToward(world, joint.at(), there, joint.end()) != null) {
            turnable.add(joint);
        }
    }

    /**
     * The way between one joint wanted and any later one to another corner strip, among the paths given, if there is
     * one. Two joints to one corner strip are never both taken, as two to one strip never are.
     */
    @Nullable
    private static CornerPath firstPairWith(List<CornerPath.Joint> joins, int one, List<CornerPath> among) {
        for (int other = one + 1; other < joins.size(); other++) {
            boolean sameStrip = joins.get(one).at().equals(joins.get(other).at());
            CornerPath path = sameStrip ? null
                : CornerPath.between(joins.get(one).meeting(), joins.get(other).meeting());
            if (path != null && among.contains(path)) {
                return path;
            }
        }
        return null;
    }

    /** The first of the paths given with an end, the best of them as they are ranked. */
    private static CornerPath firstWith(List<CornerPath> paths, CornerPath.End end) {
        return paths.stream().filter(path -> path.has(end)).findFirst().orElseThrow();
    }

    /**
     * Has the corner strip one of a new corner strip's ends goes on into meet it there: one already running toward it,
     * as it is, else one that can turn to, turned.
     */
    private static void meetAt(Overlay<CornerStrip> world, BlockPos pos, CornerPath.End end) {
        CornerPath.Joint joint = end.joint(pos);
        CornerStrip there = world.cornerAt(joint.at());
        CornerStrip met = there == null || there.meets(joint.end()) ? there
            : turnedToward(world, joint.at(), there, joint.end());
        if (met != null) {
            world.put(joint.at(), met);
        }
    }

    /**
     * The way a corner strip runs once turned to run out at an end too: on toward a corner strip it joins at another
     * end, or from an end it is cut at, else straight along the new end's edge; none where that makes no way, nothing
     * would hold it so, or it is joined or cut at both its ends.
     */
    @Nullable
    private static CornerStrip turnedToward(StripWorld world, BlockPos at, CornerStrip strip, CornerPath.End end) {
        List<CornerPath.End> fixed = strip.ends().stream()
            .filter(own -> strip.cutAt(own) || Laid.meetsAt(world, own.joint(at))).toList();
        if (fixed.size() == 2) {
            return null;
        }
        CornerPath turned = fixed.isEmpty() ? CornerPath.along(end.edge()) : CornerPath.between(fixed.get(0), end);
        CornerStrip now = turned == null ? null : withCutsOf(strip, turned);
        return now != null && now.survives(world, at) ? now : null;
    }

    /** A corner strip turned to a new path, still cut at an end it was cut at and kept, plain at its others. */
    private static CornerStrip withCutsOf(CornerStrip was, CornerPath path) {
        EndKind first = was.cutAt(path.first()) ? EndKind.CUT : EndKind.PLAIN;
        EndKind second = was.cutAt(path.second()) ? EndKind.CUT : EndKind.PLAIN;
        return new CornerStrip(path, first, second);
    }
}

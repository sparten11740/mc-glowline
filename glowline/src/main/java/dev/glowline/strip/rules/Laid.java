package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A strip of either kind as it is laid in its block: the LED strip lying on a face ({@link Strip}), or the corner strip
 * tucked into an edge where two faces meet ({@link CornerStrip}). Each has two ends, each plain or cut (and a strip's
 * also round), where it goes on into a strip of its own kind in a block beside it; the two kinds' ends never meet, so a
 * run is all of one kind. What is the same for both is here: which strips one joins, the run it walks, the ends shears
 * cut and mend, and what holds it. How each kind lies and is laid is its own ({@link StripLaying},
 * {@link CornerLaying}).
 */
public interface Laid {
    /** Where a strip leaves its block: against one face of it or two, toward a side, where it may join another. */
    interface End {
        /** The faces of its block it lies against there: a strip's one face, the two at a corner strip's edge. */
        List<Direction> faces();

        /** The side of its block it leaves toward. */
        Direction leaving();

        /**
         * The blocks a strip leaving its block here, in a block, may go on into, each with the end of a strip there
         * that would meet it.
         */
        List<? extends Joint> joints(BlockPos at);
    }

    /** A block an end may go on into, and the end of a strip there that would meet it. */
    interface Joint {
        BlockPos at();

        End end();
    }

    /** Its two ends, its first and its second. */
    List<? extends End> ends();

    /** What it does at one of its ends. */
    EndKind at(End end);

    /** The same strip doing otherwise at one of its ends, as shears leave it. */
    Laid with(End end, EndKind kind);

    /** Turned or mirrored, as its block is, each end keeping its kind wherever it now lies. */
    Laid turned(UnaryOperator<Direction> turn);

    /**
     * As it lies once the strips round it have changed, as a world shows them: a strip fills each corner it goes on
     * round into a strip, and stops filling one it no longer does; a corner strip stays as it is.
     */
    Laid settled(StripWorld world, BlockPos at);

    /** Whether it is cut at one of its ends, joining nothing there. */
    default boolean cutAt(End end) {
        return ends().contains(end) && at(end) == EndKind.CUT;
    }

    /** Whether it runs out at an end uncut, so a strip whose end goes on into its block there joins it. */
    default boolean meets(End end) {
        return ends().contains(end) && at(end) != EndKind.CUT;
    }

    /** The faces of its block it lies against, each once: what holds it, and what powers it as its own indicator. */
    default List<Direction> faces() {
        List<Direction> faces = new ArrayList<>();
        ends().stream().flatMap(end -> end.faces().stream()).filter(face -> !faces.contains(face))
            .forEach(faces::add);
        return faces;
    }

    /**
     * Whether it stays in its block, in a world: only while what it lies against holds it at each end, a strip by the
     * face that end lies on, a corner strip by either face meeting at that end's edge.
     */
    default boolean survives(StripWorld world, BlockPos at) {
        return ends().stream().allMatch(end -> end.faces().stream().anyMatch(face -> world.holds(at, face)));
    }

    /** The ends at which it goes on into another strip, in a block of a world: where it is joined. */
    default List<End> joinedEnds(StripWorld world, BlockPos at) {
        List<End> joined = new ArrayList<>();
        ends().stream().filter(end -> !cutAt(end) && end.joints(at).stream().anyMatch(joint -> meetsAt(world, joint)))
            .forEach(joined::add);
        return joined;
    }

    /** The blocks its uncut ends go on into where a strip there meets it, in a world: those joined to it in its run. */
    default List<BlockPos> joinedTo(StripWorld world, BlockPos at) {
        return ends().stream().filter(end -> !cutAt(end)).flatMap(end -> end.joints(at).stream())
            .filter(joint -> meetsAt(world, joint)).map(Joint::at).toList();
    }

    /** Whether a strip lies at a joint, in a world, that runs out toward it uncut. */
    static boolean meetsAt(StripWorld world, Joint joint) {
        Laid there = world.laidAt(joint.at());
        return there != null && there.meets(joint.end());
    }
}

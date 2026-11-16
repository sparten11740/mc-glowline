package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Where a corner strip runs through its block: tucked into the edges where two of the block's faces meet, from one end
 * to the other, each end at a corner of the block. It runs the whole length of one edge, straight, or along two edges
 * meeting at a corner, turning there: round a room's corner along its ceiling, say, or from a ceiling's edge down the
 * corner where two walls meet. A corner strip leaving its block at an end goes on along the same edge in the block
 * beside it, so corner strips join only one another, never strips lying on a face, whose ends lie at the middles of a
 * face's edges.
 *
 * <p>There are 36 paths, numbered in the order {@link #ALL} lists them: 12 straight and 24 turning, every end in order
 * of its edge (see {@link Edge}) and then of the side it leaves toward, in Direction's order, and every pair of them
 * that makes a path, by the first end and then the second. A corner strip's block state keeps its path by that number,
 * so the numbering is frozen: worlds saved with it must load the same, and corner_paths.json, which the generator
 * reads, records it.
 */
public record CornerPath(End first, End second) {
    /** Every end, in order: by its edge, and then by the side it leaves toward, in Direction's order. */
    private static final List<End> ENDS = everyEnd();
    /** Every path, numbered by its place here. */
    public static final List<CornerPath> ALL = everyPath();
    /** Each path's number. */
    private static final Map<CornerPath, Integer> NUMBERS = numbers();

    /**
     * An edge of a block, where two of its faces meet, named by them in Direction's order ("up-north"): the line a
     * corner strip is tucked into, held there by either face.
     */
    public record Edge(Direction one, Direction other) {
        /** Every edge, in order: by its first face and then its second, each in Direction's order. */
        public static final List<Edge> ALL = everyEdge();

        /** An edge is two faces that meet, the first before the second in Direction's order. */
        public Edge {
            if (one.getAxis() == other.getAxis() || one.ordinal() > other.ordinal()) {
                throw new IllegalArgumentException("No edge between " + one + " and " + other + " in that order");
            }
        }

        /** The edge where two faces meet, named either way round. */
        public static Edge of(Direction face, Direction other) {
            return face.ordinal() < other.ordinal() ? new Edge(face, other) : new Edge(other, face);
        }

        /** An edge by its name, as {@link #toString()} gives it ("up-north"). */
        public static Edge parse(String name) {
            String[] faces = name.split("-");
            return of(StripPath.directionNamed(faces[0]), StripPath.directionNamed(faces[1]));
        }

        /** Its two faces. */
        public List<Direction> faces() {
            return List.of(one, other);
        }

        /** The axis it runs along: neither face's. */
        public Direction.Axis axis() {
            return Direction.Axis.values()[3 - one.getAxis().ordinal() - other.getAxis().ordinal()];
        }

        /** Turned or mirrored, as its block is. */
        public Edge turned(UnaryOperator<Direction> turn) {
            return of(turn.apply(one), turn.apply(other));
        }

        /** Its faces, as "up-north". */
        @Override
        public String toString() {
            return one.getSerializedName() + "-" + other.getSerializedName();
        }

        private static List<Edge> everyEdge() {
            List<Edge> edges = new ArrayList<>();
            for (Direction one : Direction.values()) {
                Arrays.stream(Direction.values())
                    .filter(other -> other.ordinal() > one.ordinal() && other.getAxis() != one.getAxis())
                    .forEach(other -> edges.add(new Edge(one, other)));
            }
            return List.copyOf(edges);
        }
    }

    /** Where a corner strip leaves its block: at a corner of it, along an edge, toward the side that edge ends at. */
    public record End(Edge edge, Direction toward) implements Laid.End {
        /** An end by its name, as {@link #toString()} gives it and the scenarios and corner_paths.json write it. */
        public static End parse(String name) {
            String[] parts = name.split(":");
            return new End(Edge.parse(parts[0]), StripPath.directionNamed(parts[1]));
        }

        /** Turned or mirrored, as its block is. */
        public End turned(UnaryOperator<Direction> turn) {
            return new End(edge.turned(turn), turn.apply(toward));
        }

        /** The two faces meeting at its edge. */
        @Override
        public List<Direction> faces() {
            return edge.faces();
        }

        @Override
        public Direction leaving() {
            return toward;
        }

        @Override
        public List<Joint> joints(BlockPos at) {
            return List.of(joint(at));
        }

        /**
         * Where a corner strip leaving its block here goes on: along the same edge in the block beside it, coming in at
         * the corner it leaves by; the block and the end of the corner strip there.
         */
        public Joint joint(BlockPos at) {
            return new Joint(at.relative(toward), new End(edge, toward.getOpposite()));
        }

        /** The edge and the side, as "up-north:west". */
        @Override
        public String toString() {
            return edge + ":" + toward.getSerializedName();
        }
    }

    /** A block a corner strip's end goes on into, and the end of a corner strip there that would meet it. */
    public record Joint(BlockPos at, End end) implements Laid.Joint {
        /** The end of a corner strip on this side that meets the one at the joint: the joint's end, seen from here. */
        public End meeting() {
            return new End(end.edge(), end.toward().getOpposite());
        }
    }

    /** A bar tucked into an edge, from the edge's middle out to its end toward a side. */
    public record Arm(Edge edge, Direction toward) {
    }

    /** The path numbered so, as the block state keeps it. */
    public static CornerPath of(int number) {
        return ALL.get(number);
    }

    /** Its number, as the block state keeps it; only a path from {@link #between} or {@link #ALL} has one. */
    public int number() {
        Integer number = NUMBERS.get(this);
        if (number == null) {
            throw new IllegalStateException(this + " is no corner path, or has its ends the wrong way round");
        }
        return number;
    }

    /** The path between two ends, either way round, if they make one. */
    @Nullable
    public static CornerPath between(End one, End other) {
        boolean ordered = ENDS.indexOf(one) < ENDS.indexOf(other);
        CornerPath path = ordered ? new CornerPath(one, other) : new CornerPath(other, one);
        return NUMBERS.containsKey(path) ? path : null;
    }

    /** The path straight along an edge, its whole length. */
    public static CornerPath along(Edge edge) {
        List<End> ends = ENDS.stream().filter(end -> end.edge().equals(edge)).toList();
        return between(ends.get(0), ends.get(1));
    }

    /** Every path lying along an edge: straight along it first, then each turning at either of its ends. */
    public static List<CornerPath> through(Edge edge) {
        return ALL.stream().filter(path -> path.edges().contains(edge))
            .sorted(Comparator.comparingInt(path -> path.edges().size())).toList();
    }

    /** Whether it has the end given. */
    public boolean has(Laid.End end) {
        return first.equals(end) || second.equals(end);
    }

    /** Its two ends. */
    public List<End> ends() {
        return List.of(first, second);
    }

    /** The edges it lies along: one, straight, or two meeting at the corner it turns at. */
    public List<Edge> edges() {
        return first.edge().equals(second.edge()) ? List.of(first.edge()) : List.of(first.edge(), second.edge());
    }

    /**
     * Its bars: out from the middle of each edge it lies along to each end of that edge, both ends of one edge
     * straight, and of two turning, those reaching the corner it turns at meeting there.
     */
    public List<Arm> arms() {
        List<Arm> arms = new ArrayList<>();
        for (End end : ends()) {
            List.of(new Arm(end.edge(), end.toward()), new Arm(end.edge(), end.toward().getOpposite())).stream()
                .filter(arm -> !arms.contains(arm)).forEach(arms::add);
        }
        return arms;
    }

    /** Turned or mirrored, as its block is. */
    public CornerPath turned(UnaryOperator<Direction> turn) {
        CornerPath path = between(first.turned(turn), second.turned(turn));
        return path == null ? this : path;
    }

    /** Its ends, as "up-north:west up-north:east". */
    @Override
    public String toString() {
        return first + " " + second;
    }

    /**
     * Whether two ends make a path: the two ends of one edge, straight along it; or ends of two edges sharing a face
     * and meeting at a corner, each at its edge's far end from that corner, turning there.
     */
    private static boolean makesPath(End one, End other) {
        if (one.edge().equals(other.edge())) {
            return one.toward() != other.toward();
        }
        Direction shared = sharedFace(one.edge(), other.edge());
        if (shared == null) {
            return false;
        }
        Direction oneElse = otherFace(one.edge(), shared);
        Direction otherElse = otherFace(other.edge(), shared);
        return oneElse.getAxis() != otherElse.getAxis() && one.toward() == otherElse.getOpposite()
            && other.toward() == oneElse.getOpposite();
    }

    /** The face two different edges share, or nothing where they share none. */
    @Nullable
    private static Direction sharedFace(Edge one, Edge other) {
        return one.faces().stream().filter(other.faces()::contains).findFirst().orElse(null);
    }

    /** An edge's face other than one of its two. */
    private static Direction otherFace(Edge edge, Direction face) {
        return edge.one() == face ? edge.other() : edge.one();
    }

    private static List<End> everyEnd() {
        List<End> ends = new ArrayList<>();
        for (Edge edge : Edge.ALL) {
            Arrays.stream(Direction.values()).filter(side -> side.getAxis() == edge.axis())
                .forEach(side -> ends.add(new End(edge, side)));
        }
        return List.copyOf(ends);
    }

    private static List<CornerPath> everyPath() {
        List<CornerPath> paths = new ArrayList<>();
        for (int one = 0; one < ENDS.size(); one++) {
            End from = ENDS.get(one);
            ENDS.subList(one + 1, ENDS.size()).stream().filter(to -> makesPath(from, to))
                .forEach(to -> paths.add(new CornerPath(from, to)));
        }
        return List.copyOf(paths);
    }

    private static Map<CornerPath, Integer> numbers() {
        Map<CornerPath, Integer> numbers = new HashMap<>();
        for (int number = 0; number < ALL.size(); number++) {
            numbers.put(ALL.get(number), number);
        }
        return Map.copyOf(numbers);
    }
}

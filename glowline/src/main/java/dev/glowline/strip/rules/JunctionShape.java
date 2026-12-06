package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/**
 * How a junction lies in its block (docs/plan.md 3, decision 19): flat on one face of it, with an arm from the face's
 * middle out to each of three of its edges, a T, the one edge left bare its gap, or to all four, a cross. Each arm
 * ends where a strip's end would, at the middle of its edge ({@link StripPath.End}), so a junction meets strips as a
 * strip meets them.
 *
 * <p>There are 30 shapes, numbered in the order {@link #ALL} lists them: every face in {@link Direction}'s order, and
 * on each the T's by their gap in Direction's order and then the cross. A junction's block state keeps its shape by
 * that number, so the numbering is frozen: worlds saved with it must load the same, and junction_shapes.json records
 * it.
 *
 * @param gap the edge of its face with no arm, or nothing for a cross
 */
public record JunctionShape(Direction face, @Nullable Direction gap) {
    /** Every shape, numbered by its place here. */
    public static final List<JunctionShape> ALL = everyShape();
    /** Each shape's number. */
    private static final Map<JunctionShape, Integer> NUMBERS = numbers();
    /** How many arms a T has, the fewest a junction has. */
    public static final int FEWEST_ARMS = 3;

    /** The shape numbered so, as the block state keeps it. */
    public static JunctionShape of(int number) {
        return ALL.get(number);
    }

    /** Its number, as the block state keeps it. */
    public int number() {
        return NUMBERS.get(this);
    }

    /**
     * The shape with arms out to the ends given, three or four of one face's; nothing for fewer, or ends on more than
     * one face.
     */
    @Nullable
    public static JunctionShape with(Set<StripPath.End> arms) {
        if (arms.size() < FEWEST_ARMS || arms.stream().map(StripPath.End::face).distinct().count() != 1) {
            return null;
        }
        Direction face = arms.iterator().next().face();
        Direction gap = StripPath.endsOf(face).stream().filter(end -> !arms.contains(end)).map(StripPath.End::edge)
            .findFirst().orElse(null);
        return new JunctionShape(face, gap);
    }

    /** Its arms' ends, in Direction's order of their edges: three for a T, four for a cross. */
    public List<StripPath.End> ends() {
        return StripPath.endsOf(face).stream().filter(end -> end.edge() != gap).toList();
    }

    /** Its bars: out from its face's middle to each of its arms' edges. */
    public List<StripPath.Arm> arms() {
        return ends().stream().map(end -> new StripPath.Arm(face, end.edge())).toList();
    }

    /** Turned or mirrored, as its block is. */
    public JunctionShape turned(UnaryOperator<Direction> turn) {
        return new JunctionShape(turn.apply(face), gap == null ? null : turn.apply(gap));
    }

    /** Its arms' ends, as "down:north down:south down:west". */
    @Override
    public String toString() {
        return String.join(" ", ends().stream().map(StripPath.End::toString).toList());
    }

    private static List<JunctionShape> everyShape() {
        List<JunctionShape> shapes = new ArrayList<>();
        for (Direction face : Direction.values()) {
            StripPath.endsOf(face).forEach(end -> shapes.add(new JunctionShape(face, end.edge())));
            shapes.add(new JunctionShape(face, null));
        }
        return List.copyOf(shapes);
    }

    private static Map<JunctionShape, Integer> numbers() {
        Map<JunctionShape, Integer> numbers = new HashMap<>();
        for (int number = 0; number < ALL.size(); number++) {
            numbers.put(ALL.get(number), number);
        }
        return Map.copyOf(numbers);
    }
}

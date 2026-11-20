package dev.glowline.controller.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A controller's runs as straight pieces of light (docs/plan.md 4.6), for whatever casts real coloured light for them:
 * the bars of its strips joined end to end into straight stretches, each along one line, on one face or in one corner
 * where two meet; each stretch cut into pieces of at most so many strips, where the run's light differs strip to
 * strip, so a comet or a rainbow moves in the light it casts too; and where that makes more pieces than a panel may
 * cast, those lying near each other joined into one, in ever larger cells of the world, so the light stays where the
 * strips lie. Worked out once a walk, the same on every version; a frame only colours each piece, in the average of
 * its bars' light.
 */
public final class RunStretches {
    /**
     * A bar of a strip as the pieces are worked out from it: its box, in blocks from the controller's corner, the faces
     * it lies against (the one a strip lies on, the two meeting at a corner strip's edge, the first the one its line is
     * reckoned on), the side it runs toward, and the strip it is part of.
     */
    public record Bar(AABB box, List<Direction> faces, Direction edge, BlockPos strip) {
        /** The first face it lies against, on which its line is reckoned. */
        Direction face() {
            return faces.get(0);
        }
    }

    /**
     * A straight piece of a run's light: its two ends, in blocks from the controller's corner, along the middle of its
     * bars, or for corner strips a little way out of their corner ({@link #OUT_OF_CORNER}); the faces its strips lie
     * against, the one of strips on a face or the two at corner strips' edge, or none where it joins strips lying
     * otherwise; the bars it covers, by their places in the list it was worked out from; and the bars whose light is
     * its light at each end, so its light runs from the one to the other: its own end bar, and at a join with the next
     * piece along its stretch that piece's bar there too, so the two meet in one light.
     */
    public record Piece(Vec3 from, Vec3 to, List<Direction> faces, int[] bars, int[] fromBars, int[] toBars) {
        /** A piece in one light throughout, its bars' all together at either end. */
        public Piece(Vec3 from, Vec3 to, List<Direction> faces, int[] bars) {
            this(from, to, faces, bars, bars, bars);
        }

        /**
         * The way its light faces, one block long: out of the face its strips lie on, or straight out of the corner
         * where the two faces at corner strips' edge meet, half out of each; nothing where it joins strips lying
         * otherwise.
         */
        @Nullable
        public Vec3 facing() {
            return faces.isEmpty() ? null : outOf(faces);
        }
    }

    /** A line bars may lie along: the first face they lie against, the axis they run along, and where it lies. */
    private record Line(Direction face, Direction.Axis along, long plane, long across) {
    }

    /** A cell of the world pieces are joined in, by its corner, in cells from the controller's corner. */
    private record Cell(long x, long y, long z) {
    }

    /**
     * How finely bars' places are told apart, in blocks, so two that line up or meet are seen to though their boxes
     * were moved by different sums: far finer than a pixel.
     */
    private static final double GRAIN = 1 / 1024.0;
    /** The smallest cell pieces are joined in, in blocks; each cell after it is twice as wide. */
    private static final double FIRST_CELL = 1;
    /**
     * How far corner strips' light comes from out of their corner, in blocks, along the way it faces. From the middle
     * of their bars, a sixteenth of a block out of each face, it lit the wall and the ceiling either side brightest
     * against the bars and reached them farther off at a grazing angle, colouring them weakly; from a quarter block
     * out it lights them most half a block from the corner and more fully on from there (docs/plan.md 4.6), and still
     * lies within the strips' own blocks, so a light renderer still takes it for theirs.
     */
    private static final double OUT_OF_CORNER = 0.25;

    private RunStretches() {
    }

    /**
     * The straight pieces of a run's light, worked out from its bars: each stretch cut into pieces of at most so many
     * strips, then those near each other joined until no more than so many are left.
     */
    public static List<Piece> of(List<Bar> bars, int mostStrips, int mostPieces) {
        List<Piece> pieces = new ArrayList<>();
        stretches(bars).forEach(stretch -> pieces.addAll(cut(stretch, bars, mostStrips)));
        List<Piece> joined = pieces;
        for (double cell = FIRST_CELL; joined.size() > mostPieces; cell *= 2) {
            joined = joinedIn(joined, cell);
        }
        return joined;
    }

    /** The light of some bars together: the average of their lights, each red, green and blue, found by place. */
    public static int colour(int[] bars, int[] lights) {
        long red = 0;
        long green = 0;
        long blue = 0;
        for (int bar : bars) {
            red += lights[bar] >> 16 & 0xFF;
            green += lights[bar] >> 8 & 0xFF;
            blue += lights[bar] & 0xFF;
        }
        int count = bars.length;
        return average(red, count) << 16 | average(green, count) << 8 | average(blue, count);
    }

    private static int average(long sum, int count) {
        return (int) Math.round(sum / (double) count);
    }

    /** The bars lying end to end along one line on one face, each stretch's in order along it, by their places. */
    private static List<List<Integer>> stretches(List<Bar> bars) {
        Map<Line, List<Integer>> lines = new LinkedHashMap<>();
        for (int bar = 0; bar < bars.size(); bar++) {
            lines.computeIfAbsent(lineOf(bars.get(bar)), line -> new ArrayList<>()).add(bar);
        }
        List<List<Integer>> stretches = new ArrayList<>();
        lines.forEach((line, onIt) -> stretches.addAll(endToEnd(line.along(), onIt, bars)));
        return stretches;
    }

    /** The line a bar lies along. */
    private static Line lineOf(Bar bar) {
        Direction.Axis onto = bar.face().getAxis();
        Direction.Axis across = Halos.across(bar.face(), bar.edge());
        double plane = bar.face().getAxisDirection() == Direction.AxisDirection.NEGATIVE
            ? bar.box().min(onto) : bar.box().max(onto);
        double middle = (bar.box().min(across) + bar.box().max(across)) / 2;
        return new Line(bar.face(), bar.edge().getAxis(), Math.round(plane / GRAIN), Math.round(middle / GRAIN));
    }

    /** The bars along one line, split where a gap lies between two, each stretch in order along the line. */
    private static List<List<Integer>> endToEnd(Direction.Axis along, List<Integer> onLine, List<Bar> bars) {
        List<Integer> sorted = new ArrayList<>(onLine);
        sorted.sort(Comparator.comparingDouble(bar -> bars.get(bar).box().min(along)));
        List<List<Integer>> stretches = new ArrayList<>();
        List<Integer> stretch = new ArrayList<>();
        double reached = Double.NEGATIVE_INFINITY;
        for (int bar : sorted) {
            AABB box = bars.get(bar).box();
            if (box.min(along) > reached + GRAIN) {
                stretch = new ArrayList<>();
                stretches.add(stretch);
            }
            stretch.add(bar);
            reached = Math.max(reached, box.max(along));
        }
        return stretches;
    }

    /**
     * A stretch cut into pieces of at most so many strips each, in order along it, each meeting the next in one light.
     */
    private static List<Piece> cut(List<Integer> stretch, List<Bar> bars, int mostStrips) {
        List<List<Integer>> cuts = new ArrayList<>();
        List<Integer> piece = new ArrayList<>();
        Set<BlockPos> strips = new HashSet<>();
        for (int bar : stretch) {
            BlockPos strip = bars.get(bar).strip();
            if (strips.size() == mostStrips && !strips.contains(strip)) {
                cuts.add(piece);
                piece = new ArrayList<>();
                strips.clear();
            }
            piece.add(bar);
            strips.add(strip);
        }
        cuts.add(piece);
        List<Piece> pieces = new ArrayList<>();
        for (int at = 0; at < cuts.size(); at++) {
            pieces.add(piece(cuts, at, bars));
        }
        return pieces;
    }

    /**
     * The piece over one cut of a stretch's bars along one line, from the nearest end of any to the farthest, along
     * their middle, or out of their corner where they lie against two faces; its light at each end its end bar's, and
     * at a join the bar's across it too, the bars lying in order along the stretch.
     */
    private static Piece piece(List<List<Integer>> cuts, int at, List<Bar> bars) {
        List<Integer> piece = cuts.get(at);
        Bar first = bars.get(piece.get(0));
        Direction.Axis along = first.edge().getAxis();
        double from = piece.stream().mapToDouble(bar -> bars.get(bar).box().min(along)).min().orElseThrow();
        double to = piece.stream().mapToDouble(bar -> bars.get(bar).box().max(along)).max().orElseThrow();
        Vec3 line = lineThrough(first);
        int[] fromBars = at == 0 ? new int[] {piece.get(0)}
            : new int[] {piece.get(0), cuts.get(at - 1).get(cuts.get(at - 1).size() - 1)};
        int[] toBars = at == cuts.size() - 1 ? new int[] {piece.get(piece.size() - 1)}
            : new int[] {piece.get(piece.size() - 1), cuts.get(at + 1).get(0)};
        return new Piece(line.with(along, from), line.with(along, to), first.faces(),
            piece.stream().mapToInt(Integer::intValue).toArray(), fromBars, toBars);
    }

    /**
     * Where the light of bars lying along one line runs, across that line: along their middle on a face; out of the
     * corner two faces meet at, along the way their light faces, so far ({@link #OUT_OF_CORNER}).
     */
    private static Vec3 lineThrough(Bar bar) {
        Vec3 middle = bar.box().getCenter();
        return bar.faces().size() < 2 ? middle : middle.add(outOf(bar.faces()).scale(OUT_OF_CORNER));
    }

    /**
     * The way out of faces a strip lies against, one block long: out of the face, or straight out of the corner where
     * two meet, half out of each.
     */
    private static Vec3 outOf(List<Direction> faces) {
        Vec3 out = Vec3.ZERO;
        for (Direction face : faces) {
            out = out.subtract(face.getStepX(), face.getStepY(), face.getStepZ());
        }
        return out.normalize();
    }

    /** Pieces joined, those whose middles lie in one cell so many blocks wide becoming one, in the order they came. */
    private static List<Piece> joinedIn(List<Piece> pieces, double cell) {
        Map<Cell, List<Piece>> cells = new LinkedHashMap<>();
        for (Piece piece : pieces) {
            Vec3 middle = piece.from().add(piece.to()).scale(0.5);
            Cell at = new Cell((long) Math.floor(middle.x / cell), (long) Math.floor(middle.y / cell),
                (long) Math.floor(middle.z / cell));
            cells.computeIfAbsent(at, key -> new ArrayList<>()).add(piece);
        }
        return cells.values().stream().map(RunStretches::joined).toList();
    }

    /**
     * Pieces as one: between the two of their ends farthest apart along the way they spread farthest, so pieces of one
     * line join into exactly their stretch; against their faces where all lie against the same; covering every bar each
     * covers, in their light all together at either end.
     */
    private static Piece joined(List<Piece> pieces) {
        if (pieces.size() == 1) {
            return pieces.get(0);
        }
        List<Vec3> ends = pieces.stream().flatMap(piece -> Stream.of(piece.from(), piece.to())).toList();
        Direction.Axis widest = Arrays.stream(Direction.Axis.values())
            .max(Comparator.comparingDouble(axis -> spread(ends, axis))).orElseThrow();
        Comparator<Vec3> along = Comparator.comparingDouble(end -> end.get(widest));
        List<Direction> faces = pieces.get(0).faces();
        boolean sameFaces = pieces.stream().allMatch(piece -> piece.faces().equals(faces));
        int[] bars = pieces.stream().flatMapToInt(piece -> Arrays.stream(piece.bars())).toArray();
        return new Piece(ends.stream().min(along).orElseThrow(), ends.stream().max(along).orElseThrow(),
            sameFaces ? faces : List.of(), bars);
    }

    /** How far apart the farthest two ends lie along an axis, in blocks. */
    private static double spread(List<Vec3> ends, Direction.Axis axis) {
        double least = ends.stream().mapToDouble(end -> end.get(axis)).min().orElseThrow();
        double most = ends.stream().mapToDouble(end -> end.get(axis)).max().orElseThrow();
        return most - least;
    }
}

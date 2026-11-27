package dev.glowline.compat.luminel.client;

import dev.glowline.controller.client.RunLights;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * The order the pieces of a run's light are handed to Luminel in, the same whoever casts them: each piece's ends taken
 * least first in the world, the pieces by their least ends. So a run changing hands, its group taken on by its new
 * owner ({@link GivenUpGroups}), keeps each piece's light at the index it had, its ends where they were: Luminel moves
 * nothing, eases nothing along the run and works no light's blocks or volume out again, where a piece handed at another
 * index slid its light over to it for a tick and could stand in for nothing for a second. And back, for the halo, from
 * a piece of the frame to the light standing for it.
 */
final class PieceOrder {
    /** How finely ends are told apart in the world, in blocks: a 64th, so sums of halves and 32nds compare exactly. */
    private static final double STEP = 64;
    /** The order of places in the world, x first, then y, then z, each to the {@link #STEP}. */
    private static final Comparator<Vec3> WORLD_ORDER = Comparator.<Vec3>comparingLong(at -> Math.round(at.x * STEP))
        .thenComparingLong(at -> Math.round(at.y * STEP)).thenComparingLong(at -> Math.round(at.z * STEP));
    /** The pieces' order by their least ends, laid out from a corner, then by their other ends. */
    private static final Comparator<Placed> PLACED_ORDER = Comparator.comparing(Placed::least, WORLD_ORDER)
        .thenComparing(Placed::most, WORLD_ORDER);

    /** A piece of the frame by its place in it, its ends least first, and those ends in the world. */
    private record Placed(int piece, RunLights.Shine shine, Vec3 least, Vec3 most) {
    }

    /** The pieces in the order handed over, each its ends least first. */
    private final List<RunLights.Shine> shines;
    /** The index among those of the light for each piece of the frame, by the frame's order. */
    private final int[] lightOfPiece;

    private PieceOrder(List<RunLights.Shine> shines, int[] lightOfPiece) {
        this.shines = shines;
        this.lightOfPiece = lightOfPiece;
    }

    /** The order the pieces of a frame, laid out from a corner, are handed over in. */
    static PieceOrder of(BlockPos corner, List<RunLights.Shine> pieces) {
        Vec3 origin = Vec3.atLowerCornerOf(corner);
        List<Placed> placed = new ArrayList<>();
        for (int piece = 0; piece < pieces.size(); piece++) {
            placed.add(placedLeastFirst(piece, pieces.get(piece), origin));
        }
        placed.sort(PLACED_ORDER);
        int[] lightOfPiece = new int[pieces.size()];
        List<RunLights.Shine> shines = new ArrayList<>();
        for (Placed each : placed) {
            lightOfPiece[each.piece()] = shines.size();
            shines.add(each.shine());
        }
        return new PieceOrder(List.copyOf(shines), lightOfPiece);
    }

    /** A piece turned round where its far end lies first in the world, its colours with it, so the same light shows. */
    private static Placed placedLeastFirst(int piece, RunLights.Shine shine, Vec3 origin) {
        Vec3 from = origin.add(shine.from());
        Vec3 to = origin.add(shine.to());
        if (WORLD_ORDER.compare(to, from) >= 0) {
            return new Placed(piece, shine, from, to);
        }
        RunLights.Shine turned = new RunLights.Shine(shine.to(), shine.from(), shine.facing(), shine.toRgb(),
            shine.fromRgb());
        return new Placed(piece, turned, to, from);
    }

    /** The pieces in the order handed over, each its ends least first. */
    List<RunLights.Shine> shines() {
        return shines;
    }

    /** The index of the light standing for a piece of the frame, by its place in the frame; -1 for none. */
    int lightOf(int piece) {
        return piece >= 0 && piece < lightOfPiece.length ? lightOfPiece[piece] : -1;
    }
}

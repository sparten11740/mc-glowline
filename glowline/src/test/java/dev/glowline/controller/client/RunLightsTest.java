package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.glowline.strip.rules.Glow;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * Where a sink shows a run's light piece by piece (docs/plan.md 4.6, decision 15), a bar keeps its halo exactly while
 * the light of the piece it lies in does not show: every bar where no piece's light shows, as where no light renderer
 * draws, and none where every piece's does.
 */
class RunLightsTest {
    /** How many quads of halo each bar has, one either side of it, and how many numbers place a quad's corners. */
    private static final int QUADS_A_BAR = 2;
    private static final int QUAD_NUMBERS = 12;
    /** A frame of three bars in two pieces, the first over the first and last bars, the second over the middle one. */
    private static final RunLights.Frame FRAME = new RunLights.Frame(List.of(), halos(3), Glow.FULL,
        List.of(piece(0, 2), piece(1)), new int[3]);

    /** Where no piece's light shows, every bar keeps its halo. */
    @Test
    void everyBarKeepsItsHaloWhereNoPieceShows() {
        assertEquals(List.of(0, 0, 1, 1, 2, 2), bars(FRAME.uncastHalos(GlowLights.Cast.NONE)));
    }

    /** Where some pieces' light shows, the bars of the others keep their halo, found by their places. */
    @Test
    void theBarsOfPiecesNotShownKeepTheirHalo() {
        assertEquals(List.of(1, 1), bars(FRAME.uncastHalos(piece -> piece == 0)));
        assertEquals(List.of(0, 0, 2, 2), bars(FRAME.uncastHalos(piece -> piece == 1)));
    }

    /** Where every piece's light shows, no bar keeps its halo. */
    @Test
    void noBarKeepsItsHaloWhereEveryPieceShows() {
        assertEquals(List.of(), bars(FRAME.uncastHalos(piece -> true)));
    }

    /** Each bar's quads of halo, bar by bar. */
    private static List<RunLights.Halo> halos(int barCount) {
        List<RunLights.Halo> halos = new ArrayList<>();
        for (int bar = 0; bar < barCount; bar++) {
            for (int quad = 0; quad < QUADS_A_BAR; quad++) {
                halos.add(new RunLights.Halo(new float[QUAD_NUMBERS], 0x66FF0000, bar));
            }
        }
        return halos;
    }

    /** A piece over the bars at those places; where it lies does not matter here. */
    private static RunStretches.Piece piece(int... bars) {
        return new RunStretches.Piece(Vec3.ZERO, Vec3.ZERO, Direction.DOWN, bars);
    }

    /** The bars the halos are round, by their places, in order. */
    private static List<Integer> bars(List<RunLights.Halo> halos) {
        return halos.stream().map(RunLights.Halo::bar).toList();
    }
}

package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.glowline.strip.rules.Glow;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * Where a sink shows a run's light piece by piece (docs/plan.md 4.6, decision 15), a bar keeps its halo as strongly as
 * the light of the piece it lies in does not show: every bar whole where no piece's light shows, as where no light
 * renderer draws, none where every piece's shows whole, and fading between as a piece's light fades in or out; and each
 * piece's light runs from its light at one end to its light at the other.
 */
class RunLightsTest {
    /** How many quads of halo each bar has, one either side of it, and how many numbers place a quad's corners. */
    private static final int QUADS_A_BAR = 2;
    private static final int QUAD_NUMBERS = 12;
    /** Each halo's colour at the bar, red, and its opacity there, out of 255. */
    private static final int HALO_RGB = 0xFF0000;
    private static final int HALO_ALPHA = 0x66;
    /** A frame of three bars in two pieces, the first over the first and last bars, the second over the middle one. */
    private static final RunLights.Frame FRAME = new RunLights.Frame(List.of(), halos(3), Glow.FULL,
        List.of(piece(0, 2), piece(1)), new int[3]);

    /** Where no piece's light shows, every bar keeps its halo. */
    @Test
    void everyBarKeepsItsHaloWhereNoPieceShows() {
        assertEquals(List.of(0, 0, 1, 1, 2, 2), bars(FRAME.uncastHalos(GlowLights.Shown.NONE)));
        assertEquals(List.of(HALO_ALPHA), alphas(FRAME.uncastHalos(GlowLights.Shown.NONE)));
    }

    /** Where some pieces' light shows, the bars of the others keep their halo, found by their places. */
    @Test
    void theBarsOfPiecesNotShownKeepTheirHalo() {
        assertEquals(List.of(1, 1), bars(FRAME.uncastHalos(piece -> piece == 0 ? 1 : 0)));
        assertEquals(List.of(0, 0, 2, 2), bars(FRAME.uncastHalos(piece -> piece == 1 ? 1 : 0)));
    }

    /** Where every piece's light shows, no bar keeps its halo. */
    @Test
    void noBarKeepsItsHaloWhereEveryPieceShows() {
        assertEquals(List.of(), bars(FRAME.uncastHalos(piece -> 1)));
    }

    /**
     * While a piece's light fades in or out, the halo round its bars fades the other way, as clear as the light shows,
     * in its own colour, and the halo of a piece whose light does not show at all stays whole.
     */
    @Test
    void aHaloFadesAsItsPiecesLightFades() {
        List<RunLights.Halo> fading = FRAME.uncastHalos(piece -> piece == 0 ? 0.75F : 0);
        assertEquals(List.of(0, 0, 1, 1, 2, 2), bars(fading));
        int quarter = Math.round(HALO_ALPHA * 0.25F);
        assertEquals(List.of(quarter, quarter, HALO_ALPHA, HALO_ALPHA, quarter, quarter),
            fading.stream().map(halo -> halo.argb() >>> 24).toList());
        assertEquals(List.of(HALO_RGB), fading.stream().map(halo -> halo.argb() & 0xFFFFFF).distinct().toList());
    }

    /**
     * Each piece's light runs from the light of its bars at one end to theirs at the other: red to the purple of the
     * join with the next piece, and on from that purple to blue, so the two meet in one light.
     */
    @Test
    void eachPiecesLightRunsFromOneEndsBarsToTheOthers() {
        int[] lights = {0xFF0000, 0xFF0000, 0x0000FF, 0x0000FF};
        RunLights.Frame frame = new RunLights.Frame(List.of(), List.of(), Glow.FULL, List.of(
            new RunStretches.Piece(Vec3.ZERO, Vec3.ZERO, List.of(Direction.DOWN), new int[] {0, 1}, new int[] {0},
                new int[] {1, 2}),
            new RunStretches.Piece(Vec3.ZERO, Vec3.ZERO, List.of(Direction.DOWN), new int[] {2, 3}, new int[] {1, 2},
                new int[] {3})), lights);
        List<RunLights.Shine> shines = frame.shines();
        assertEquals(List.of(0xFF0000, 0x800080), List.of(shines.get(0).fromRgb(), shines.get(0).toRgb()));
        assertEquals(List.of(0x800080, 0x0000FF), List.of(shines.get(1).fromRgb(), shines.get(1).toRgb()));
    }

    /** Each bar's quads of halo, bar by bar. */
    private static List<RunLights.Halo> halos(int barCount) {
        List<RunLights.Halo> halos = new ArrayList<>();
        for (int bar = 0; bar < barCount; bar++) {
            for (int quad = 0; quad < QUADS_A_BAR; quad++) {
                halos.add(new RunLights.Halo(new float[QUAD_NUMBERS], HALO_ALPHA << 24 | HALO_RGB, bar,
                    new float[] {1, 1, 0, 0}));
            }
        }
        return halos;
    }

    /** A piece over the bars at those places; where it lies does not matter here. */
    private static RunStretches.Piece piece(int... bars) {
        return new RunStretches.Piece(Vec3.ZERO, Vec3.ZERO, List.of(Direction.DOWN), bars);
    }

    /** The opacities the halos have, each once. */
    private static List<Integer> alphas(List<RunLights.Halo> halos) {
        return halos.stream().map(halo -> halo.argb() >>> 24).distinct().toList();
    }

    /** The bars the halos are round, by their places, in order. */
    private static List<Integer> bars(List<RunLights.Halo> halos) {
        return halos.stream().map(RunLights.Halo::bar).toList();
    }
}

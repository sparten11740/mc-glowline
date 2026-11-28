package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.Strip;
import dev.glowline.strip.rules.StripPath;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

/** A strip's halo lies on the face its bar lies on, either side of it, as long as it, reaching three pixels out. */
class HalosTest {
    private static final float PIXEL = 1 / 16f;
    private static final float DELTA = 0.0001f;

    /**
     * A floor strip's bar running north, past the strip's middle by a pixel as its outline is: halos on the floor
     * beside it, west and east, from the strip's middle to its north edge.
     */
    @Test
    void floorBarCastsHalosEitherSide() {
        AABB bar = new AABB(7 * PIXEL, 0, 0, 9 * PIXEL, PIXEL, 9 * PIXEL);
        List<float[]> halos = Halos.beside(bar, Direction.DOWN, Direction.NORTH);
        assertEquals(2, halos.size());
        float lift = 0.002f;
        assertArrayEquals(new float[] {7 * PIXEL, lift, 8 * PIXEL, 7 * PIXEL, lift, 0, 4 * PIXEL, lift, 0,
            4 * PIXEL, lift, 8 * PIXEL}, halos.get(0), DELTA);
        assertArrayEquals(new float[] {9 * PIXEL, lift, 0, 9 * PIXEL, lift, 8 * PIXEL, 12 * PIXEL, lift, 8 * PIXEL,
            12 * PIXEL, lift, 0}, halos.get(1), DELTA);
    }

    /** A ceiling strip's bar running east: its halo hangs just below the ceiling, from the middle to the east edge. */
    @Test
    void ceilingBarCastsItsHaloBelowTheCeiling() {
        AABB bar = new AABB(7 * PIXEL, 15 * PIXEL, 7 * PIXEL, 1, 1, 9 * PIXEL);
        float[] halo = Halos.beside(bar, Direction.UP, Direction.EAST).get(0);
        assertEquals(1 - 0.002f, halo[1], DELTA);
        assertEquals(0.5f, Math.min(halo[0], halo[3]), DELTA);
        assertEquals(1f, Math.max(halo[0], halo[3]), DELTA);
    }

    /**
     * Every quad of every bar's halo, on any face toward any edge, faces out of the face it lies on, so a player sees
     * its front, which the game lights fully from 1.21.11 where it lights a quad's back at 0.4; its first two corners,
     * which carry the colour, lie at the bar's side.
     */
    @Test
    void everyHaloFacesOutOfItsFace() {
        for (StripPath path : StripPath.ALL) {
            for (StripLights.Bar bar : StripLights.bars(Strip.plain(path))) {
                assertHalosFaceOut(path, bar);
            }
        }
    }

    /** Each of a bar's halo quads faces out of its face, its colour's corners at the bar's side. */
    private static void assertHalosFaceOut(StripPath path, StripLights.Bar bar) {
        for (float[] quad : Halos.beside(bar.box(), bar.face(), bar.edge())) {
            assertTrue(Halos.faces(quad, bar.face().getOpposite()), path + " " + bar.face() + ":" + bar.edge());
            Direction.Axis across = Halos.across(bar.face(), bar.edge());
            int at = across.ordinal();
            boolean sideFirst = quad[at] == quad[3 + at] && (quad[at] == (float) bar.box().min(across)
                || quad[at] == (float) bar.box().max(across));
            assertTrue(sideFirst, path + ": the colour's corners lie at the bar's side");
        }
    }
}

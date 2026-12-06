package dev.glowline.controller.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.client.VertexSink;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelPart;
import dev.glowline.controller.PanelStatus;
import dev.glowline.controller.rules.RedstoneSetting;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

/**
 * Every near panel's face written over a light renderer's light each frame (docs/plan.md 4.6, decision 15): exactly on
 * the face drawn beneath, its layers apart in depth as far out as a face is written, the nearest first, each whole or
 * not at all, none past the farthest a face is written at, and no more than the faces' share of the quads drawn over
 * the light, so a wall of panels leaves its farthest faces as drawn beneath.
 */
class FaceDrawingTest {
    /** How many corners a quad has. */
    private static final int CORNERS = 4;
    /** How near a corner of the copy must come to the face beneath's, in blocks. */
    private static final float CLOSE = 1e-6F;
    /** The fewest faces on their busiest page the faces' share must hold: a wall of three by three panels. */
    private static final int FEWEST_FACES = 9;
    /**
     * How far Luminel draws a quad nearer than it lies per block of its distance squared, in blocks: two steps of a
     * 24-bit depth under the game's projection, whose near plane is 0.05 blocks off, as Luminel's LitQuads promises.
     */
    private static final double PULL = Math.scalb(1.0, -23) / 0.05;
    /** One step of that depth per block of distance squared, in blocks, which its rounding may add. */
    private static final double STEP = PULL / 2;

    /** A sink taking quads up to a number of them, keeping each corner. */
    private static final class Capped implements VertexSink {
        private final int most;
        private final List<float[]> corners = new ArrayList<>();

        Capped(int most) {
            this.most = most;
        }

        @Override
        public void vertex(float x, float y, float z, int argb) {
            corners.add(new float[] {x, y, z});
        }

        @Override
        public boolean room(int more) {
            return quads() + more <= most;
        }

        int quads() {
            return corners.size() / CORNERS;
        }
    }

    @Test
    void theCopyLiesExactlyOnTheFaceBeneath() {
        Capped beneath = new Capped(Integer.MAX_VALUE);
        PanelArt.draw(new Shapes(beneath, new Matrix4f()), view(PanelControls.Page.COLOURS));
        Capped copy = new Capped(Integer.MAX_VALUE);
        face(0, PanelControls.Page.COLOURS).draw(copy);
        assertEquals(beneath.corners.size(), copy.corners.size());
        for (int at = 0; at < copy.corners.size(); at++) {
            float[] under = beneath.corners.get(at);
            float[] over = copy.corners.get(at);
            for (int axis = 0; axis < under.length; axis++) {
                assertEquals(under[axis], over[axis], CLOSE);
            }
        }
    }

    @Test
    void theCopysLayersStayApartInDepthAsFarOutAsAFaceIsWritten() {
        double farthest = FaceDrawing.FARTHEST + FaceDrawing.REACH;
        double nearer = (PULL + STEP) * farthest * farthest;
        assertTrue(nearer < PanelArt.LAYER, "a layer's copy drawn " + nearer
            + " blocks nearer at the farthest, past the " + PanelArt.LAYER + " to the layer over it");
    }

    @Test
    void theNearestFaceIsWrittenFirstAndEachWholeOrNotAtAll() {
        FaceDrawing.Face near = face(1, PanelControls.Page.COLOURS);
        Capped sink = new Capped(near.quads() * 2 - 1);
        new FaceDrawing.FrameFaces(List.of(face(10, PanelControls.Page.COLOURS), near)).draw(sink, new Matrix4f(),
            Vec3.ZERO);
        assertEquals(near.quads(), sink.quads());
        assertTrue(sink.corners.stream().allMatch(corner -> corner[1] < 5),
            "only the near face, a block up, not the one ten up");
    }

    @Test
    void noFacePastTheFarthestIsWritten() {
        Capped sink = new Capped(Integer.MAX_VALUE);
        new FaceDrawing.FrameFaces(List.of(face(FaceDrawing.FARTHEST + 1, PanelControls.Page.COLOURS)))
            .draw(sink, new Matrix4f(), Vec3.ZERO);
        assertEquals(0, sink.quads());
    }

    @Test
    void theFacesTakeNoMoreThanTheirShareSoTheFarthestAreLeftBeneath() {
        List<FaceDrawing.Face> wall = new ArrayList<>();
        int each = face(1, PanelControls.Page.LIGHT).quads();
        for (int at = 0; at <= FaceDrawing.MOST_QUADS / each; at++) {
            wall.add(face(1 + at * 0.1, PanelControls.Page.LIGHT));
        }
        Capped sink = new Capped(Integer.MAX_VALUE);
        new FaceDrawing.FrameFaces(wall).draw(sink, new Matrix4f(), Vec3.ZERO);
        assertEquals(FaceDrawing.MOST_QUADS / each * each, sink.quads());
    }

    @Test
    void theFacesShareHoldsAWallOfPanelsOnTheirBusiestPage() {
        int busiest = 0;
        for (PanelControls.Page page : PanelControls.Page.values()) {
            busiest = Math.max(busiest, face(0, page).quads());
        }
        assertTrue(busiest * FEWEST_FACES <= FaceDrawing.MOST_QUADS,
            "a face takes up to " + busiest + " quads, so the share holds " + FaceDrawing.MOST_QUADS / busiest);
    }

    /** What a panel lying flat, as placed, shows on a page, with every scene saved, as its busiest face. */
    private static PanelArt.View view(PanelControls.Page page) {
        return new PanelArt.View(page, PanelPart.SINGLE, LightSetting.PLACED, LightSetting.PLACED, -1, PanelStatus.LIT,
            0, false, 0, Collections.nCopies(RedstoneSetting.SCENES_KEPT, LightSetting.PLACED), false);
    }

    /** A panel's face a number of blocks up from the camera, showing a page. */
    private static FaceDrawing.Face face(double up, PanelControls.Page page) {
        return new FaceDrawing.Face(new Matrix4f().translation(0, (float) up, 0), view(page), null);
    }
}

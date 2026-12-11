package dev.glowline.controller.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.client.LitQuads;
import dev.glowline.client.OverLight;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.PanelBlockEntity;
import java.util.Comparator;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws the faces of panels near the camera over the light a light renderer lays on the picture as well (docs/plan.md
 * 4.6, decision 15). Luminel reads each surface's color off the picture, and takes a face no brighter than the game's
 * light could make it for a lit one, so a face's tiles, drawn at full brightness within the frame's pass, were relit by
 * the light of the runs round them: beside a red run the green, cream, gray and brown swatches showed dark green, pink,
 * purple and dark red, and only those with a full green or blue kept their colors (1 Dec 2026). Each panel's renderer
 * still draws its face within the frame's pass, as it always has, and hands it over as well, with the frame it draws
 * it in, which places it from the camera. While a light renderer draws over its light but keeps no full-bright mark,
 * which would leave the faces beneath as drawn ({@link OverLight#markedFullBright}), the faces nearer than {@link
 * #FARTHEST} are written into the quads it draws there ({@link OverLight#copyOnFaces}), exactly on the faces beneath,
 * so they show in their own colors. Luminel draws those quads back to front by their middles, which puts a face's
 * layers in any order, a tile under the glass it lies on as often as over it; lying exactly on the face beneath, whose
 * depth its renderer wrote, each layer's copy shows only where that layer is the face's topmost, as Luminel draws its
 * quads against that depth, a hair nearer than they lie. The nearest face is written first, each whole or not at all,
 * and no more once the faces have taken {@link #MOST_QUADS} or the frame has no room, so past the cap a wall of panels
 * leaves its farthest faces as they are drawn beneath, tinted, never gone nor drawn in part, and the halos, handed over
 * before the faces, keep their room.
 */
public final class FaceDrawing {
    /**
     * How far from the camera a face's middle may lie for the face to be written over the light, in blocks: as far as
     * the layers of its copy stay apart in depth, its far corner {@link #REACH} farther. Luminel draws a quad two steps
     * of a 24-bit depth nearer than it lies, 2^-23 d² / 0.05 blocks at d blocks off, as its LitQuads promises; with a
     * step more for the depth's rounding, a layer's copy stays behind the layer over it, {@link PanelArt#LAYER} out, to
     * 16.7 blocks. A face is about 34 pixels tall here at 1280×720.
     */
    static final double FARTHEST = 15;
    /** How far a face reaches from its middle, in blocks: to a wide panel's corner, a block across and half up. */
    static final double REACH = Math.hypot(1, 0.5);
    /**
     * The most quads every face together takes of those a light renderer draws over its light in a frame: half of
     * Luminel's 8,192, every mod's together; nine faces on the redstone page, their busiest at 424 quads each, eleven
     * on the light page and twenty-two on the colors page.
     */
    static final int MOST_QUADS = 4096;
    /** How many corners a quad has. */
    private static final int CORNERS = 4;
    /** Half a face's side, in its units. */
    private static final float HALF = 0.5F;
    /** The most panels whose faces wait to be drawn at once, should no frame come to drop them, as in a menu. */
    private static final int MOST_WAITING = 4096;

    /** The panels handed over in this frame and not drawn yet, each as last handed over, on the thread drawing. */
    private static final FrameHandOvers<PanelBlockEntity, Face> WAITING = new FrameHandOvers<>(MOST_WAITING);

    /**
     * A panel's face as its renderer drew it in a frame: the frame it was drawn in, which places it from the camera,
     * what it showed and what the right half of a wide panel showed.
     */
    record Face(Matrix4f frame, PanelArt.View view, @Nullable PanelArt.View second) {
        /** How far from the camera the frame places the face's middle, both halves' of a wide panel, in blocks. */
        double distance() {
            return frame.transformPosition(second == null ? HALF : 1, HALF, 0, new Vector3f()).length();
        }

        /** Writes its corners into a sink, exactly on the face its renderer drew. */
        void draw(VertexSink sink) {
            PanelArt.draw(new Shapes(sink, frame), view);
            if (second != null) {
                PanelArt.draw(new Shapes(sink, new Matrix4f(frame).translate(1, 0, 0)), second);
            }
        }

        /** How many quads it writes. */
        int quads() {
            Counted counted = new Counted();
            draw(counted);
            return counted.corners / CORNERS;
        }
    }

    /** A sink counting the corners written into it. */
    private static final class Counted implements VertexSink {
        private int corners;

        @Override
        public void vertex(float x, float y, float z, int argb) {
            corners++;
        }
    }

    /** A face and how far from the camera its middle lies, in blocks, worked out once a frame. */
    private record Placed(Face face, double distance) {
    }

    /** The faces of every panel handed over in a frame, each by the frame its renderer drew it in. */
    record FrameFaces(List<Face> faces) implements LitQuads {
        @Override
        public boolean isEmpty() {
            return faces.isEmpty();
        }

        /**
         * The faces nearer than {@link #FARTHEST}, the nearest first, each whole while the faces have taken no more
         * than {@link #MOST_QUADS} and the sink takes it; placed by the frames their renderers drew them in, as the
         * halos are, so the pose the level is drawn in adds nothing.
         */
        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            int left = MOST_QUADS;
            for (Face face : nearestFirst()) {
                int quads = face.quads();
                if (quads > left || !sink.room(quads)) {
                    return;
                }
                left -= quads;
                face.draw(sink);
            }
        }

        /** The faces nearer than {@link #FARTHEST}, the nearest first, whichever order the game drew the panels in. */
        private List<Face> nearestFirst() {
            return faces.stream().map(face -> new Placed(face, face.distance()))
                .filter(placed -> placed.distance() < FARTHEST).sorted(Comparator.comparingDouble(Placed::distance))
                .map(Placed::face).toList();
        }
    }

    private FaceDrawing() {
    }

    /**
     * Has the faces near the camera written over the light each frame a light renderer lays any, and whatever waits
     * from the frame before dropped as each frame begins. Started after the halos, so past the cap the faces give up
     * their room first, as a face left out is still drawn beneath.
     */
    public static void register(ClientPlatform platform) {
        platform.frameBeginning(WAITING::newFrame);
        OverLight.copyOnFaces(FaceDrawing::take);
    }

    /**
     * Hands over a panel's face as its renderer drew it in this frame, by the frame it drew it in, to be written over
     * the light later in the frame as well, while a light renderer draws over its light in this frame and keeps no
     * full-bright mark ({@link OverLight#copying}), else nothing; in place of however it was handed over before in the
     * frame.
     */
    static void handOver(PanelBlockEntity panel, Matrix4f frame, PanelArt.View view, @Nullable PanelArt.View second) {
        if (OverLight.copying()) {
            WAITING.handOver(panel, new Face(new Matrix4f(frame), view, second));
        }
    }

    /** The faces of the panels handed over this frame and not drawn yet, to write over the light now, none kept. */
    private static LitQuads take() {
        return new FrameFaces(WAITING.take());
    }
}

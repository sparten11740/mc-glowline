package dev.glowline.controller.client;

import dev.glowline.client.Boxes;
import dev.glowline.client.ClientPlatform;
import dev.glowline.client.LitDrawing;
import dev.glowline.client.LitQuads;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.PanelBlockEntity;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws the soft halos round runs (docs/plan.md 4.6, decision 12) each frame, by each version's {@link LitDrawing}:
 * each panel's renderer hands over its runs as it draws them, with the pose it draws the panel in, and their halos are
 * all drawn together, each as strongly as a light renderer did not show its piece's light in that frame. While a light
 * renderer lays its light on the picture (Luminel's, decision 15), they are drawn at the moment it names once it has
 * ({@link GlowLights.Sink#drawingOverLight}). Drawn with the panel, a halo was in the picture as the light was laid
 * over it, which took the halo for the colour of the floor beneath and lit it too; and faded by how strongly the light
 * was to show, asked before the frame's light was chosen, it lagged a frame behind the light coming back past
 * Luminel's cap. Either way, the floor at a strip's edge flared brighter than the halo or the light alone as the two
 * crossed. Where none lays any, they are drawn within the frame's pass as the panel's own were, before translucent
 * terrain, and look as they did: on 26.3, where that light is laid only once the whole level is drawn, drawn then they
 * would lie hidden under water and stained glass, which show them through. Each panel's halos are drawn once a frame,
 * as it was last handed over in that frame ({@link FrameHandOvers}): a shader pack's shadow pass, which calls the
 * panel's renderer before the main pass does, with the pose of the sun's or the moon's view, had them drawn twice,
 * once out of place; and what a renderer hands over once that moment has passed, in a screen or a preview, is dropped
 * as the next frame begins, never drawn a frame late from where the camera was. While a light renderer lays its light,
 * each panel's bars are drawn again here, over its light and exactly over the renderer's own: those were in the
 * picture as Luminel laid the run's own light over it, which lit them too, a sixteenth of a block from that light, so
 * a strip fading in or out took on most of the change in a tick as its light and its bar crossed (the play test
 * `fades`, 16 Nov 2026). The renderer's own are kept beneath, for where this copy lies hidden: under water and stained
 * glass on 26.3, where it is drawn once the whole level is.
 */
public final class HaloDrawing {
    /**
     * A panel's runs as drawn in a frame, how strongly a light renderer shows the light of each of their pieces, and
     * the pose the panel's renderer draws it in, which places them from the camera.
     */
    private record Drawn(Matrix4f pose, RunLights.Frame lights, GlowLights.Shown shown) {
        /** Its bars, where they are drawn again over a light renderer's light, then the halo round each bar. */
        void draw(VertexSink sink, boolean bars) {
            if (bars) {
                lights.lit().forEach(lit -> Boxes.draw(sink, pose, lit.box(), lit.argb()));
            }
            lights.uncastHalos(shown).forEach(halo -> Halos.draw(sink, pose, halo.quad(), halo.argb()));
        }
    }

    /**
     * The runs of every panel handed over in a frame, each panel's by the pose it was handed over with: their halos,
     * and their bars where they are drawn over a light renderer's light.
     */
    private record FrameRuns(List<Drawn> panels, boolean bars) implements LitQuads {
        @Override
        public boolean isEmpty() {
            return panels.isEmpty();
        }

        /** Each panel's runs by the pose its renderer drew the panel in, which places them from the camera. */
        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            panels.forEach(panel -> panel.draw(sink, bars));
        }
    }

    /** The most panels whose halos wait to be drawn at once, should no frame come to drop them, as in a menu. */
    private static final int MOST_WAITING = 4096;

    /** The panels handed over in this frame and not drawn yet, each as last handed over, on the thread drawing. */
    private static final FrameHandOvers<PanelBlockEntity, Drawn> WAITING = new FrameHandOvers<>(MOST_WAITING);
    /** No halos, for a moment that draws none. */
    private static final LitQuads NOTHING = new FrameRuns(List.of(), false);

    private HaloDrawing() {
    }

    /**
     * Has the halos drawn each frame, within the frame's pass where no light renderer lays any light, else over that
     * light with the bars again; and whatever waits from the frame before dropped as each frame begins.
     */
    public static void register(ClientPlatform platform) {
        platform.frameBeginning(WAITING::newFrame);
        platform.worldDrawingInPass(LitDrawing.drawing(HaloDrawing::takeInPass));
        GlowLights.drawingOverLight(LitDrawing.atOnce(HaloDrawing::takeOverLight));
    }

    /**
     * Hands over a panel's runs as drawn in this frame, by the pose its renderer draws the panel in, for their halos to
     * be drawn later in the frame, as strongly as the light of each of their pieces does not show then, and their bars
     * again over a light renderer's light while one lays any; in place of however it was handed over before in the
     * frame.
     */
    static void handOver(PanelBlockEntity panel, Matrix4f pose, RunLights.Frame lights, GlowLights.Shown shown) {
        if (!lights.halos().isEmpty()) {
            WAITING.handOver(panel, new Drawn(new Matrix4f(pose), lights, shown));
        }
    }

    /**
     * The halos of the panels handed over this frame, to draw within the frame's pass where no light renderer lays any
     * light, as the panel's own were; else none, as they wait for that light, to be drawn over it.
     */
    private static LitQuads takeInPass() {
        return GlowLights.drawsOverLight() ? NOTHING : new FrameRuns(WAITING.take(), false);
    }

    /**
     * The runs of the panels handed over this frame and not drawn yet, to draw now over a light renderer's light, none
     * kept: their halos and their bars.
     */
    private static LitQuads takeOverLight() {
        return new FrameRuns(WAITING.take(), true);
    }
}

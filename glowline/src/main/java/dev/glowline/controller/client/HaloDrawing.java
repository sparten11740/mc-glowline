package dev.glowline.controller.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.client.LitDrawing;
import dev.glowline.client.LitQuads;
import dev.glowline.client.VertexSink;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws the soft halos round runs (docs/plan.md 4.6, decision 12) each frame, by each version's {@link LitDrawing}:
 * each panel's renderer hands over its runs as it draws them, with the pose it draws the panel in, and their halos are
 * all drawn together, each as strongly as a light renderer did not show its piece's light in that frame. While a light
 * renderer draws any light (Luminel's, decision 15), they are drawn once that light is. Drawn with the panel, a halo
 * was in the picture as the light was laid over it, which took the halo for the colour of the floor beneath and lit it
 * too; and faded by how strongly the light was to show, asked before the frame's light was chosen, it lagged a frame
 * behind the light coming back past Luminel's cap. Either way, the floor at a strip's edge flared brighter than the
 * halo or the light alone as the two crossed. Where none draws, they are drawn within the frame's pass as the panel's
 * own were, before translucent terrain, and look as they did: on 26.3, where that light is drawn only once the whole
 * level is, drawn then they would lie hidden under water and stained glass, which show them through.
 */
public final class HaloDrawing {
    /**
     * A panel's runs as drawn in a frame, how strongly a light renderer shows the light of each of their pieces, and
     * the pose the panel's renderer draws it in, which places them from the camera.
     */
    private record Drawn(Matrix4f pose, RunLights.Frame lights, GlowLights.Shown shown) {
        /** The halo round each bar, as strongly as the light of its piece does not show, asked now. */
        List<RunLights.Halo> halos() {
            return lights.uncastHalos(shown);
        }
    }

    /** The halos of every panel handed over in a frame, each panel's by the pose it was handed over with. */
    private record FrameHalos(List<Drawn> panels) implements LitQuads {
        @Override
        public boolean isEmpty() {
            return panels.isEmpty();
        }

        /** Each panel's halos by the pose its renderer drew the panel in, which places them from the camera. */
        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            panels.forEach(panel -> panel.halos().forEach(halo -> Halos.draw(sink, panel.pose(), halo.quad(),
                halo.argb())));
        }
    }

    /**
     * The most panels whose halos wait to be drawn: they are drawn and forgotten each frame, and should the moment that
     * draws them not come, as when a panel is drawn somewhere other than the level, they are dropped, not kept.
     */
    private static final int MOST_WAITING = 4096;

    /** The panels handed over since their halos were last drawn, on the thread the game draws on. */
    private static final List<Drawn> WAITING = new ArrayList<>();
    /** No halos, for a moment that draws none. */
    private static final LitQuads NOTHING = new FrameHalos(List.of());

    private HaloDrawing() {
    }

    /**
     * Has the halos drawn each frame, within the frame's pass where no light renderer draws any light, else over that
     * light.
     */
    public static void register(ClientPlatform platform) {
        platform.worldDrawingInPass(LitDrawing.drawing(HaloDrawing::takeInPass));
        platform.worldDrawingOverLight(LitDrawing.overLight(HaloDrawing::take));
    }

    /**
     * Hands over a panel's runs as drawn in this frame, by the pose its renderer draws the panel in, for their halos to
     * be drawn later, as strongly as the light of each of their pieces does not show then.
     */
    static void handOver(Matrix4f pose, RunLights.Frame lights, GlowLights.Shown shown) {
        if (lights.halos().isEmpty()) {
            return;
        }
        if (WAITING.size() >= MOST_WAITING) {
            WAITING.clear();
        }
        WAITING.add(new Drawn(new Matrix4f(pose), lights, shown));
    }

    /**
     * The halos of the panels handed over this frame, to draw within the frame's pass where no light renderer draws any
     * light, as the panel's own were; else none, as they wait for that light, to be drawn over it.
     */
    private static LitQuads takeInPass() {
        return GlowLights.casting() ? NOTHING : take();
    }

    /** The halos of the panels handed over this frame and not drawn yet, to draw now, none kept for the next. */
    private static LitQuads take() {
        FrameHalos frame = new FrameHalos(List.copyOf(WAITING));
        WAITING.clear();
        return frame;
    }
}

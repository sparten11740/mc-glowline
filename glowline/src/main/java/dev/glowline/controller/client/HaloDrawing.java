package dev.glowline.controller.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.client.LitDrawing;
import dev.glowline.client.LitQuads;
import dev.glowline.client.OverLight;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.PanelBlockEntity;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws the soft halos round runs (docs/plan.md 4.6, decision 12) each frame: each panel's renderer hands over its runs
 * as it draws them, with the pose it draws the panel in, which places them from the camera, and their halos are all
 * written together as the corners of quads ({@link Halos}), each as strongly as a light renderer did not show its
 * piece's light in that frame. While a light renderer lays its light on the picture (Luminel's, decision 15), they are
 * written into the quads it draws over that light once it has laid it ({@link OverLight}).
 * Drawn with the panel, a halo was in the picture as the light was laid over it, which took the halo for the colour of
 * the floor beneath and lit it too; and faded by how strongly the light was to show, asked before the frame's light
 * was chosen, it lagged a frame behind the light coming back past Luminel's cap. Either way, the floor at a strip's
 * edge flared brighter than the halo or the light alone as the two crossed. Where none lays any, they are drawn within
 * the frame's pass by each version's {@link LitDrawing}, as the panel's own were, before translucent terrain, and look
 * as they did: on 26.3, where that light is laid only once the whole level is drawn, drawn then they would lie hidden
 * under water and stained glass, which show them through. Each panel's halos are drawn once a frame, as it was last
 * handed over in that frame ({@link FrameHandOvers}): a shader pack's shadow pass, which calls the panel's renderer
 * before the main pass does, with the pose of the sun's or the moon's view, had them drawn twice, once out of place;
 * and what a renderer hands over once that moment has passed, in a screen or a preview, is dropped as the next frame
 * begins, never drawn a frame late from where the camera was.
 */
public final class HaloDrawing {
    /**
     * A panel's runs as drawn in a frame, how strongly a light renderer shows the light of each of their pieces, and
     * the pose the panel's renderer draws it in, which places them from the camera.
     */
    record Drawn(Matrix4f pose, RunLights.Frame lights, GlowLights.Shown shown) {
        /** The halo round each bar, as strongly as the light of its piece does not show, asked now. */
        List<RunLights.Halo> halos() {
            return lights.uncastHalos(shown);
        }

        /** How far from the camera the pose places the panel, squared, in blocks. */
        double distanceSquared() {
            return pose.getTranslation(new Vector3f()).lengthSquared();
        }

        /**
         * Writes the corners of its halos into a sink, from the camera, as the renderer's pose puts them, while the
         * sink takes more; whether it still does.
         */
        boolean write(VertexSink sink) {
            for (RunLights.Halo halo : halos()) {
                if (!sink.room(1)) {
                    return false;
                }
                Halos.draw(sink, pose, halo.quad(), halo.argb(), halo.shares());
            }
            return true;
        }
    }

    /**
     * The halos of every panel handed over in a frame, each panel's by the pose it was handed over with, and of the
     * runs nothing lights near the player, placed from the camera as the frame draws them ({@link LooseRuns}).
     */
    record FrameHalos(List<Drawn> panels, List<LooseRuns.Run> loose) implements LitQuads {
        @Override
        public boolean isEmpty() {
            return panels.isEmpty() && loose.stream().allMatch(run -> run.frame().halos().isEmpty());
        }

        /**
         * Each panel's halos by the pose its renderer drew the panel in, which places them from the camera: the nearest
         * panel's first, while the sink takes more, so past the most quads a light renderer draws over its light in a
         * frame, every mod's together, it is the farthest panels' halos that are left out, whichever order the game
         * drew the panels in, which changes as the camera turns.
         */
        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            for (Drawn drawn : nearestFirst(pose, camera)) {
                if (!drawn.write(sink)) {
                    return;
                }
            }
        }

        /** The panels and the runs nothing lights, placed by the pose the level is drawn in, the nearest first. */
        private List<Drawn> nearestFirst(Matrix4f pose, Vec3 camera) {
            return Stream.concat(panels.stream(), loose.stream().map(run -> run.drawn(pose, camera)))
                .sorted(Comparator.comparingDouble(Drawn::distanceSquared)).toList();
        }
    }

    /** The most panels whose halos wait to be drawn at once, should no frame come to drop them, as in a menu. */
    private static final int MOST_WAITING = 4096;

    /** The panels handed over in this frame and not drawn yet, each as last handed over, on the thread drawing. */
    private static final FrameHandOvers<PanelBlockEntity, Drawn> WAITING = new FrameHandOvers<>(MOST_WAITING);

    private HaloDrawing() {
    }

    /**
     * Has the halos drawn each frame, within the frame's pass where no light renderer lays any light, else written into
     * what it draws over that light; and whatever waits from the frame before dropped as each frame begins.
     */
    public static void register(ClientPlatform platform) {
        platform.frameBeginning(WAITING::newFrame);
        OverLight.onFaces(platform, HaloDrawing::take);
    }

    /**
     * Hands over a panel's runs as drawn in this frame, by the pose its renderer draws the panel in, for their halos to
     * be drawn later in the frame, as strongly as the light of each of their pieces does not show then; in place of
     * however it was handed over before in the frame.
     */
    static void handOver(PanelBlockEntity panel, Matrix4f pose, RunLights.Frame lights, GlowLights.Shown shown) {
        if (!lights.halos().isEmpty()) {
            WAITING.handOver(panel, new Drawn(new Matrix4f(pose), lights, shown));
        }
    }

    /**
     * The halos of the panels handed over this frame and not drawn yet, to draw now, none kept: within the frame's pass
     * where no light renderer lays any light, as the panel's own were, else over that light.
     */
    private static LitQuads take() {
        return new FrameHalos(WAITING.take(), LooseRuns.near());
    }
}

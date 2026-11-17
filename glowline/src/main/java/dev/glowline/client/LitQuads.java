package dev.glowline.client;

import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Light drawn into the level in a frame, as flat quads at full brightness, each corner in a colour of its own: the
 * laying ghost's and the chevrons' boxes ({@link Boxes}), and the halos round runs. What each version's
 * {@code LitDrawing} draws, laid out the same on every version and written into that version's way of writing vertices,
 * or what is written over a light renderer's light ({@link OverLight}).
 */
public interface LitQuads {
    /** Whether there is nothing to draw, so nothing is asked of the game. */
    boolean isEmpty();

    /**
     * Writes the quads' corners into a sink, by the pose the level is drawn in, with where the camera is in the level,
     * in blocks, for what is laid out in the level to be drawn from the camera, as precision on screen needs.
     */
    void draw(VertexSink sink, Matrix4f pose, Vec3 camera);

    /**
     * Writes the quads' corners into the quads a light renderer draws over its light, each in blocks from the camera,
     * with where the camera is in the level: as they are drawn within the frame, by a pose holding no turn of the view,
     * unless what they make looks otherwise where both sides of a quad are drawn alike, as there.
     */
    default void drawOverLight(VertexSink sink, Vec3 camera) {
        draw(sink, new Matrix4f(), camera);
    }
}

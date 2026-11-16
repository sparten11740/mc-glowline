package dev.glowline.client;

import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Boxes drawn in one colour at full brightness, the same on every Minecraft version: each of a box's six faces as a
 * quad, its corners counterclockwise as seen from outside, moved to where they are drawn by a pose, into a version's
 * way of writing vertices (see {@link VertexSink}).
 */
public final class Boxes {
    /**
     * A box of light to draw in the level: where it is, in blocks, and its colour, as alpha, red, green and blue, as
     * the laying ghost and the chevrons are drawn (each version's {@code LitDrawing}).
     */
    public record Lit(AABB box, int argb) {
    }

    /** Boxes of light in the level, drawn as quads, each from the camera. */
    private record InLevel(List<Lit> boxes) implements LitQuads {
        @Override
        public boolean isEmpty() {
            return boxes.isEmpty();
        }

        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            boxes.forEach(lit -> Boxes.draw(sink, pose, lit.box().move(-camera.x, -camera.y, -camera.z), lit.argb()));
        }
    }

    private Boxes() {
    }

    /** Boxes of light to draw in the level, as what each version's {@code LitDrawing} draws. */
    public static LitQuads inLevel(List<Lit> boxes) {
        return new InLevel(boxes);
    }

    /** Draws a box, in blocks from the pose's origin, in a colour. */
    public static void draw(VertexSink sink, Matrix4f pose, AABB box, int argb) {
        float x0 = (float) box.minX;
        float y0 = (float) box.minY;
        float z0 = (float) box.minZ;
        float x1 = (float) box.maxX;
        float y1 = (float) box.maxY;
        float z1 = (float) box.maxZ;
        Vector3f at = new Vector3f();
        float[][] faces = {
            {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1},
            {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
            {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0},
            {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
            {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
            {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1},
        };
        for (float[] face : faces) {
            for (int corner = 0; corner < 12; corner += 3) {
                pose.transformPosition(face[corner], face[corner + 1], face[corner + 2], at);
                sink.vertex(at.x, at.y, at.z, argb);
            }
        }
    }
}

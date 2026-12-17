package dev.glowline.client;

import java.util.Comparator;
import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Boxes drawn in one color at full brightness, the same on every Minecraft version: each of a box's six faces as a
 * quad, its corners counterclockwise as seen from outside, moved to where they are drawn by a pose, into a version's
 * way of writing vertices (see {@link VertexSink}).
 */
public final class Boxes {
    /** How many numbers place a face's four corners, three each. */
    private static final int FACE_NUMBERS = 12;

    /**
     * A box of light to draw in the level: where it is, in blocks, and its color, as alpha, red, green and blue, as
     * the laying ghost is drawn (each version's {@code LitDrawing}, or over a light renderer's light,
     * {@link OverLight}).
     */
    public record Lit(AABB box, int argb) {
        /** Where the box is from the camera, in blocks. */
        AABB fromCamera(Vec3 camera) {
            return box.move(-camera.x, -camera.y, -camera.z);
        }
    }

    /** Boxes of light in the level, drawn as quads, each from the camera. */
    private record InLevel(List<Lit> boxes) implements LitQuads {
        @Override
        public boolean isEmpty() {
            return boxes.isEmpty();
        }

        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            boxes.forEach(lit -> Boxes.draw(sink, pose, lit.fromCamera(camera), lit.argb()));
        }

        /**
         * Each box's faces turned to the camera only, as both sides of a quad are drawn alike over a light renderer's
         * light ({@link #drawFacingCamera}); the nearest box first, while the sink takes all those faces, so past the
         * most quads the renderer draws in a frame it is the farthest boxes that are left out, each whole, never a box
         * with a face missing.
         */
        @Override
        public void drawOverLight(VertexSink sink, Matrix4f pose, Vec3 camera) {
            for (Lit lit : nearestFirst(camera)) {
                AABB box = lit.fromCamera(camera);
                if (!sink.room(facesTurnedToCamera(box))) {
                    return;
                }
                drawFacingCamera(sink, pose, box, lit.argb());
            }
        }

        /** The boxes, the nearest the camera first. */
        private List<Lit> nearestFirst(Vec3 camera) {
            return boxes.stream().sorted(Comparator.comparingDouble(lit -> lit.box().getCenter().distanceToSqr(camera)))
                .toList();
        }
    }

    private Boxes() {
    }

    /** Boxes of light to draw in the level, as what each version's {@code LitDrawing} draws. */
    public static LitQuads inLevel(List<Lit> boxes) {
        return new InLevel(boxes);
    }

    /** Draws a box, in blocks from the pose's origin, in a color: every face of it. */
    public static void draw(VertexSink sink, Matrix4f pose, AABB box, int argb) {
        Vector3f at = new Vector3f();
        for (float[] face : faces(box)) {
            writeFace(sink, pose, face, argb, at);
        }
    }

    /**
     * Draws the faces of a box turned to the camera, the box in blocks from the camera as the level lies, by the pose
     * the level is drawn in, in a color: a face is turned to the camera where the camera, at the origin, lies on its
     * outer side. Where both sides of a quad are drawn alike, as over a light renderer's light, a translucent box drawn
     * whole shows its far faces through its near ones as strongly as them, denser than the game draws it from 1.21.11,
     * which dims a face turned away to the ambient share of an entity's light (before 1.21.11 it draws it whole).
     */
    public static void drawFacingCamera(VertexSink sink, Matrix4f pose, AABB box, int argb) {
        float[][] faces = faces(box);
        boolean[] turned = turnedToCamera(box);
        Vector3f at = new Vector3f();
        for (int face = 0; face < faces.length; face++) {
            if (turned[face]) {
                writeFace(sink, pose, faces[face], argb, at);
            }
        }
    }

    /** How many faces of a box, in blocks from the camera, are turned to the camera: the quads it is drawn in. */
    private static int facesTurnedToCamera(AABB box) {
        int turned = 0;
        for (boolean face : turnedToCamera(box)) {
            turned += face ? 1 : 0;
        }
        return turned;
    }

    /**
     * Which of a box's faces, as {@link #faces} gives them, are turned to the camera at the origin: those whose outer
     * side it lies on.
     */
    private static boolean[] turnedToCamera(AABB box) {
        return new boolean[] {box.minY > 0, box.maxY < 0, box.minZ > 0, box.maxZ < 0, box.minX > 0, box.maxX < 0};
    }

    /** A box's six faces, each as its four corners' x, y and z, counterclockwise seen from outside it. */
    private static float[][] faces(AABB box) {
        float x0 = (float) box.minX;
        float y0 = (float) box.minY;
        float z0 = (float) box.minZ;
        float x1 = (float) box.maxX;
        float y1 = (float) box.maxY;
        float z1 = (float) box.maxZ;
        return new float[][] {
            {x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1},
            {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0},
            {x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0},
            {x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1},
            {x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0},
            {x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1},
        };
    }

    /** Writes a face's four corners, where a pose puts them, in a color, each worked out in a vector kept for that. */
    private static void writeFace(VertexSink sink, Matrix4f pose, float[] face, int argb, Vector3f at) {
        for (int corner = 0; corner < FACE_NUMBERS; corner += 3) {
            pose.transformPosition(face[corner], face[corner + 1], face[corner + 2], at);
            sink.vertex(at.x, at.y, at.z, argb);
        }
    }
}

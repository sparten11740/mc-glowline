package dev.glowline.client;

/**
 * Glowline's own glows drawn a hair nearer the camera than they lie, where no light renderer draws them: each corner
 * moved toward the camera along its own line of sight, so it stays where it was on the screen and only wins the depth
 * test against the face it lies on. A halo lies 0.002 blocks off its face ({@code Halos}), which the depth
 * keeps apart only near by: the depth tells two surfaces apart by steps that grow with the square of their distance,
 * some 0.004 blocks at 60 blocks on a 24-bit depth, so seen at a slant from further off a halo fought its face in
 * stripes. The pull is two such steps at a corner's distance, up to a 32nd of a block, reached at about 115 blocks:
 * past that, four steps no longer fit in a 16th, so no pull both wins a tie with a face and stays under a cover that
 * thin, and the 32nd favours the glow over a carpet seen square-on far off. These are the numbers Luminel pulls the
 * quads it draws for Glowline by ({@code LitQuads} in its API), so a glow looks alike with Luminel and without it.
 */
public final class DrawnNearer {
    /** The near plane of the game's projection, in blocks, the same on every version Glowline runs on. */
    static final double NEAR_PLANE = 0.05;
    /**
     * How far a corner is pulled per block of its distance squared, in blocks: two steps of a 24-bit depth, which steps
     * every 2^-24 d² / NEAR_PLANE blocks at a distance d.
     */
    static final double PULL_PER_DISTANCE_SQUARED = Math.scalb(1.0, -23) / NEAR_PLANE;
    /** The most a corner is pulled, in blocks: a 32nd, so a glow under a 16th of a block stays hidden there. */
    static final double MOST_PULL = 1.0 / 32;

    private DrawnNearer() {
    }

    /**
     * A sink writing each corner it is given into another, pulled toward the camera: corners in blocks from the camera,
     * turned with the view or not, as the level's pose places them.
     */
    public static VertexSink into(VertexSink sink) {
        return new VertexSink() {
            @Override
            public void vertex(float x, float y, float z, int argb) {
                float kept = (float) kept(x, y, z);
                sink.vertex(x * kept, y * kept, z * kept, argb);
            }

            @Override
            public boolean room(int quads) {
                return sink.room(quads);
            }
        };
    }

    /** How far a corner at that distance from the camera is pulled toward it, in blocks. */
    static double pull(double distance) {
        return Math.min(PULL_PER_DISTANCE_SQUARED * distance * distance, MOST_PULL);
    }

    /** The share of its distance from the camera a corner keeps once pulled; all of it at the camera itself. */
    static double kept(double x, double y, double z) {
        double distance = Math.sqrt(x * x + y * y + z * z);
        return distance > 0 ? 1.0 - pull(distance) / distance : 1.0;
    }
}

package dev.glowline.client;

/**
 * The clock what moves on a client is drawn by, in ticks: smooth and steady, every run on screen keeping time with it,
 * never the level's own time, which the server corrects about once a second, so anything drawn by it would snap back.
 */
public final class DrawingClock {
    /** How long a tick is, in nanoseconds. */
    private static final double TICK_NANOS = 50_000_000;

    private DrawingClock() {
    }

    /** The time now, in ticks, from some moment past. */
    public static double ticks() {
        return System.nanoTime() / TICK_NANOS;
    }
}

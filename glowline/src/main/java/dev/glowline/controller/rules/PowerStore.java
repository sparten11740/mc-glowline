package dev.glowline.controller.rules;

import dev.glowline.strip.rules.Glow;

/**
 * A controller's energy store, while its server has controllers take power (docs/plan.md 8, Energy): how much energy
 * it holds, and whether it is powered, its runs lighting as set, or unpowered, its runs dark. Once a second it pays for
 * the strips it lights; when it cannot, it is unpowered and pays nothing, until it holds two seconds' cost, so it
 * stays lit for two seconds at least each time it lights again, whatever trickles in and whatever turns its runs dark
 * and back. Pure arithmetic, the same on every loader; amounts are in the loader's energy API's own units.
 *
 * @param stored  the energy it holds, never less than none
 * @param powered whether it lit its runs when it last paid, or could pay
 */
public record PowerStore(long stored, boolean powered) {
    /** A store as a controller is placed, or loaded where saved without one: empty, and powered until it pays. */
    public static final PowerStore EMPTY = new PowerStore(0, true);
    /** How many seconds' cost an unpowered store must hold before its runs light again. */
    public static final int RESUME_SECONDS = 2;
    /**
     * How many seconds of a full run's light a store holds: a minute, so a generator that pauses, a dynamo between
     * fuels or a solar panel at dusk, leaves the lights on a while, yet a panel is never a battery.
     */
    public static final int STORE_SECONDS = 60;
    /** The strips of a full run, as many as a server lights in one run by default (docs/plan.md 4.1). */
    public static final int FULL_RUN = 256;

    /** How much a store holds where each strip costs so much a second: a minute of a full run's light. */
    public static long capacity(int perStrip) {
        return (long) STORE_SECONDS * FULL_RUN * perStrip;
    }

    /**
     * What lighting so many strips costs a second, at so much a strip, whatever they glow but dark: what their run
     * pays while it glows, and what it must be able to pay to light again while it is dark.
     */
    public static long cost(int strips, int perStrip) {
        return (long) strips * perStrip;
    }

    /** How much of the energy offered fits in it, as big as it is: never more than offered, never less than none. */
    public long fits(long offered, long capacity) {
        return Math.max(0, Math.min(offered, capacity - stored));
    }

    /** It holding so much energy, powered or not as it was. */
    public PowerStore holding(long energy) {
        return new PowerStore(Math.max(0, energy), powered);
    }

    /**
     * It once a second is due, for runs costing so much a second while they glow, glowing so now. Glowing, they are
     * paid for, and it is powered, where it holds the cost, or two seconds' cost while it is unpowered. Dark, they cost
     * nothing, and it is powered only while it holds two seconds' cost, so it says truly whether they could light, and
     * a lever or a touch that lights them never has them go dark again within two seconds. Else it is unpowered,
     * holding what it held.
     */
    public PowerStore paid(long cost, Glow glow) {
        boolean glowing = glow != Glow.DARK;
        long needed = powered && glowing ? cost : RESUME_SECONDS * cost;
        if (stored < needed) {
            return new PowerStore(stored, false);
        }
        return new PowerStore(glowing ? stored - cost : stored, true);
    }
}

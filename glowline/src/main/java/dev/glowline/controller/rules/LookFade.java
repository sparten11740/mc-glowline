package dev.glowline.controller.rules;

/**
 * How what a client draws of a controller's runs goes from one look to the next (docs/plan.md 4.5), whatever changed
 * it: a touch, redstone, a computer, power or the alarm. Never in a single frame, but fading from the look shown to the
 * one asked over a few ticks of the drawing clock; and never starting a fade within half a second of the last one
 * began, the look asked once that time is past winning, so a redstone clock or a signal jumping about changes the run
 * at most twice a second, brightening and dimming it at most once, and with a moving mode's own rise and fall still no
 * more than twice. As each fade is done before the next may begin, it starts from the look the last one ended on, never
 * from halfway between two. Pure and immutable, the same on every client, like the modes, whose own movement goes on
 * within each look as it fades.
 *
 * @param from      the look faded from
 * @param to        the look faded to, shown whole once the fade is done
 * @param startedAt when the fade began, by the drawing clock, in ticks; never, for a look shown from the first
 * @param <T>       a look, told apart from another by its equality
 */
public record LookFade<T>(T from, T to, double startedAt) {
    /**
     * How long a fade takes, in ticks: more than the 3 ticks every rise and fall must take at least, so no frame's
     * timing makes one shorter.
     */
    public static final double FADE_TICKS = 4;
    /**
     * The least time from one fade beginning to the next, in ticks: no less than a fade, so each is done before the
     * next begins; and half a second, so a change and back take a second, leaving room in the two brightness cycles a
     * second allows for a moving mode's own, though a controller tells its clients of redstone four times a second.
     */
    public static final double GAP_TICKS = 10;

    /** A look shown whole from the first, as when a client first sees a controller, rather than faded in. */
    public static <T> LookFade<T> showing(T look) {
        return new LookFade<>(look, look, Double.NEGATIVE_INFINITY);
    }

    /**
     * The fade once a look is asked at so many ticks: a new fade to it, from the look this one fades to, where it
     * differs and this one began long enough ago; else this one, a look asked too soon waiting its turn, to be asked
     * again, so the latest asked by then is the one faded to.
     */
    public LookFade<T> asked(T look, double ticks) {
        return look.equals(to) || ticks - startedAt < GAP_TICKS ? this : new LookFade<>(to, look, ticks);
    }

    /** How far it has faded at so many ticks, from 0 (the look faded from shown whole) to 1 (the look faded to). */
    public double share(double ticks) {
        return Math.max(0, Math.min(1, (ticks - startedAt) / FADE_TICKS));
    }

    /** How long ago it began, at so many ticks, in ticks: without end for a look shown from the first. */
    public double since(double ticks) {
        return ticks - startedAt;
    }
}

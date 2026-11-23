package dev.glowline.controller.rules;

import dev.glowline.strip.rules.Glow;
import java.util.function.ToIntFunction;

/**
 * How a controller lights its runs at any moment (docs/plan.md 4.3 to 4.5), as a client draws it over the strips,
 * round them as halos and in the light they cast: each strip in the run's colour or its own, moving as the mode moves
 * it, as bright as the glow looks or a dimmer's signal says, dimmed past a gauge's reach, its strips painted no
 * dimmer while lit than the lowest glow a panel sets looks; or, while the alarm sees a monster, the alarm's light. A
 * pure function of the time and a strip's place along its run, like the modes. A change to any of it is drawn fading
 * in over the look before ({@link LookFade}), each look moving as its mode does meanwhile.
 *
 * @param colour  the colour every strip shows, as red, green and blue, or {@link #OWN_COLOURS}
 * @param mode    how the run moves
 * @param partner the colour a two-colour mode takes turns with, as red, green and blue
 * @param glow    how brightly its strips glow, which sets how far the light it casts reaches
 * @param looks   how bright its light is, round its strips and cast, as a share of its colour at full; its strips are
 *                painted as bright, or as {@link #painted} has it where that is brighter
 * @param gauge   how much of the run a gauge lights, 0 to 1, or {@link #NO_GAUGE}
 * @param calm    whether calm lights hold, so the mode and the alarm move in their calm forms
 * @param alarmed whether the alarm sees a monster, so the run shows the alarm's light
 */
public record RunLook(int colour, Mode mode, int partner, Glow glow, double looks, double gauge, boolean calm,
    boolean alarmed) {
    /** The colour of a run showing each strip in its own colour. */
    public static final int OWN_COLOURS = -1;
    /** The gauge of a run no gauge dims: all of it lit. */
    public static final double NO_GAUGE = Double.POSITIVE_INFINITY;

    /**
     * A strip's light at a moment, as red, green and blue: so many ticks along its controller's clock, so many joints
     * along a run of so many, the strip's own colour being so.
     */
    public int light(double time, int step, int length, int own) {
        return at(time, step, length, own, looks);
    }

    /** A strip's colour as it is painted at a moment: its light, but as bright as {@link #painted} says. */
    public int paint(double time, int step, int length, int own) {
        return at(time, step, length, own, painted());
    }

    /**
     * How bright its strips are painted, as a share of their colour at full: as bright as its light, but while lit no
     * dimmer than the lowest glow a panel sets looks, so a run a weak redstone signal dims still looks lit, its light
     * alone dimming further (Jan, 23 Nov 2026); and dark, no dimmer than a dark strip looks.
     */
    public double painted() {
        return Math.max(looks, glow == Glow.DARK ? Glow.DARK.looks() : Glow.LOW.looks());
    }

    /** A strip's colour at a moment, as bright as a share of its colour at full, or the alarm's light. */
    private int at(double time, int step, int length, int own, double share) {
        if (alarmed) {
            return Alarm.light(time, calm);
        }
        int rgb = colour == OWN_COLOURS ? own : colour;
        double gauged = step < gauge * (length + 1) ? 1 : Mode.FLOOR;
        return Mode.scaled(mode.light(time, step, length, rgb, partner, calm), share * gauged);
    }

    /**
     * Whether it lights a run strip by strip, so the light it casts comes from short pieces of the run and what moves
     * along the run moves in its light too: where its mode does, a gauge lights part of it, or its strips' own colours
     * differ and it shows them.
     */
    public boolean stripByStrip(boolean ownColoursDiffer) {
        return mode.stripByStrip() || gauge != NO_GAUGE || colour == OWN_COLOURS && ownColoursDiffer;
    }

    /**
     * A strip's light at a moment of a fade from one look to the next, so far through it, from 0 (the first look's
     * light whole) to 1 (the second's), each look moving as its own mode does meanwhile.
     */
    public static int light(LookFade<RunLook> fade, double share, double time, int step, int length, int own) {
        return faded(fade, share, look -> look.light(time, step, length, own));
    }

    /** A strip's colour as it is painted at a moment of a fade from one look to the next, as {@link #light} has it. */
    public static int paint(LookFade<RunLook> fade, double share, double time, int step, int length, int own) {
        return faded(fade, share, look -> look.paint(time, step, length, own));
    }

    /** What each look of a fade shows at a moment, mixed so far through it from the first look's to the second's. */
    private static int faded(LookFade<RunLook> fade, double share, ToIntFunction<RunLook> shows) {
        int to = shows.applyAsInt(fade.to());
        return share >= 1 ? to : Mode.mixed(shows.applyAsInt(fade.from()), to, share);
    }

    /**
     * How brightly a run glows while a fade from one look to the next is so far through: the brighter of the two until
     * it is done, so the light it casts goes on reaching as far while it fades out.
     */
    public static Glow glow(LookFade<RunLook> fade, double share) {
        Glow from = fade.from().glow();
        Glow to = fade.to().glow();
        return share < 1 && from.compareTo(to) > 0 ? from : to;
    }
}

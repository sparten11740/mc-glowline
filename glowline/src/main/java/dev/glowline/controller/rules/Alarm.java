package dev.glowline.controller.rules;

/**
 * The alarm's light (docs/plan.md 6), a pure function of time like the modes, keeping the flashing limits of plan 4.5:
 * orange-red, which red-weak eyes see better than red, pulsing smoothly over 30 ticks between 45% and full, never
 * dropping lower; in its calm form, steady at full, the bell and the lamp's picture saying it alone.
 */
public final class Alarm {
    /** The alarm's colour, as red, green and blue: orange-red. */
    public static final int COLOUR = 0xFF4422;
    /** How long a pulse takes, in ticks, and the least it dims to, as a share of full. */
    private static final double PULSE_TICKS = 30;
    private static final double LEAST = 0.45;

    private Alarm() {
    }

    /** The alarm's light at so many ticks, as red, green and blue; steady in its calm form. */
    public static int light(double tick, boolean calm) {
        if (calm) {
            return COLOUR;
        }
        double wave = 0.5 + 0.5 * Math.cos(2 * Math.PI * tick / PULSE_TICKS);
        return Mode.scaled(COLOUR, LEAST + (1 - LEAST) * wave);
    }
}

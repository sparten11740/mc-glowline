package dev.glowline.controller.rules;

/**
 * How a controller's runs move (docs/plan.md 4.4), each mode a pure function of the time and of a strip's place along
 * its run, the same on every client, so it is drawn alike everywhere and tested without a game. Every mode keeps the
 * flashing limits of plan 4.5: a brightness cycle takes at least 10 ticks, every rise and fall at least 3, a change of
 * colour fades over at least 3 ticks and comes at most once a second, and the moving modes never drop below 35% of
 * their peak. A strip's light is red, green and blue (0xRRGGBB), from the run's colour and its partner, the colour a
 * two-colour mode takes turns with; the controller's glow dims it further.
 */
public enum Mode {
    /** Steady, in the run's colour. */
    STILL(false) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            return colour;
        }
    },
    /** The whole run brightening and dimming together, slowly, as breathing. */
    BREATHE(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            return scaled(colour, between(FLOOR, 1, wave(tick / BREATHE_TICKS)));
        }
    },
    /** Soft-tailed comets running along the run from the strip the controller touches. */
    CHASE(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double place = floorMod(tick * CHASE_SPEED - step, CHASE_SPACING);
            double comet = place < CHASE_HEAD ? place / CHASE_HEAD
                : Math.max(0, 1 - (place - CHASE_HEAD) / CHASE_TAIL);
            return scaled(colour, between(FLOOR, 1, comet));
        }
    },
    /** The colours of the rainbow flowing along the run. */
    RAINBOW(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            return mixed(hue(floorMod(step / RAINBOW_SPREAD + tick / RAINBOW_TICKS, 1)), 0xFFFFFF, RAINBOW_WHITE);
        }
    },
    /** Twinkles here and there along a run lit softly: each strip at most once a while, few at once. */
    SPARKLE(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            int slot = Math.floorMod(scatter(step), SPARKLE_SLOTS);
            double into = floorMod(tick - slot * SPARKLE_WINDOW, SPARKLE_SLOTS * SPARKLE_WINDOW);
            return scaled(colour, between(SPARKLE_FLOOR, 1, envelope(into, SPARKLE_RISE, SPARKLE_FALL)));
        }
    },
    /** Pulses on a beat, the run's colour and its partner taking turns every two beats. */
    CLUB(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double beat = floorMod(tick, CLUB_BEAT);
            double pair = floorMod(tick, 2 * CLUB_BEAT);
            boolean partnersTurn = floorMod(tick, 4 * CLUB_BEAT) >= 2 * CLUB_BEAT;
            int shown = partnersTurn ? partner : colour;
            int other = partnersTurn ? colour : partner;
            int now = pair < CLUB_FADE ? mixed(other, shown, pair / CLUB_FADE) : shown;
            return scaled(now, between(FLOOR, 1, envelope(beat, CLUB_RISE, CLUB_BEAT - CLUB_RISE)));
        }
    },
    /** A candle's flicker, each strip its own, never dark. */
    FLICKER(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double at = tick / FLICKER_TICKS;
            long point = (long) Math.floor(at);
            double from = flame(step, point);
            double to = flame(step, point + 1);
            return scaled(colour, between(from, to, wave((at - point) / 2)));
        }
    },
    /** The run filling with light from the controller out, then emptying, its unlit part dim rather than dark. */
    FILL(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double time = floorMod(tick, FILL_CYCLE);
            double share = time < FILL_TICKS ? time / FILL_TICKS
                : time < FILL_TICKS + FILL_HOLD ? 1 : 1 - (time - FILL_TICKS - FILL_HOLD) / FILL_EMPTY;
            double edge = Math.max(1, length * FILL_EDGE_TICKS / (FILL_EMPTY - FILL_EDGE_TICKS));
            double lit = Math.max(0, Math.min(1, (share * (length + edge) - step) / edge));
            return scaled(colour, between(FLOOR, 1, lit));
        }
    },
    /** Every other strip in the run's colour and its partner, the two swapping now and then. */
    ALTERNATE(true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double time = floorMod(tick, 2 * ALTERNATE_TICKS);
            boolean swapped = time >= ALTERNATE_TICKS;
            double sinceSwap = floorMod(tick, ALTERNATE_TICKS);
            int even = swapped ? partner : colour;
            int odd = swapped ? colour : partner;
            int mine = step % 2 == 0 ? even : odd;
            int before = step % 2 == 0 ? odd : even;
            return sinceSwap < ALTERNATE_FADE ? mixed(before, mine, sinceSwap / ALTERNATE_FADE) : mine;
        }
    };

    /** The least a moving mode's light drops to, as a share of its peak. */
    public static final double FLOOR = 0.35;
    /** How long a breath takes, in ticks. */
    private static final double BREATHE_TICKS = 80;
    /**
     * A chase: how fast its comets run, in strips a tick; how far apart they are, and their heads and tails, in strips.
     */
    private static final double CHASE_SPEED = 0.25;
    private static final double CHASE_SPACING = 12;
    private static final double CHASE_HEAD = 1;
    private static final double CHASE_TAIL = 6;
    /**
     * The rainbow: how many strips one turn of its colours spans, and how long it takes to flow by one, in ticks; and
     * how much of the other colours each of its colours keeps, as a share, so its red is never the saturated red whose
     * coming and going the flashing limits count.
     */
    private static final double RAINBOW_SPREAD = 24;
    private static final double RAINBOW_TICKS = 120;
    private static final double RAINBOW_WHITE = 0.15;
    /**
     * Sparkle: how many groups the strips twinkle in, in turn, so at most one in so many twinkles at once; how long
     * each group's turn is, and a twinkle's rise and fall, in ticks; and how bright the run is between twinkles.
     */
    private static final int SPARKLE_SLOTS = 8;
    private static final double SPARKLE_WINDOW = 10;
    private static final double SPARKLE_RISE = 3;
    private static final double SPARKLE_FALL = 6;
    private static final double SPARKLE_FLOOR = 0.45;
    /**
     * Club: a beat (80 beats a minute, so a second holds at most two flashes whatever the two colours) and its rise,
     * and how long a change of colour fades, in ticks.
     */
    private static final double CLUB_BEAT = 15;
    private static final double CLUB_RISE = 3;
    private static final double CLUB_FADE = 3;
    /** Flicker: how often a flame's brightness takes a new aim, in ticks, and the least and most it aims at. */
    private static final double FLICKER_TICKS = 10;
    private static final double FLICKER_LOW = 0.6;
    /**
     * Fill: how long the run takes to fill, stays full and empties, in ticks; and how long a strip takes to light or go
     * dim as the edge passes it, in ticks.
     */
    private static final double FILL_TICKS = 80;
    private static final double FILL_HOLD = 20;
    private static final double FILL_EMPTY = 60;
    private static final double FILL_CYCLE = FILL_TICKS + FILL_HOLD + FILL_EMPTY;
    private static final double FILL_EDGE_TICKS = 4;
    /** Alternate: how long between swaps, and how long a swap fades, in ticks. */
    private static final double ALTERNATE_TICKS = 40;
    private static final double ALTERNATE_FADE = 6;

    private final boolean moving;

    Mode(boolean moving) {
        this.moving = moving;
    }

    /**
     * The light of a strip of a run at a moment: so many ticks along the controller's clock, so many joints from the
     * strip it touches, along a run of so many joints; from the run's colour and its partner.
     */
    public abstract int light(double tick, int step, int length, int colour, int partner);

    /** Whether it moves, so it is drawn afresh every frame rather than once in the strips' own meshes. */
    public boolean moving() {
        return moving;
    }

    /** A colour at a share of its brightness. */
    public static int scaled(int rgb, double share) {
        return channel(rgb >> 16, share) << 16 | channel(rgb >> 8, share) << 8 | channel(rgb, share);
    }

    /** A colour so far from one to another, 0 the first and 1 the second. */
    public static int mixed(int from, int to, double toward) {
        return blend(from >> 16, to >> 16, toward) << 16 | blend(from >> 8, to >> 8, toward) << 8
            | blend(from, to, toward);
    }

    /** The colour of the rainbow at a hue, from 0 (red) round to 1, at full brightness. */
    static int hue(double hue) {
        double sixth = hue * 6;
        int segment = (int) Math.floor(sixth) % 6;
        double into = sixth - Math.floor(sixth);
        int rising = (int) Math.round(255 * into);
        int falling = 255 - rising;
        int[][] corners = {{255, rising, 0}, {falling, 255, 0}, {0, 255, rising}, {0, falling, 255},
            {rising, 0, 255}, {255, 0, falling}};
        int[] rgb = corners[segment];
        return rgb[0] << 16 | rgb[1] << 8 | rgb[2];
    }

    /** A smooth rise and fall over one turn, from 0 at its start to 1 halfway and back. */
    private static double wave(double turns) {
        return 0.5 - 0.5 * Math.cos(2 * Math.PI * turns);
    }

    /** A value so far between two others. */
    private static double between(double low, double high, double share) {
        return low + (high - low) * share;
    }

    /** A pulse at so many ticks into it: rising over so many ticks to its peak, then falling over so many. */
    private static double envelope(double into, double rise, double fall) {
        if (into < rise) {
            return into / rise;
        }
        return Math.max(0, 1 - (into - rise) / fall);
    }

    /** A flame's brightness at one of its aims, the same for a strip and an aim every time. */
    private static double flame(int step, long point) {
        int seed = scatter(step * 31 + (int) point * 7919);
        return FLICKER_LOW + (1 - FLICKER_LOW) * Math.floorMod(seed, 1000) / 999.0;
    }

    /** A number scattered from another, the same each time, so neighbours differ. */
    private static int scatter(int value) {
        int mixed = value * 0x9E3779B1;
        return mixed ^ mixed >>> 15;
    }

    private static double floorMod(double value, double by) {
        return value - Math.floor(value / by) * by;
    }

    private static int channel(int value, double share) {
        return (int) Math.round(Math.max(0, Math.min(255, (value & 0xFF) * share)));
    }

    private static int blend(int from, int to, double toward) {
        return (int) Math.round((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * toward);
    }
}

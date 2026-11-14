package dev.glowline.controller.rules;

/**
 * How a controller's runs move (docs/plan.md 4.4), each mode a pure function of the time and of a strip's place along
 * its run, the same on every client, so it is drawn alike everywhere and tested without a game. Every mode keeps the
 * flashing limits of plan 4.5: a brightness cycle takes at least 10 ticks, every rise and fall at least 3, a change of
 * colour fades over at least 3 ticks and comes at most once a second, and the moving modes never drop below 35% of
 * their peak. A strip's light is red, green and blue (0xRRGGBB), from the run's colour and its partner, the colour a
 * two-colour mode takes turns with; the controller's glow dims it further. Each mode also has a calm form, never
 * flashing at all, for players who find moving light hard (see {@link #calm}).
 */
public enum Mode {
    /** Steady, in the run's colour. */
    STILL(false, false) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            return colour;
        }
    },
    /** The whole run brightening and dimming together, slowly, as breathing. */
    BREATHE(true, false) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            return scaled(colour, between(FLOOR, 1, wave(tick / BREATHE_TICKS)));
        }

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            return scaled(colour, between(FLOOR, 1, wave(tick / CALM_BREATHE_TICKS)));
        }
    },
    /** Soft-tailed comets running along the run from the strip the controller touches. */
    CHASE(true, true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double place = floorMod(tick * CHASE_SPEED - step, CHASE_SPACING);
            double comet = place < CHASE_HEAD ? place / CHASE_HEAD
                : Math.max(0, 1 - (place - CHASE_HEAD) / CHASE_TAIL);
            return scaled(colour, between(FLOOR, 1, comet));
        }

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            double place = floorMod(tick * CALM_CHASE_SPEED - step, length + 2 * CHASE_TAIL);
            double comet = place < CHASE_TAIL ? place / CHASE_TAIL : Math.max(0, 1 - (place - CHASE_TAIL) / CHASE_TAIL);
            return scaled(colour, between(FLOOR, 1, comet));
        }
    },
    /** The colours of the rainbow flowing along the run. */
    RAINBOW(true, true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            return mixed(hue(floorMod(step / RAINBOW_SPREAD + tick / RAINBOW_TICKS, 1)), 0xFFFFFF, RAINBOW_WHITE);
        }

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            return mixed(hue(floorMod(tick / CALM_RAINBOW_TICKS, 1)), 0xFFFFFF, RAINBOW_WHITE);
        }
    },
    /** Twinkles here and there along a run lit softly: each strip at most once a while, few at once. */
    SPARKLE(true, true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            int slot = Math.floorMod(scatter(step), SPARKLE_SLOTS);
            double into = floorMod(tick - slot * SPARKLE_WINDOW, SPARKLE_SLOTS * SPARKLE_WINDOW);
            return scaled(colour, between(SPARKLE_FLOOR, 1, envelope(into, SPARKLE_RISE, SPARKLE_FALL)));
        }

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            int slot = Math.floorMod(scatter(step), SPARKLE_SLOTS);
            double into = floorMod(tick - slot * CALM_SPARKLE_WINDOW, SPARKLE_SLOTS * CALM_SPARKLE_WINDOW);
            return scaled(colour, between(CALM_SPARKLE_FLOOR, CALM_SPARKLE_PEAK, envelope(into, CALM_SPARKLE_RISE,
                2 * CALM_SPARKLE_RISE)));
        }
    },
    /** Pulses on a beat, the run's colour and its partner taking turns every two beats. */
    CLUB(true, false) {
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

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            return mixed(colour, partner, wave(tick / CALM_CLUB_TICKS));
        }
    },
    /** A candle's flicker, each strip its own, never dark. */
    FLICKER(true, true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double at = tick / FLICKER_TICKS;
            long point = (long) Math.floor(at);
            double from = flame(step, point);
            double to = flame(step, point + 1);
            return scaled(colour, between(from, to, wave((at - point) / 2)));
        }

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            double at = tick / CALM_FLICKER_TICKS;
            long point = (long) Math.floor(at);
            double from = CALM_FLICKER_LOW + (1 - CALM_FLICKER_LOW) * (flame(step, point) - FLICKER_LOW)
                / (1 - FLICKER_LOW);
            double to = CALM_FLICKER_LOW + (1 - CALM_FLICKER_LOW) * (flame(step, point + 1) - FLICKER_LOW)
                / (1 - FLICKER_LOW);
            return scaled(colour, between(from, to, wave((at - point) / 2)));
        }
    },
    /** The run filling with light from the controller out, then emptying, its unlit part dim rather than dark. */
    FILL(true, true) {
        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            double share = filled(floorMod(tick, FILL_CYCLE), FILL_TICKS, FILL_HOLD, FILL_EMPTY);
            return scaled(colour, between(FLOOR, 1, litBy(share, step, length, FILL_EMPTY)));
        }

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            double empty = FILL_EMPTY * CALM_SLOWER;
            double cycle = (FILL_TICKS + FILL_HOLD) * CALM_SLOWER + empty + CALM_FILL_REST;
            double share = filled(floorMod(tick, cycle), FILL_TICKS * CALM_SLOWER, FILL_HOLD * CALM_SLOWER, empty);
            return scaled(colour, between(FLOOR, 1, litBy(share, step, length, empty)));
        }
    },
    /** Every other strip in the run's colour and its partner, the two swapping now and then. */
    ALTERNATE(true, true) {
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

        @Override
        public int calm(double tick, int step, int length, int colour, int partner) {
            double time = floorMod(tick, 2 * CALM_ALTERNATE_TICKS);
            boolean swapped = time >= CALM_ALTERNATE_TICKS;
            double sinceSwap = floorMod(tick, CALM_ALTERNATE_TICKS);
            int mine = step % 2 == 0 == swapped ? partner : colour;
            int before = step % 2 == 0 == swapped ? colour : partner;
            return sinceSwap < CALM_ALTERNATE_FADE ? mixed(before, mine, sinceSwap / CALM_ALTERNATE_FADE) : mine;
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

    /**
     * The calm forms, which never swing one way and back within a second: a breath twice as long; one comet a run,
     * slow; the rainbow drifting through the whole run at once; sparkles soft, each rising over more than a second; the
     * club a slow cross-fade between its colours, without a beat; a flicker within a few hundredths of full; filling at
     * a third of its pace, resting dark before it fills again; alternating slowly. All in ticks, strips a tick or
     * shares.
     */
    private static final double CALM_BREATHE_TICKS = 160;
    private static final double CALM_CHASE_SPEED = 0.1;
    private static final double CALM_RAINBOW_TICKS = 600;
    private static final double CALM_SPARKLE_WINDOW = 75;
    private static final double CALM_SPARKLE_RISE = 25;
    private static final double CALM_SPARKLE_FLOOR = 0.6;
    private static final double CALM_SPARKLE_PEAK = 0.85;
    private static final double CALM_CLUB_TICKS = 160;
    private static final double CALM_FLICKER_TICKS = 30;
    private static final double CALM_FLICKER_LOW = 0.96;
    private static final double CALM_SLOWER = 3;
    private static final double CALM_FILL_REST = 60;
    private static final double CALM_ALTERNATE_TICKS = 120;
    private static final double CALM_ALTERNATE_FADE = 30;

    private final boolean moving;
    private final boolean stripByStrip;

    Mode(boolean moving, boolean stripByStrip) {
        this.moving = moving;
        this.stripByStrip = stripByStrip;
    }

    /**
     * The light of a strip of a run at a moment: so many ticks along the controller's clock, so many joints from the
     * strip it touches, along a run of so many joints; from the run's colour and its partner.
     */
    public abstract int light(double tick, int step, int length, int colour, int partner);

    /**
     * The light of a strip as {@link #light} has it, in the mode's calm form, for players who find moving light hard
     * (docs/plan.md 4.5): slower, softer and never flashing; the still mode as it is.
     */
    public int calm(double tick, int step, int length, int colour, int partner) {
        return light(tick, step, length, colour, partner);
    }

    /** The light of a strip in the mode's lively form or its calm one. */
    public int light(double tick, int step, int length, int colour, int partner, boolean calm) {
        return calm ? calm(tick, step, length, colour, partner) : light(tick, step, length, colour, partner);
    }

    /** Whether it moves, so it is drawn afresh every frame rather than once in the strips' own meshes. */
    public boolean moving() {
        return moving;
    }

    /**
     * Whether its light differs from strip to strip along a run at a moment, as a comet's, a rainbow's or a twinkle's
     * does, rather than the whole run lighting alike: the real coloured light such a run casts comes from short pieces
     * of it, so what moves along the run moves in its light too (docs/plan.md 4.6).
     */
    public boolean stripByStrip() {
        return stripByStrip;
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

    /**
     * How much of a run is lit so far into a fill's cycle, from 0 to 1: rising over the fill, full through the hold,
     * falling over the emptying, and none after it.
     */
    private static double filled(double time, double fill, double hold, double empty) {
        if (time < fill) {
            return time / fill;
        }
        if (time < fill + hold) {
            return 1;
        }
        return Math.max(0, 1 - (time - fill - hold) / empty);
    }

    /**
     * How lit a strip so many joints along a run so long is while so much of the run is lit: its edge soft enough that
     * a strip takes at least {@link #FILL_EDGE_TICKS} to light or go dim as the run empties over so many ticks.
     */
    private static double litBy(double share, int step, int length, double empty) {
        double edge = Math.max(1, length * FILL_EDGE_TICKS / (empty - FILL_EDGE_TICKS));
        return Math.max(0, Math.min(1, (share * (length + edge) - step) / edge));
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

package dev.glowline.controller.rules;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.glowline.strip.rules.Glow;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * The modes keep the flashing limits (docs/plan.md 4.5) in every colour: every strip of a short run and of a long one
 * is sampled twice a tick for a minute of play, and in every second no strip flashes more than twice, by relative
 * luminance as WCAG counts flashes, nor changes to or from a saturated red more than once; a single-colour moving mode
 * takes at least 3 ticks over every rise and fall and never drops below 35% of its peak. So does what changes the
 * light, as a client draws it through its fade ({@link LookFade}): a switch on a redstone clock, a dimmer's jumps,
 * power lost and back, and the alarm, each as often as a controller tells its clients, never switch a run in a tick nor
 * flash it too often, in its light nor in the colour its strips are painted.
 */
class ModeTest {
    /** How long each mode is watched, and how many samples a tick, and how many ticks a second. */
    private static final int TICKS = 1200;
    private static final int SAMPLES_PER_TICK = 2;
    private static final int SECOND = 20;
    /** The runs watched, by their lengths in joints. */
    private static final int[] LENGTHS = {12, 256};
    /** The most a strip may flash in a second, and change to or from a saturated red. */
    private static final int FLASHES = 2;
    private static final int RED_CHANGES = 1;
    /** A flash's swing, as relative luminance, and how dark its darker side must be to count (WCAG 2.3.1). */
    private static final double SWING = 0.1;
    private static final double DARK_ENOUGH = 0.8;
    /** How much of a colour is red, as a share of all three, for it to count as a saturated red (WCAG). */
    private static final double SATURATED_RED = 0.8;
    /** A strip's red, as red, green and blue: a colour whose partner differs from it in every channel. */
    private static final int RED = 0xB02E26;
    /** The modes with one colour, whose brightness alone moves. */
    private static final List<Mode> ONE_COLOUR = List.of(Mode.BREATHE, Mode.CHASE, Mode.SPARKLE, Mode.FLICKER,
        Mode.FILL);
    /** How often a controller tells its clients of a change redstone makes, in ticks: four times a second at most. */
    private static final int TOLD_TICKS = 5;
    /** How many ticks every rise and fall takes at least, so a light changes by at most a share of its range a tick. */
    private static final int RISE_TICKS = 3;
    /** The strip of a still run watched, so many joints along it, which it lights as the rest. */
    private static final int WATCHED = 5;
    /**
     * What changes the light a client draws, as often as a controller tells it: a switch on a clock, lit and dark by
     * turns; a dimmer whose signal jumps between none and the strongest; and, once a second, as a controller pays for
     * its light and looks for monsters, power lost and back and the alarm coming and going.
     */
    private static final Map<String, Cause> CAUSES = causes();

    @Test
    void noModeFlashesTooOften() throws IOException {
        List<String> faults = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            for (int colour : colours()) {
                faults.addAll(flashesAtEveryLength(mode, colour));
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults.subList(0, Math.min(20, faults.size()))));
    }

    /** How a mode in a colour, with its partner, flashes too often on a run of each length tried. */
    private static List<String> flashesAtEveryLength(Mode mode, int colour) {
        List<String> faults = new ArrayList<>();
        for (int length : LENGTHS) {
            faults.addAll(flashes(mode, colour, partnerOf(colour), length));
        }
        return faults;
    }

    /** The alarm pulses within the flashing limits, never below 45%, and in its calm form stays steady. */
    @Test
    void alarmKeepsTheLimits() {
        List<Integer> turns = new ArrayList<>();
        List<Integer> reds = new ArrayList<>();
        watch((tick, step, length, colour, partner) -> Alarm.light(tick, false), 0, 0, 0, 0, turns, reds);
        assertTrue(worstSecond(turns) <= 2 * FLASHES && worstSecond(reds) <= RED_CHANGES,
            "the alarm swings " + worstSecond(turns) + " times and changes red " + worstSecond(reds) + " in a second");
        for (int tick = 0; tick < TICKS; tick++) {
            assertTrue(brightest(Alarm.light(tick, false)) >= 0.45 * brightest(Alarm.COLOUR) - 1, "dims too far");
            assertTrue(Alarm.light(tick, true) == Alarm.COLOUR, "calm, the alarm stays steady");
        }
    }

    /**
     * Whatever changes the light, a client draws every change of it fading over at least 3 ticks, never switching it in
     * one, in every colour, as a still run shows it, which nothing else moves.
     */
    @Test
    void causesNeverSwitchInATick() throws IOException {
        List<String> faults = new ArrayList<>();
        for (Map.Entry<String, Cause> cause : CAUSES.entrySet()) {
            for (int colour : colours()) {
                faults.addAll(causeSwitches(cause.getKey(), cause.getValue(), colour));
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults.subList(0, Math.min(20, faults.size()))));
    }

    /** What switches in a tick as a cause changes a still run in a colour, in its light and in its paint. */
    private static List<String> causeSwitches(String name, Cause cause, int colour) {
        List<String> faults = new ArrayList<>(drawnSwitches(name + ", its light,", cause, colour, false));
        faults.addAll(drawnSwitches(name + ", its paint,", cause, colour, true));
        return faults;
    }

    /** What switches in a tick in a still run's light, or its paint, as a cause changes it in a colour. */
    private static List<String> drawnSwitches(String name, Cause cause, int colour, boolean painted) {
        int sudden = suddenest(new Drawn(cause, Mode.STILL, colour, painted), colour);
        return sudden == 0 ? List.of() : List.of(String.format(
            "%s in %06X: a channel changes %d past a third of its range in a tick", name, colour, sudden));
    }

    /**
     * Whatever changes the light, a client draws no more than two flashes a second nor a change to or from red more
     * than once, on any strip of a short run, in every mode and colour, its changes and the mode's own movement
     * together.
     */
    @Test
    void causesNeverFlashTooOften() throws IOException {
        List<Integer> colours = colours();
        List<String> faults = new ArrayList<>();
        for (Map.Entry<String, Cause> cause : CAUSES.entrySet()) {
            for (Mode mode : Mode.values()) {
                colours.forEach(colour -> faults.addAll(causeFlashes(cause.getKey(), cause.getValue(), mode, colour)));
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults.subList(0, Math.min(20, faults.size()))));
    }

    /**
     * What flashes too often as a cause changes a run in a mode and a colour, in its light and in the colour its strips
     * are painted, the first strip found in each.
     */
    private static List<String> causeFlashes(String name, Cause cause, Mode mode, int colour) {
        List<String> faults = new ArrayList<>(drawnFlashes(name + ", its light,", cause, mode, colour, false));
        faults.addAll(drawnFlashes(name + ", its paint,", cause, mode, colour, true));
        return faults;
    }

    /** What flashes too often in a run's light, or its paint, as a cause changes it, the first strip found. */
    private static List<String> drawnFlashes(String name, Cause cause, Mode mode, int colour, boolean painted) {
        int length = LENGTHS[0];
        for (int step = 0; step <= length; step++) {
            List<Integer> turns = new ArrayList<>();
            List<Integer> reds = new ArrayList<>();
            watch(new Drawn(cause, mode, colour, painted), colour, partnerOf(colour), length, step, turns, reds);
            if (worstSecond(turns) > 2 * FLASHES || worstSecond(reds) > RED_CHANGES) {
                return List.of(String.format("%s with %s in %06X, strip %d: %d swings, %d red changes a second", name,
                    mode, colour, step, worstSecond(turns), worstSecond(reds)));
            }
        }
        return List.of();
    }

    /**
     * How far past a third of its whole range, 0-255, any channel of what a client draws changes from one tick to the
     * next, sampled twice a tick for a minute: not at all where every rise and fall takes at least 3 ticks.
     */
    private static int suddenest(Lights lights, int colour) {
        int[] drawn = new int[TICKS * SAMPLES_PER_TICK + 1];
        for (int sample = 0; sample < drawn.length; sample++) {
            drawn[sample] = lights.light(sample / (double) SAMPLES_PER_TICK, WATCHED, LENGTHS[0], colour,
                partnerOf(colour));
        }
        int worst = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            worst = Math.max(worst, suddenest(drawn, shift));
        }
        return worst;
    }

    /** How far past a third of its range one channel of a light sampled changes in a tick, 0-255. */
    private static int suddenest(int[] drawn, int shift) {
        int low = 255;
        int high = 0;
        int steepest = 0;
        for (int sample = 0; sample < drawn.length; sample++) {
            int now = drawn[sample] >> shift & 0xFF;
            low = Math.min(low, now);
            high = Math.max(high, now);
            int tickAgo = Math.max(0, sample - SAMPLES_PER_TICK);
            steepest = Math.max(steepest, Math.abs(now - (drawn[tickAgo] >> shift & 0xFF)));
        }
        return Math.max(0, steepest - (high - low) / RISE_TICKS - 1);
    }

    /**
     * A cause changing the light a client draws: the look a controller has told it of at a moment, for a run in a mode
     * and a colour.
     */
    @FunctionalInterface
    private interface Cause {
        RunLook told(double tick, Mode mode, int colour);
    }

    /** The causes watched, by name. */
    private static Map<String, Cause> causes() {
        Map<String, Cause> causes = new LinkedHashMap<>();
        causes.put("a switch on a clock", (tick, mode, colour) -> turn(tick, TOLD_TICKS) ? glowing(mode, colour,
            Glow.FULL) : glowing(mode, colour, Glow.DARK));
        causes.put("a dimmer's jumps", (tick, mode, colour) -> turn(tick, TOLD_TICKS) ? dimmed(mode, colour,
            RedstoneSetting.STRONGEST) : dimmed(mode, colour, 0));
        causes.put("power lost and back", (tick, mode, colour) -> turn(tick, SECOND) ? glowing(mode, colour,
            Glow.FULL) : glowing(mode, colour, Glow.DARK));
        causes.put("the alarm", (tick, mode, colour) -> turn(tick, SECOND) ? glowing(mode, colour, Glow.FULL)
            : alarmed(mode, colour));
        return causes;
    }

    /** Whether a cause changing every so many ticks is in its first state at a moment, rather than its second. */
    private static boolean turn(double tick, int ticks) {
        return Math.floorMod((long) Math.floor(tick / ticks), 2) == 0;
    }

    /** A run in a mode and a colour, glowing so: dark as a switch or a lack of power leaves it, or lit. */
    private static RunLook glowing(Mode mode, int colour, Glow glow) {
        return new RunLook(colour, mode, partnerOf(colour), glow, glow.looks(), RunLook.NO_GAUGE, false, false);
    }

    /** A run in a mode and a colour, as bright as a dimmer's signal makes it. */
    private static RunLook dimmed(Mode mode, int colour, int signal) {
        return new RunLook(colour, mode, partnerOf(colour), Glow.forSignal(signal),
            signal / (double) RedstoneSetting.STRONGEST, RunLook.NO_GAUGE, false, false);
    }

    /** A run in a mode and a colour while its alarm sees a monster. */
    private static RunLook alarmed(Mode mode, int colour) {
        return new RunLook(colour, mode, partnerOf(colour), Glow.FULL, 1, RunLook.NO_GAUGE, false, true);
    }

    /**
     * What a client draws of a strip as a cause changes what it is told of a run in a mode and a colour, through the
     * fade it draws by, from the look it is told at first: its light, or the colour it is painted; asked for moments in
     * order, as a client draws them.
     */
    private static final class Drawn implements Lights {
        private final Cause cause;
        private final Mode mode;
        private final boolean painted;
        private LookFade<RunLook> fade;

        Drawn(Cause cause, Mode mode, int colour, boolean painted) {
            this.cause = cause;
            this.mode = mode;
            this.painted = painted;
            this.fade = LookFade.showing(cause.told(0, mode, colour));
        }

        @Override
        public int light(double tick, int step, int length, int colour, int partner) {
            fade = fade.asked(cause.told(tick, mode, colour), tick);
            double share = fade.share(tick);
            return painted ? RunLook.paint(fade, share, tick, step, length, colour)
                : RunLook.light(fade, share, tick, step, length, colour);
        }
    }

    /** In its calm form no mode flashes at all: never two opposite swings in a second, nor a change to or from red. */
    @Test
    void calmFormsNeverFlash() throws IOException {
        List<String> faults = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            for (int colour : colours()) {
                faults.addAll(calmFlashes(mode, colour, partnerOf(colour)));
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults.subList(0, Math.min(20, faults.size()))));
    }

    /** What flashes at all in a mode's calm form, in a colour, along a run. */
    private static List<String> calmFlashes(Mode mode, int colour, int partner) {
        int length = 32;
        for (int step = 0; step <= length; step++) {
            List<Integer> turns = new ArrayList<>();
            List<Integer> reds = new ArrayList<>();
            watch(mode::calm, colour, partner, length, step, turns, reds);
            if (worstSecond(turns) > 1 || worstSecond(reds) > 1) {
                return List.of(String.format("calm %s in %06X with %06X, strip %d: %d swings, %d red changes a second",
                    mode, colour, partner, step, worstSecond(turns), worstSecond(reds)));
            }
        }
        return List.of();
    }

    @Test
    void oneColourModesRiseSlowlyAndStayLit() throws IOException {
        List<String> faults = new ArrayList<>();
        for (Mode mode : ONE_COLOUR) {
            for (int colour : colours()) {
                faults.addAll(gentle(mode, colour, 32));
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults.subList(0, Math.min(20, faults.size()))));
    }

    /**
     * A mode says it lights a run strip by strip exactly when it does: some moment of a minute's play finds two strips
     * of a short run in different light, in a colour beside its partner, or none ever does.
     */
    @Test
    void stripByStripModesAreThoseWhoseStripsDiffer() {
        List<String> faults = new ArrayList<>();
        for (Mode mode : Mode.values()) {
            boolean differ = IntStream.range(0, TICKS).anyMatch(tick -> stripsDiffer(mode, tick));
            if (differ != mode.stripByStrip()) {
                faults.add(mode + (differ ? " lights its strips differently" : " lights its strips alike")
                    + " but says otherwise");
            }
        }
        assertTrue(faults.isEmpty(), String.join("\n", faults));
    }

    /** Whether a mode lights any strip of a short run differently from the first at a moment. */
    private static boolean stripsDiffer(Mode mode, int tick) {
        int length = LENGTHS[0];
        int first = mode.light(tick, 0, length, RED, partnerOf(RED));
        return IntStream.rangeClosed(1, length)
            .anyMatch(step -> mode.light(tick, step, length, RED, partnerOf(RED)) != first);
    }

    /** What flashes too often in a mode, a colour and a run so long, each strip's worst second. */
    private static List<String> flashes(Mode mode, int colour, int partner, int length) {
        List<String> faults = new ArrayList<>();
        for (int step = 0; step <= length; step++) {
            List<Integer> turns = new ArrayList<>();
            List<Integer> reds = new ArrayList<>();
            watch(mode::light, colour, partner, length, step, turns, reds);
            int worstFlash = worstSecond(turns);
            int worstRed = worstSecond(reds);
            if (worstFlash > 2 * FLASHES || worstRed > RED_CHANGES) {
                faults.add(String.format("%s in %06X with %06X, strip %d of %d: %d swings, %d red changes a second",
                    mode, colour, partner, step, length, worstFlash, worstRed));
                break;
            }
        }
        return faults;
    }

    /** A mode's light, in one of its forms: a strip's colour at a moment, along a run, from its colours. */
    @FunctionalInterface
    private interface Lights {
        int light(double tick, int step, int length, int colour, int partner);
    }

    /**
     * Watches a strip, noting each sample at which its luminance swings one way after the other, and turns red or not.
     */
    private static void watch(Lights lights, int colour, int partner, int length, int step, List<Integer> turns,
        List<Integer> reds) {
        double extreme = luminance(lights.light(0, step, length, colour, partner));
        int direction = 0;
        boolean red = red(lights.light(0, step, length, colour, partner));
        for (int sample = 1; sample <= TICKS * SAMPLES_PER_TICK; sample++) {
            int rgb = lights.light(sample / (double) SAMPLES_PER_TICK, step, length, colour, partner);
            double now = luminance(rgb);
            boolean swung = direction >= 0 && extreme - now >= SWING && Math.min(extreme, now) < DARK_ENOUGH
                || direction <= 0 && now - extreme >= SWING && Math.min(extreme, now) < DARK_ENOUGH;
            if (swung) {
                direction = now > extreme ? 1 : -1;
                turns.add(sample);
                extreme = now;
            } else if (direction >= 0 ? now > extreme : now < extreme) {
                extreme = now;
            }
            if (red(rgb) != red) {
                red = !red;
                reds.add(sample);
            }
        }
    }

    /** The most of some moments that fall in any one second. */
    private static int worstSecond(List<Integer> samples) {
        int worst = 0;
        int from = 0;
        for (int to = 0; to < samples.size(); to++) {
            while (samples.get(to) - samples.get(from) >= SECOND * SAMPLES_PER_TICK) {
                from++;
            }
            worst = Math.max(worst, to - from + 1);
        }
        return worst;
    }

    /** What rises or falls in less than 3 ticks, or drops below the floor, in a one-colour mode. */
    private static List<String> gentle(Mode mode, int colour, int length) {
        for (int strip = 0; strip <= length; strip++) {
            String fault = harshOnStrip(mode, colour, strip, length);
            if (fault != null) {
                return List.of(fault);
            }
        }
        return List.of();
    }

    /**
     * The first tick a one-colour mode rises or falls in less than 3 ticks, or drops below the floor, on one strip of
     * a run; null for none.
     */
    private static String harshOnStrip(Mode mode, int colour, int strip, int length) {
        double peak = brightest(colour);
        double step = peak * (1 - Mode.FLOOR) / 3 + 1;
        double before = brightest(mode.light(0, strip, length, colour, colour));
        for (int tick = 1; tick <= TICKS; tick++) {
            double now = brightest(mode.light(tick, strip, length, colour, colour));
            if (Math.abs(now - before) > step || now < Mode.FLOOR * peak - 1) {
                return String.format("%s in %06X, strip %d, tick %d: %.0f after %.0f of %.0f", mode, colour, strip,
                    tick, now, before, peak);
            }
            before = now;
        }
        return null;
    }

    /** The strip's colours, from the table the mod reads, as red, green and blue. */
    private static List<Integer> colours() throws IOException {
        List<Integer> colours = new ArrayList<>();
        try (InputStream table = ModeTest.class.getResourceAsStream("/glowline/strip_colours.json")) {
            JsonParser.parseReader(new InputStreamReader(table, StandardCharsets.UTF_8)).getAsJsonObject()
                .getAsJsonArray("colours").forEach(colour -> colours.add(Integer.parseInt(
                    colour.getAsJsonObject().get("rgb").getAsString(), 16)));
        }
        return colours;
    }

    /** A partner for a colour: its opposite on the colour wheel, the hardest pair for flashing. */
    private static int partnerOf(int rgb) {
        return 0xFFFFFF ^ rgb;
    }

    private static int brightest(int rgb) {
        return Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF));
    }

    private static boolean red(int rgb) {
        int red = rgb >> 16 & 0xFF;
        int all = red + (rgb >> 8 & 0xFF) + (rgb & 0xFF);
        return all > 0 && red / (double) all >= SATURATED_RED;
    }

    /** A colour's relative luminance, from 0 (black) to 1 (white), as WCAG reckons it. */
    private static double luminance(int rgb) {
        return 0.2126 * linear(rgb >> 16) + 0.7152 * linear(rgb >> 8) + 0.0722 * linear(rgb);
    }

    private static double linear(int channel) {
        double value = (channel & 0xFF) / 255.0;
        return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }
}

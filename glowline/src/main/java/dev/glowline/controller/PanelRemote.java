package dev.glowline.controller;

import java.util.Optional;
import javax.annotation.Nullable;

/**
 * The changes a controller is asked for from afar, as a computer asks them (docs/plan.md 8, decision 11), paced so no
 * program can flash its runs: each ask builds on the last, the latest winning, and what is asked is given at most once
 * a second, however often it is asked, so its colour never changes from red, nor its brightness cycles, faster than
 * plan 4.5 allows. Kept only while the game runs: an unloaded controller forgets at most a second's asking.
 */
final class PanelRemote {
    /** How seldom an asked change is given, in ticks: once a second at most. */
    private static final long GIVE_TICKS = 20;

    /** What is asked and not yet given, or nothing; and when a change was last given, long enough ago at first. */
    @Nullable
    private LightSetting pending;
    private long givenAt = Long.MIN_VALUE / 2;

    /** What a controller set so is asked to show: the latest asked, or its setting where nothing waits. */
    LightSetting asked(LightSetting setting) {
        return pending != null ? pending : setting;
    }

    /** Asks for a setting, in place of whatever waits. */
    void ask(LightSetting setting) {
        pending = setting;
    }

    /** Forgets what waits, as a touch on the face takes over. */
    void drop() {
        pending = null;
    }

    /** What is due to be given at a time by the game's ticks, and given now: what waits, once a second has passed. */
    Optional<LightSetting> due(long time) {
        if (pending == null || time - givenAt < GIVE_TICKS) {
            return Optional.empty();
        }
        LightSetting given = pending;
        pending = null;
        givenAt = time;
        return Optional.of(given);
    }
}

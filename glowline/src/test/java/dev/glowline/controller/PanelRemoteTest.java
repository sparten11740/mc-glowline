package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.strip.StripColours;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Changes asked of a controller from afar: the latest wins, given at most once a second, and a touch drops them. */
class PanelRemoteTest {
    private static final LightSetting RED = LightSetting.PLACED.withColour(StripColours.named("red"));
    private static final LightSetting BLUE = LightSetting.PLACED.withColour(StripColours.named("blue"));

    /** What is asked is what the getters see at once, though it is given only when due. */
    @Test
    void askedIsSeenAtOnce() {
        PanelRemote<LightSetting> remote = new PanelRemote<>();
        assertEquals(LightSetting.PLACED, remote.asked(LightSetting.PLACED));
        remote.ask(RED);
        assertEquals(RED, remote.asked(LightSetting.PLACED));
    }

    /**
     * The first change is given at once; asked every tick after, changes come once a second, each the latest asked, so
     * a program flipping between red and blue every tick changes the run's colour once a second.
     */
    @Test
    void changesComeAtMostOnceASecondTheLatestWinning() {
        PanelRemote<LightSetting> remote = new PanelRemote<>();
        remote.ask(RED);
        assertEquals(Optional.of(RED), remote.due(0));
        int given = 0;
        for (long tick = 1; tick <= 100; tick++) {
            remote.ask(tick % 2 == 0 ? RED : BLUE);
            given += remote.due(tick).isPresent() ? 1 : 0;
        }
        assertEquals(5, given, "five changes in five seconds");
        remote.ask(BLUE);
        assertEquals(Optional.of(BLUE), remote.due(200), "the latest asked is given");
    }

    /** A touch on the face drops what was asked from afar. */
    @Test
    void aTouchDropsWhatWasAsked() {
        PanelRemote<LightSetting> remote = new PanelRemote<>();
        remote.ask(RED);
        remote.drop();
        assertTrue(remote.due(0).isEmpty());
        assertEquals(BLUE, remote.asked(BLUE));
    }
}

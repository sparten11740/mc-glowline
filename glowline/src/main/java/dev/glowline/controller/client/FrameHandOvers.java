package dev.glowline.controller.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What panels' renderers hand over in a frame to be drawn at a moment later in it (docs/plan.md 4.6), one thing a
 * panel: the last handed over in the frame winning, as a renderer called twice in a frame, by a shader pack's shadow
 * pass and then the main pass, hands its panel over twice, the second time placed as the player sees it; and whatever
 * is handed over after that moment, as by a renderer called in a screen or a preview, dropped as the next frame
 * begins, not drawn then, a frame late and out of place. Should no frame come to drop them, as in a menu, no more than
 * so many wait. Used on the thread the game draws on.
 *
 * @param <K> a panel, told apart from another by its equality
 * @param <V> what is drawn of it
 */
final class FrameHandOvers<K, V> {
    /** The most panels whose hand-overs wait at once. */
    private final int most;
    /** What waits to be drawn, a panel's last hand-over in this frame, in the order the panels were first handed. */
    private final Map<K, V> waiting = new LinkedHashMap<>();

    FrameHandOvers(int most) {
        this.most = most;
    }

    /** A frame begins: whatever was handed over in the one before and not drawn is dropped. */
    void newFrame() {
        waiting.clear();
    }

    /** Hands over a panel to be drawn at the frame's moment, in place of whatever it was handed over as before. */
    void handOver(K panel, V drawn) {
        if (waiting.size() >= most && !waiting.containsKey(panel)) {
            waiting.clear();
        }
        waiting.put(panel, drawn);
    }

    /** What was handed over in this frame and not drawn yet, to draw now, none kept. */
    List<V> take() {
        List<V> taken = List.copyOf(waiting.values());
        waiting.clear();
        return taken;
    }
}

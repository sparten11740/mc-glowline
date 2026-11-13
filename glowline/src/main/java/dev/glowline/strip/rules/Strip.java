package dev.glowline.strip.rules;

import java.util.ArrayList;
import java.util.List;

/**
 * A strip as it lies in its block: its path, and at each end whether it goes on round the outside of what it lies on
 * into the strip there, where its bar reaches a little past its block to fill that corner.
 */
public record Strip(StripPath path, boolean wrapsFirst, boolean wrapsSecond) {
    /** The ends at which it fills a corner. */
    public List<StripPath.End> wraps() {
        List<StripPath.End> wraps = new ArrayList<>();
        if (wrapsFirst) {
            wraps.add(path.first());
        }
        if (wrapsSecond) {
            wraps.add(path.second());
        }
        return wraps;
    }
}

package dev.glowline.strip;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.world.level.Level;

/**
 * On a client, how many times which block lights a strip has changed in each level, as the strips' block entities
 * arrive, change and leave telling it: so what a controller's client draws walks its runs again once the strips it
 * lights may have changed, a panel placed beside strips being told it lights them only a moment after it is placed.
 */
final class StripOwners {
    /** How many times which block lights a strip has changed in each level a client has. */
    private static final Map<Level, Integer> CHANGES = new WeakHashMap<>();

    private StripOwners() {
    }

    /** How many times which block lights a strip has changed in a level a client has, told by a count. */
    static int changes(Level level) {
        return CHANGES.getOrDefault(level, 0);
    }

    /** On a client, a strip arrived, left or is now lit by another block or none. */
    static void changed(Level level) {
        CHANGES.merge(level, 1, Integer::sum);
    }
}

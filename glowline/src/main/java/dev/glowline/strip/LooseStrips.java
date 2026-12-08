package dev.glowline.strip;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * The strips nothing lights in a level a client has (docs/plan.md 4.6): strips laid with nothing beside them that
 * lights them in a color or a look of its own, glowing full in the color they were laid in, but not a strip that is
 * its own redstone indicator, which follows its signal alone. A client keeps them as their block entities arrive,
 * change and leave, as it does the strips carrying chevrons ({@link StripChevrons}), with the color each was laid in,
 * and counts each change, one joining or leaving them or changing color, so what draws their light walks them into
 * runs again only once they have changed.
 */
final class LooseStrips {
    /** The strips nothing lights in each level a client has, with their colors, as their block entities tell it. */
    private static final Map<Level, Map<BlockPos, StripColor>> LOOSE = new WeakHashMap<>();
    /** How many times the strips nothing lights have changed in each level a client has. */
    private static final Map<Level, Integer> CHANGES = new WeakHashMap<>();

    private LooseStrips() {
    }

    /** The strips nothing lights in a level a client has, as it knows them now: a copy. */
    static Set<BlockPos> in(Level level) {
        return Set.copyOf(LOOSE.getOrDefault(level, Map.of()).keySet());
    }

    /** How many times the strips nothing lights have changed in a level a client has, told by a count. */
    static int changes(Level level) {
        return CHANGES.getOrDefault(level, 0);
    }

    /** On a client, a strip's block entity arrived, changed or left: whether nothing lights it now, and its color. */
    static void noted(Level level, BlockPos strip, boolean loose, StripColor color) {
        Map<BlockPos, StripColor> known = LOOSE.computeIfAbsent(level, any -> new HashMap<>());
        StripColor was = loose ? known.put(strip.immutable(), color) : known.remove(strip);
        if (loose ? !color.equals(was) : was != null) {
            CHANGES.merge(level, 1, Integer::sum);
        }
    }
}

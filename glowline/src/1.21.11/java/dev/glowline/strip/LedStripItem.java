package dev.glowline.strip;

import net.minecraft.world.level.block.Block;

/**
 * An LED strip's item, one for each color (see {@link Strips}), laying strips of either kind in its color; from
 * 1.21.2 an item is named for itself unless told otherwise, so for its color.
 */
public final class LedStripItem extends StripItem {
    public LedStripItem(Block block, Properties properties) {
        super(block, properties);
    }
}

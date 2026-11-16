package dev.glowline.strip;

import net.minecraft.world.level.block.Block;

/**
 * An LED strip's item, one for each colour (see {@link Strips}), laying strips of either kind in its colour; from
 * 1.21.2 an item is named for itself unless told otherwise, so for its colour.
 */
public final class LedStripItem extends StripItem {
    public LedStripItem(Block block, Properties properties) {
        super(block, properties);
    }
}

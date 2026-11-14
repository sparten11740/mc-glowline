package dev.glowline.strip;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/**
 * An LED strip's item, one for each colour (see {@link Strips}), laying the strip block in its colour; from 1.21.2 an
 * item is named for itself unless told otherwise, so for its colour.
 */
public final class LedStripItem extends BlockItem {
    public LedStripItem(Block block, Properties properties) {
        super(block, properties);
    }
}

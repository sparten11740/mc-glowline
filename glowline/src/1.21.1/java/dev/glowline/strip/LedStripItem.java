package dev.glowline.strip;

import net.minecraft.world.level.block.Block;

/**
 * An LED strip's item, one for each colour (see {@link Strips}), laying strips of either kind in its colour. Up to
 * 1.21.1 a block's item takes the block's name, so this one names itself, for its colour.
 */
public final class LedStripItem extends StripItem {
    public LedStripItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public String getDescriptionId() {
        return getOrCreateDescriptionId();
    }
}

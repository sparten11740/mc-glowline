package dev.glowline.strip;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/**
 * An LED strip's item, as it is on every Minecraft version: it places a strip of whichever kind a click lays, where
 * the click lands, or past the free end of a corner strip it lands on, so a cove is laid on by clicking ahead along it
 * (see {@link StripBehaviour#placing}); and where the space a click would lay it in is taken, it is refused as a strip
 * nothing holds is, with a thunk and a puff of smoke. Each version's {@link LedStripItem} adds only how its version
 * names it.
 */
public abstract class StripItem extends BlockItem {
    protected StripItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** Places the strip, or, its space taken, refuses it with a thunk and a puff of smoke. */
    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (!context.canPlace()) {
            StripBehaviour.taken(context);
        }
        return super.place(context);
    }

    /** Where a click places the strip: past a corner strip's free end, where it lands on one. */
    @Override
    public BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        return StripBehaviour.placing(context);
    }
}

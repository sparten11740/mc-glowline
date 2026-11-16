package dev.glowline.strip;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

/**
 * An LED strip's item, as it is on every Minecraft version: it places a strip of whichever kind a click lays, where
 * the click lands, or past the free end of a corner strip it lands on, where the block there is free, so a cove is laid
 * on by clicking ahead along it (see {@link StripBehaviour#placing}); and where the space a click would lay it in is
 * taken, it is refused as a strip nothing holds is, with a thunk and a puff of smoke. Each version's
 * {@link LedStripItem} adds only how its version names it.
 */
public abstract class StripItem extends BlockItem {
    protected StripItem(Block block, Properties properties) {
        super(block, properties);
    }

    /**
     * Used on a block, it places a strip as its block's item does, but a placing it is handed whole, such as a strip
     * laid on a floor for a player ({@link StripLights#onFloor}), reaches {@link #place} as it was handed, not as a
     * fresh one the game makes from it, which would forget the way that strip is to run.
     */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        return context instanceof BlockPlaceContext placing ? place(placing) : super.useOn(context);
    }

    /**
     * Places the strip where the click lays it, past a corner strip's free end where it lands on one, or, the space
     * there taken, refuses it with a thunk and a puff of smoke: where it lays is found first, so a click past a corner
     * strip's end is never refused for the block beside the corner strip it landed on.
     */
    @Override
    public InteractionResult place(BlockPlaceContext context) {
        BlockPlaceContext placing = StripBehaviour.placing(context);
        if (!placing.canPlace()) {
            StripBehaviour.taken(placing);
        }
        return super.place(placing);
    }
}

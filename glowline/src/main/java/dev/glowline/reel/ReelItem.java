package dev.glowline.reel;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * The light reel's item (see {@link Reeling}), what it does the same on every Minecraft version: it glints while it
 * lays. Each version's {@link LightReelItem} adds its use and its ticks in that version's signatures.
 */
public abstract class ReelItem extends Item {
    protected ReelItem(Properties properties) {
        super(properties);
    }

    /** It glints while it lays, so its player sees it is on. */
    @Override
    public boolean isFoil(ItemStack stack) {
        return Reeling.laying(stack) || super.isFoil(stack);
    }
}

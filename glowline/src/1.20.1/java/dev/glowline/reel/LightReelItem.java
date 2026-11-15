package dev.glowline.reel;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The light reel's item in the signatures of Minecraft 1.20.1 and 1.21.1, handing its use and its ticks to
 * {@link Reeling}: a use answers with a held stack, and an inventory's tick comes on both sides with the slot it is in.
 */
public final class LightReelItem extends ReelItem {
    public LightReelItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        Reeling.used(level, player, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (level instanceof ServerLevel server) {
            Reeling.ticked(server, holder, stack);
        }
    }
}

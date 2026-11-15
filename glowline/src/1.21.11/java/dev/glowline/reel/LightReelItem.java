package dev.glowline.reel;

import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The light reel's item in the signatures of Minecraft from 1.21.11, handing its use and its ticks to {@link Reeling}:
 * a use answers with a result alone, and an inventory's tick comes on the server only, with the equipment slot it is
 * in.
 */
public final class LightReelItem extends ReelItem {
    public LightReelItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        Reeling.used(level, player, hand);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity holder, @Nullable EquipmentSlot slot) {
        Reeling.ticked(level, holder, stack);
    }
}

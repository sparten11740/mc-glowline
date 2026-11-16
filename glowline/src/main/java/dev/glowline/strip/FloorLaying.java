package dev.glowline.strip;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A strip's item laying a strip on the floor of a block for a player, by something that lays strips for them (see
 * {@link StripLights#onFloor}): clicked on the middle of that floor, as their hand would click it, but laying a strip
 * on the floor alone, never a corner strip, and running the way given where it has nothing to join, rather than the
 * way the player looks.
 */
final class FloorLaying extends BlockPlaceContext {
    /** The way the strip runs where it has nothing to join. */
    private final Direction running;

    FloorLaying(Level level, Player player, ItemStack strips, BlockPos at, Direction running) {
        super(level, player, InteractionHand.MAIN_HAND, strips,
            new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false));
        this.running = running;
    }

    /** The way the strip runs where it has nothing to join: the way given, not the way the player looks. */
    @Override
    public Direction getHorizontalDirection() {
        return running;
    }
}

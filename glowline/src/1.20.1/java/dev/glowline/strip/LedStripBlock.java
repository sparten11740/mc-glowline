package dev.glowline.strip;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The LED strip as a block in Minecraft 1.20.1's terms: what {@link StripBlock} is on every version, with the
 * overrides whose signatures are these versions' own, each handing the work to {@link StripBehaviour}. The corner
 * strip's block extends it, lying otherwise ({@link CornerStripBlock}).
 */
@SuppressWarnings("deprecation")
public class LedStripBlock extends StripBlock {
    public LedStripBlock(Properties properties) {
        super(properties);
    }

    /** What held it gone, it goes, as a torch on a wall does; under water, the water flows on. */
    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level,
        BlockPos pos, BlockPos neighbourPos) {
        if (state.getValue(StripStates.WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return StripBehaviour.updated(level, pos, state);
    }

    /** A neighbour changed: an indicator glows anew by its holder's power (see {@link StripBehaviour}). */
    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
        boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        StripBehaviour.neighbourChanged(level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!now.is(this)) {
            StripBehaviour.removed(level, pos);
        }
    }

    /** Shears used on it cut or mend a joint, and a dye colours it (see {@link StripBehaviour#usedOn}). */
    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
        BlockHitResult hit) {
        boolean used = StripBehaviour.usedOn(level, pos, state, player, player.getItemInHand(hand),
            hit.getLocation());
        return used ? InteractionResult.sidedSuccess(level.isClientSide()) : InteractionResult.PASS;
    }

    /** Middle-clicked, it gives the item of its colour. */
    @Override
    public ItemStack getCloneItemStack(BlockGetter level, BlockPos pos, BlockState state) {
        return StripBehaviour.picked(level, pos);
    }
}

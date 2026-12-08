package dev.glowline.strip;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The LED strip as a block in Minecraft 1.21.1's terms: what {@link StripBlock} is on every version, with the
 * overrides whose signatures are these versions' own, each handing the work to {@link StripBehavior}. The corner
 * strip's block extends it, lying otherwise ({@link CornerStripBlock}).
 */
public class LedStripBlock extends StripBlock {
    private static final MapCodec<LedStripBlock> CODEC = simpleCodec(LedStripBlock::new);

    public LedStripBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<LedStripBlock> codec() {
        return CODEC;
    }

    /** What held it gone, it goes, as a torch on a wall does; under water, the water flows on. */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
        BlockPos pos, BlockPos neighborPos) {
        if (state.getValue(StripStates.WATERLOGGED)) {
            level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return StripBehavior.updated(level, pos, state);
    }

    /** A neighbor changed: an indicator glows anew by its holder's power (see {@link StripBehavior}). */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from,
        boolean moving) {
        super.neighborChanged(state, level, pos, block, from, moving);
        StripBehavior.neighborChanged(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        super.onRemove(state, level, pos, now, moved);
        if (!now.is(this)) {
            StripBehavior.removed(level, pos);
        }
    }

    /** Shears used on it cut or mend a joint, and a dye colors it (see {@link StripBehavior#usedOn}). */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
        Player player, InteractionHand hand, BlockHitResult hit) {
        boolean used = StripBehavior.usedOn(level, pos, state, player, stack, hit.getLocation());
        return used ? ItemInteractionResult.sidedSuccess(level.isClientSide())
            : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    /** Middle-clicked, it gives the item of its color. */
    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return StripBehavior.picked(level, pos);
    }
}

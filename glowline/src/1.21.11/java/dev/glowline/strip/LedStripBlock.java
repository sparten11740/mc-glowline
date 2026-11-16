package dev.glowline.strip;

//? if <26.3
import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;

/**
 * The LED strip as a block in the terms of Minecraft 1.21.11 to 26.x: what {@link StripBlock} is on every version,
 * with the overrides whose signatures are these versions' own, each handing the work to {@link StripBehaviour}. The
 * corner strip's block extends it, lying otherwise ({@link CornerStripBlock}).
 */
public class LedStripBlock extends StripBlock {
    //? if <26.3
    private static final MapCodec<LedStripBlock> CODEC = simpleCodec(LedStripBlock::new);

    public LedStripBlock(Properties properties) {
        super(properties);
    }

    //? if <26.3 {
    @Override
    protected MapCodec<LedStripBlock> codec() {
        return CODEC;
    }
    //?}

    /** What held it gone, it goes, as a torch on a wall does; under water, the water flows on. */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
        Direction direction, BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
        if (state.getValue(StripStates.WATERLOGGED)) {
            ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return StripBehaviour.updated(level, pos, state);
    }

    /** A neighbour changed: an indicator glows anew by its holder's power (see {@link StripBehaviour}). */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
        @Nullable Orientation orientation, boolean moving) {
        super.neighborChanged(state, level, pos, block, orientation, moving);
        StripBehaviour.neighbourChanged(level, pos);
    }

    /**
     * Gone, but not merely changed, as a strip whose glow is set is (see {@link StripLights}): broken, burnt, pushed or
     * replaced with block updates. Commands that skip block updates (since 1.21.5, {@code /setblock} and {@code /fill}
     * by default) skip this as they skip every vanilla block's side effects.
     */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        if (!(level.getBlockState(pos).getBlock() instanceof StripBlock)) {
            StripBehaviour.removed(level, pos);
        }
    }

    /** Shears used on it cut or mend a joint, and a dye colours it (see {@link StripBehaviour#usedOn}). */
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
        Player player, InteractionHand hand, BlockHitResult hit) {
        boolean used = StripBehaviour.usedOn(level, pos, state, player, stack, hit.getLocation());
        return used ? InteractionResult.SUCCESS : InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    /** Middle-clicked, it gives the item of its colour. */
    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return StripBehaviour.picked(level, pos);
    }
}

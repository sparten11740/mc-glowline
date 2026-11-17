package dev.glowline.controller;

import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The wide LED Panel's item (docs/plan.md 4.3, decision 14), made from two panels: placed, a panel two blocks wide,
 * its left half where it is placed and its right half beside it, to the right as one facing its face sees it, where
 * both fit and something holds both. It is never the panel block's own item, so a single panel picks and drops as
 * itself.
 */
public final class WidePanelItem extends BlockItem {
    public WidePanelItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** Not the panel block's item: the single panel's item stays that, for picking and dropping. */
    @Override
    public void registerBlocks(Map<Block, Item> items, Item item) {
    }

    //? if <1.21.2 {
    /** Named as itself, not as the panel block, as items placing a block are up to 1.21.1. */
    @Override
    public String getDescriptionId() {
        return getOrCreateDescriptionId();
    }
    //?}

    /** The left half where it is placed, if the right half fits beside it and something holds it there too. */
    @Nullable
    @Override
    protected BlockState getPlacementState(BlockPlaceContext context) {
        BlockState single = super.getPlacementState(context);
        if (single == null) {
            return null;
        }
        BlockState left = single.setValue(PanelBlock.PART, PanelPart.LEFT);
        BlockPos beside = PanelBlock.partner(left, context.getClickedPos());
        Level level = context.getLevel();
        boolean fits = level.getBlockState(beside).canBeReplaced()
            && left.setValue(PanelBlock.PART, PanelPart.RIGHT).canSurvive(level, beside);
        return fits ? left : null;
    }

    /** Places the left half, and then the right half beside it, under water if water is there. */
    @Override
    protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
        if (!super.placeBlock(context, state)) {
            return false;
        }
        Level level = context.getLevel();
        BlockPos beside = PanelBlock.partner(state, context.getClickedPos());
        return level.setBlock(beside, PanelBlock.inWaterAt(state.setValue(PanelBlock.PART, PanelPart.RIGHT), level,
            beside), Block.UPDATE_ALL);
    }
}

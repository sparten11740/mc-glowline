package dev.glowline.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A controller's block entity, saving it in Minecraft 1.20.1's terms: every part a string under its key (see
 * {@link PanelBlockEntity#saved}).
 */
public final class LedPanelBlockEntity extends PanelBlockEntity {
    public LedPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Controllers.blockEntityType(), pos, state);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        load(tag::getString);
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        saved().forEach(tag::putString);
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }

    /**
     * The box the game culls its renderer by, where the loader asks the block entity for one, as Forge 1.20.1 does (its
     * default is the block's collision box; the game's own loop never asks): round everything its renderer draws.
     */
    public AABB getRenderBoundingBox() {
        return drawnBounds();
    }
}

package dev.glowline.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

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
}

package dev.glowline.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A controller's block entity, saving it in Minecraft 1.21.1's terms: every part a string under its key (see
 * {@link PanelBlockEntity#saved}).
 */
public final class LedPanelBlockEntity extends PanelBlockEntity {
    public LedPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Controllers.blockEntityType(), pos, state);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        load(tag::getString);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saved().forEach(tag::putString);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}

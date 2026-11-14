package dev.glowline.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A controller's block entity, saving it in the terms of Minecraft 1.21.11 to 26.x, every part a string under its key
 * (see {@link PanelBlockEntity#saved}), and handing its strips back as its block goes.
 */
public final class LedPanelBlockEntity extends PanelBlockEntity {
    public LedPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Controllers.blockEntityType(), pos, state);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        load(key -> input.getStringOr(key, ""));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        saved().forEach(output::putString);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    /** Its block gone from the world, not merely unloaded, it hands its strips back. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level != null && !level.isClientSide()) {
            gone(level);
        }
    }
}

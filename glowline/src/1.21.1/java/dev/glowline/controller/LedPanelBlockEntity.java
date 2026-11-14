package dev.glowline.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** A controller's block entity, saving its setting in Minecraft 1.21.1's terms (see {@link PanelBlockEntity}). */
public final class LedPanelBlockEntity extends PanelBlockEntity {
    public LedPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Controllers.blockEntityType(), pos, state);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        load(tag.getString(COLOUR), tag.getString(GLOW), tag.getString(MODE), tag.getString(PAGE),
            tag.contains(PLACED) ? tag.getLong(PLACED) : Long.MAX_VALUE, tag.getString(STATUS), tag.getBoolean(CALM));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString(COLOUR, setting().colourName());
        tag.putString(GLOW, setting().glow().getSerializedName());
        tag.putString(MODE, setting().modeName());
        tag.putString(PAGE, pageName());
        tag.putLong(PLACED, placedTime());
        tag.putString(STATUS, statusName());
        tag.putBoolean(CALM, calmWorldToSend());
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}

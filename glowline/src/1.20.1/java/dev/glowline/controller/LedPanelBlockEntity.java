package dev.glowline.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** A controller's block entity, saving its setting in Minecraft 1.20.1's terms (see {@link PanelBlockEntity}). */
public final class LedPanelBlockEntity extends PanelBlockEntity {
    public LedPanelBlockEntity(BlockPos pos, BlockState state) {
        super(Controllers.blockEntityType(), pos, state);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        load(tag.getString(COLOUR), tag.getString(GLOW), tag.getString(MODE), tag.getString(PAGE),
            tag.contains(PLACED) ? tag.getLong(PLACED) : Long.MAX_VALUE, tag.getString(STATUS), tag.getBoolean(CALM));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString(COLOUR, setting().colourName());
        tag.putString(GLOW, setting().glow().getSerializedName());
        tag.putString(MODE, setting().modeName());
        tag.putString(PAGE, pageName());
        tag.putLong(PLACED, placedTime());
        tag.putString(STATUS, statusName());
        tag.putBoolean(CALM, calmWorldToSend());
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }
}

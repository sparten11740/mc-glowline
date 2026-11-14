package dev.glowline.strip;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** A strip's block entity, saving its colour in Minecraft 1.21.1's terms (see {@link StripBlockEntity}). */
public final class LedStripBlockEntity extends StripBlockEntity {
    public LedStripBlockEntity(BlockPos pos, BlockState state) {
        super(Strips.blockEntityType(), pos, state);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadColour(tag.getString(COLOUR));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString(COLOUR, colour().name());
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}

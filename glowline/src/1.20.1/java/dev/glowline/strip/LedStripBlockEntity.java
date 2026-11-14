package dev.glowline.strip;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/** A strip's block entity, saving its colour in Minecraft 1.20.1's terms (see {@link StripBlockEntity}). */
public final class LedStripBlockEntity extends StripBlockEntity {
    public LedStripBlockEntity(BlockPos pos, BlockState state) {
        super(Strips.blockEntityType(), pos, state);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        loadColour(tag.getString(COLOUR));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString(COLOUR, colour().name());
    }

    @Override
    public CompoundTag getUpdateTag() {
        return saveWithoutMetadata();
    }
}

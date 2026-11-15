package dev.glowline.strip;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A strip's block entity, saving its colour, and sending clients the colour it shows, in Minecraft 1.20.1's terms
 * (see {@link StripBlockEntity}).
 */
public final class LedStripBlockEntity extends StripBlockEntity {
    public LedStripBlockEntity(BlockPos pos, BlockState state) {
        super(Strips.blockEntityType(), pos, state);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        loadIndicator(tag.getBoolean(INDICATOR));
        loadChevron(tag.getString(CHEVRON));
        loadColours(tag.getString(COLOUR), tag.getString(SHOWN), tag.getString(LIT_BY));
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putString(COLOUR, colour().name());
        tag.putBoolean(INDICATOR, indicator());
        if (!chevronName().isEmpty()) {
            tag.putString(CHEVRON, chevronName());
        }
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = saveWithoutMetadata();
        tag.putString(SHOWN, shownName());
        tag.putString(LIT_BY, litByName());
        return tag;
    }
}

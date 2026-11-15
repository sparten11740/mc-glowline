package dev.glowline.strip;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A strip's block entity, saving its colour, and sending clients the colour it shows, in the terms of Minecraft
 * 1.21.11 to 26.x (see {@link StripBlockEntity}).
 */
public final class LedStripBlockEntity extends StripBlockEntity {
    public LedStripBlockEntity(BlockPos pos, BlockState state) {
        super(Strips.blockEntityType(), pos, state);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        loadIndicator(input.getBooleanOr(INDICATOR, false));
        loadChevron(input.getStringOr(CHEVRON, ""));
        loadColours(input.getStringOr(COLOUR, ""), input.getStringOr(SHOWN, ""), input.getStringOr(LIT_BY, ""));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putString(COLOUR, colour().name());
        output.putBoolean(INDICATOR, indicator());
        if (!chevronName().isEmpty()) {
            output.putString(CHEVRON, chevronName());
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveWithoutMetadata(registries);
        tag.putString(SHOWN, shownName());
        tag.putString(LIT_BY, litByName());
        return tag;
    }
}

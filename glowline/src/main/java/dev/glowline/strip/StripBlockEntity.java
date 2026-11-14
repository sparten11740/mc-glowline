package dev.glowline.strip;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a strip keeps beside its block state: its colour, the same on every Minecraft version. Each version's
 * {@link LedStripBlockEntity} only saves and loads it in that version's terms, under {@link #COLOUR} by the colour's
 * name. Clients are sent it with the chunk and whenever it changes, and draw the strip anew in it.
 */
public abstract class StripBlockEntity extends BlockEntity {
    /** The key a strip's colour is saved under, by its name; saved worlds hold it, so it never changes. */
    protected static final String COLOUR = "colour";

    private StripColour colour = StripColours.WARM_WHITE;

    protected StripBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Its colour. */
    public StripColour colour() {
        return colour;
    }

    /** The colour of a strip's block entity; warm white for any other, or none. */
    public static StripColour colourOf(@Nullable BlockEntity entity) {
        return entity instanceof StripBlockEntity strip ? strip.colour : StripColours.WARM_WHITE;
    }

    /** Sets its colour: saved with its chunk, sent to clients from a server, and drawn anew where it is seen. */
    public void setColour(StripColour colour) {
        this.colour = colour;
        setChanged();
        Level level = getLevel();
        if (level != null) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Takes its colour from its saved name, as a save or an update from the server gives it, and draws it anew. */
    protected void loadColour(String name) {
        colour = StripColours.named(name);
        Level level = getLevel();
        if (level != null && level.isClientSide()) {
            level.setBlocksDirty(getBlockPos(), getBlockState(), getBlockState());
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

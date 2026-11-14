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
 * What a strip keeps beside its block state, the same on every Minecraft version: its colour, the one it was laid in;
 * and the colour it shows in its place while something lights it so, such as a controller (see {@link StripLights}),
 * which is not saved, since that sets it again once it loads. Each version's {@link LedStripBlockEntity} only saves and
 * loads them in that version's terms: the colour under {@link #COLOUR} by its name, and the colour shown, in what a
 * client is sent alone, under {@link #SHOWN}. Clients are sent both with the chunk and whenever either changes, and
 * draw the strip anew.
 */
public abstract class StripBlockEntity extends BlockEntity {
    /** The key a strip's colour is saved under, by its name; saved worlds hold it, so it never changes. */
    protected static final String COLOUR = "colour";
    /**
     * How a client is told to draw a strip anew once its colours change though its block state did not: as a block
     * changed, which marks its section to be built again in its turn, as asking that the blocks be redrawn would not
     * where their state stays the same.
     */
    private static final int REDRAW = Block.UPDATE_CLIENTS;
    /** The key whether a strip is its own indicator is saved under (see {@link #indicator}); saved worlds hold it. */
    protected static final String INDICATOR = "indicator";
    /** The key the colour a strip shows in place of its own is sent to clients under, by its name; none for its own. */
    protected static final String SHOWN = "shown";

    private StripColour colour = StripColours.WARM_WHITE;
    @Nullable
    private StripColour shown;
    private boolean indicator;

    protected StripBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Its colour. */
    public StripColour colour() {
        return colour;
    }

    /**
     * Whether it is its own indicator (docs/plan.md 5): redstone dust used on it makes it glow only while the block it
     * lies on is powered, as bright as the signal, whatever lights it.
     */
    public boolean indicator() {
        return indicator;
    }

    /** Makes it its own indicator, or not: saved, and sent to clients. */
    void setIndicator(boolean on) {
        indicator = on;
        setChanged();
        Level level = getLevel();
        if (level != null) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Takes whether it is its own indicator from a save or an update. */
    protected void loadIndicator(boolean on) {
        indicator = on;
    }

    /** The colour it shows: the one something lights it in, else its own. */
    public StripColour shownColour() {
        return shown == null ? colour : shown;
    }

    /** The colour a strip's block entity shows; warm white for any other, or none. */
    public static StripColour shownOf(@Nullable BlockEntity entity) {
        return entity instanceof StripBlockEntity strip ? strip.shownColour() : StripColours.WARM_WHITE;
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

    /**
     * Shows a colour in place of its own, or (nothing) its own again, as {@link StripLights#show} asks: sent to
     * clients, which draw it anew, where it changes.
     */
    void show(@Nullable StripColour colour) {
        if (!java.util.Objects.equals(shown, colour)) {
            shown = colour;
            Level level = getLevel();
            if (level != null) {
                level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    /** The name of the colour it shows in place of its own, for a client; empty while it shows its own. */
    protected String shownName() {
        return shown == null ? "" : shown.name();
    }

    /**
     * Takes its colour, and the colour it shows in place of it, from their names, as a save (which has no colour shown)
     * or an update from the server gives them, and draws it anew.
     */
    protected void loadColours(String colourName, String shownName) {
        colour = StripColours.named(colourName);
        shown = shownName.isEmpty() ? null : StripColours.named(shownName);
        Level level = getLevel();
        if (level != null && level.isClientSide()) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), REDRAW);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

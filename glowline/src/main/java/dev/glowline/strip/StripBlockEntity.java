package dev.glowline.strip;

import dev.glowline.strip.rules.StripPath;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a strip keeps beside its block state, the same on every Minecraft version: its color, the one it was laid in;
 * and the color it shows in its place while something lights it so, such as a controller (see {@link StripLights}),
 * with where that is, neither saved, since whatever lights it sets them again once it loads. Each version's
 * {@link LedStripBlockEntity} only saves and loads them in that version's terms: the color under {@link #COLOR} by
 * its name, and in what a client is sent alone, the color shown under {@link #SHOWN} and what lights it under
 * {@link #LIT_BY}. Clients are sent them with the chunk and whenever they change, and draw the strip anew.
 */
public abstract class StripBlockEntity extends BlockEntity {
    /**
     * The key a strip's color is saved under, by its name, in the British spelling Glowline used until 8 Dec 2026;
     * saved worlds hold it, so it never changes.
     */
    protected static final String COLOR = "colour";
    /** The key whether a strip is its own indicator is saved under (see {@link #indicator}); saved worlds hold it. */
    protected static final String INDICATOR = "indicator";
    /** The key the color a strip shows in place of its own is sent to clients under, by its name; none for its own. */
    protected static final String SHOWN = "shown";
    /** The key the block lighting a strip is sent to clients under, as its packed position; empty for none. */
    protected static final String LIT_BY = "lit_by";
    /**
     * The key the end of its path a strip's chevron points to is saved under, by its name ("down:north"), and only
     * where it has one; saved worlds hold it, so it never changes.
     */
    protected static final String CHEVRON = "chevron";

    private StripColor color = StripColors.WARM_WHITE;
    @Nullable
    private StripColor shown;
    @Nullable
    private BlockPos litBy;
    /** On a client, what lights it as last counted for the controllers' clients (see {@link StripOwners}). */
    @Nullable
    private BlockPos toldLitBy;
    private boolean indicator;
    /** The end of its path its chevron points to, back along a light reel's trail (see {@link StripChevrons}). */
    @Nullable
    private StripPath.End chevron;

    protected StripBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Its color. */
    public StripColor color() {
        return color;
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
        tellClients();
    }

    /** Takes whether it is its own indicator from a save or an update. */
    protected void loadIndicator(boolean on) {
        indicator = on;
        noteLighting();
    }

    /** The end of its path its chevron points to; nothing for a strip with none. */
    @Nullable
    public StripPath.End chevron() {
        return chevron;
    }

    /** Gives it a chevron pointing to an end of its path: saved, and sent to clients, which draw it. */
    void setChevron(StripPath.End end) {
        chevron = end;
        setChanged();
        tellClients();
    }

    /** Takes its chevron from a save or an update, by its end's name: none for an empty or an unknown one. */
    protected void loadChevron(String name) {
        try {
            chevron = name.isEmpty() ? null : StripPath.End.parse(name);
        } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException unknown) {
            chevron = null;
        }
        noteChevron();
    }

    /** The name of the end its chevron points to, for a save; empty for none. */
    protected String chevronName() {
        return chevron == null ? "" : chevron.toString();
    }

    /** On a client, has the strips with chevrons know whether it is one of them, as it arrives or changes. */
    private void noteChevron() {
        Level level = getLevel();
        if (level != null && level.isClientSide()) {
            StripChevrons.noted(level, getBlockPos(), chevron != null && !isRemoved());
        }
    }

    /**
     * On a client, as it arrives, changes or leaves: has the strips nothing lights know whether it is one of them,
     * nothing lighting it and it not its own indicator (see {@link LooseStrips}); and counts a change of what lights
     * it, itself arriving or leaving among them, for the controllers' clients to walk their runs again (see
     * {@link StripOwners}).
     */
    private void noteLighting() {
        Level level = getLevel();
        if (level == null || !level.isClientSide()) {
            return;
        }
        LooseStrips.noted(level, getBlockPos(), litBy == null && !indicator && !isRemoved(), color);
        BlockPos lighting = isRemoved() ? null : litBy;
        if (!Objects.equals(toldLitBy, lighting)) {
            toldLitBy = lighting;
            StripOwners.changed(level);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        noteChevron();
        noteLighting();
    }

    @Override
    public void clearRemoved() {
        super.clearRemoved();
        noteChevron();
        noteLighting();
    }

    /**
     * What it keeps that stays with its strip as the strip's block changes kind, as a strip becomes a junction or a
     * junction a strip again (docs/plan.md 3): its color, the color it shows and what lights it so, whether it is its
     * own indicator, and its chevron.
     */
    public record Kept(StripColor color, @Nullable StripColor shown, @Nullable BlockPos litBy, boolean indicator,
        @Nullable StripPath.End chevron) {
    }

    /** What it keeps that goes with its strip into a block of another kind. */
    Kept kept() {
        return new Kept(color, shown, litBy, indicator, chevron);
    }

    /** Takes what its strip kept in its block of another kind: saved, and sent to clients. */
    void keep(Kept kept) {
        color = kept.color();
        shown = kept.shown();
        litBy = kept.litBy();
        indicator = kept.indicator();
        chevron = kept.chevron();
        setChanged();
        noteChevron();
        noteLighting();
        tellClients();
    }

    /** The color it shows: the one something lights it in, else its own. */
    public StripColor shownColor() {
        return shown == null ? color : shown;
    }

    /** The color a strip's block entity shows; warm white for any other, or none. */
    public static StripColor shownOf(@Nullable BlockEntity entity) {
        return entity instanceof StripBlockEntity strip ? strip.shownColor() : StripColors.WARM_WHITE;
    }

    /** The color of a strip's block entity; warm white for any other, or none. */
    public static StripColor colorOf(@Nullable BlockEntity entity) {
        return entity instanceof StripBlockEntity strip ? strip.color : StripColors.WARM_WHITE;
    }

    /** Sets its color: saved with its chunk, sent to clients from a server, and drawn anew where it is seen. */
    public void setColor(StripColor color) {
        this.color = color;
        setChanged();
        tellClients();
    }

    /** Where the block lighting it is, as {@link StripLights#show} was told; nothing while nothing lights it. */
    @Nullable
    public BlockPos litBy() {
        return litBy;
    }

    /**
     * Shows a color in place of its own, lit so by a block, or (nothing) its own again, as {@link StripLights#show}
     * asks: sent to clients, which draw it anew, where either changes.
     */
    void show(@Nullable StripColor color, @Nullable BlockPos by) {
        if (!Objects.equals(shown, color) || !Objects.equals(litBy, by)) {
            shown = color;
            litBy = by == null ? null : by.immutable();
            tellClients();
        }
    }

    /** The name of the color it shows in place of its own, for a client; empty while it shows its own. */
    protected String shownName() {
        return shown == null ? "" : shown.name();
    }

    /** Where the block lighting it is, packed, for a client; empty while nothing lights it. */
    protected String litByName() {
        return litBy == null ? "" : Long.toString(litBy.asLong());
    }

    /**
     * Takes its color, the color it shows in place of it and where the block lighting it so is, as a save (which has
     * neither of the last two) or an update from the server gives them, and draws it anew.
     */
    protected void loadColors(String colorName, String shownName, String litByName) {
        color = StripColors.named(colorName);
        shown = shownName.isEmpty() ? null : StripColors.named(shownName);
        litBy = position(litByName);
        Level level = getLevel();
        if (level != null && level.isClientSide()) {
            tellClients();
        }
        noteLighting();
    }

    /** A position as packed for a client, or nothing where not understood. */
    @Nullable
    private static BlockPos position(String packed) {
        try {
            return packed.isEmpty() ? null : BlockPos.of(Long.parseLong(packed));
        } catch (NumberFormatException notOne) {
            return null;
        }
    }

    /**
     * Sends clients what changed, from a server, or on a client draws the strip anew: told as a block changed, which
     * marks its section to be built again in its turn, as asking that the blocks be redrawn would not where their
     * state stays the same.
     */
    private void tellClients() {
        Level level = getLevel();
        if (level != null) {
            level.sendBlockUpdated(getBlockPos(), getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

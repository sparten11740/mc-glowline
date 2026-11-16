package dev.glowline.strip.rules;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * A world as it will be once strips change: those laid, turned, cut or mended so far, of one kind or either, over the
 * world as it is, as laying and the shears both ask of it.
 */
final class Overlay<L extends Laid> implements StripWorld {
    private final StripWorld under;
    /** The strips laid or turned, in the order they were, a strip laid first. */
    final Map<BlockPos, L> laid = new LinkedHashMap<>();

    Overlay(StripWorld under) {
        this.under = under;
    }

    void put(BlockPos pos, L strip) {
        laid.put(pos.immutable(), strip);
    }

    @Nullable
    @Override
    public Laid laidAt(BlockPos pos) {
        L strip = laid.get(pos);
        return strip != null ? strip : under.laidAt(pos);
    }

    @Override
    public boolean holds(BlockPos pos, Direction face) {
        return under.holds(pos, face);
    }
}

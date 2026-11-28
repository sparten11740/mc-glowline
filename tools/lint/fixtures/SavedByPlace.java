/** An enum saved and loaded by its place, and code using places that must pass. */
final class SavedByPlace {
    /** Each kind. */
    void each(net.minecraft.nbt.CompoundTag tag, Mode mode, net.minecraft.core.Direction a) {
        tag.putInt("mode", mode.ordinal());
        Mode loaded = Mode.values()[tag.getInt("mode")];
        net.minecraft.core.Direction.Axis third = net.minecraft.core.Direction.Axis.values()[2 - a.getAxis().ordinal()];
        String note = "putInt(x.ordinal())";
    }

    /** A mode. */
    enum Mode { ON, OFF }
}

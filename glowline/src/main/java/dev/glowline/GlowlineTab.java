package dev.glowline;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/**
 * Glowline's own creative menu tab, the same on every loader: titled Glowline, it lists every item the mod lists, in
 * the order they were listed, and shows as its icon the item a feature asked it to (the light reel's coil of lit
 * strip), or else the first listed. Each loader's platform makes the tab's builder its own way and registers the tab
 * under {@link #NAME}.
 */
public final class GlowlineTab {
    /** The tab's name under the mod's id. */
    public static final String NAME = Glowline.MOD_ID;

    private final List<Supplier<? extends ItemLike>> listed = new ArrayList<>();
    /** The item shown as the tab's icon, or nothing to show the first listed. */
    @Nullable
    private Supplier<? extends ItemLike> shownAsIcon;

    /** Lists an item in the tab, after those listed before it. */
    public void list(Supplier<? extends ItemLike> item) {
        listed.add(item);
    }

    /** Shows an item as the tab's icon, in place of the first listed. */
    public void showAsIcon(Supplier<? extends ItemLike> item) {
        shownAsIcon = item;
    }

    /** The tab, made from a loader's builder. */
    public CreativeModeTab build(CreativeModeTab.Builder builder) {
        return builder.title(Component.translatable("itemGroup." + Glowline.MOD_ID)).icon(this::icon)
            .displayItems((parameters, output) -> listed.forEach(item -> output.accept(item.get()))).build();
    }

    /** The item shown as the icon, else the first listed, or nothing before any is. */
    private ItemStack icon() {
        if (shownAsIcon != null) {
            return new ItemStack(shownAsIcon.get());
        }
        return listed.isEmpty() ? ItemStack.EMPTY : new ItemStack(listed.get(0).get());
    }
}

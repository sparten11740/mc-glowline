package dev.glowline.client;

//? if <1.21.4 {
import dev.glowline.mc.Mc;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * An item drawn by its inventory icon in a screen, as each loader's client half hands it to the game before 1.21.4
 * ({@link ClientPlatform#inventoryIcon}): its id, and its icon's model, as the generator names it
 * ({@code item/<name>_icon}, docs/plan.md 2.4).
 */
public final class ItemIcons {
    private ItemIcons() {
    }

    /** An item's id. */
    public static ResourceLocation id(Supplier<? extends Item> item) {
        return BuiltInRegistries.ITEM.getKey(item.get());
    }

    /** An item's inventory icon's model. */
    public static ResourceLocation icon(Supplier<? extends Item> item) {
        return Mc.id("item/" + id(item).getPath() + "_icon");
    }
}
//?}

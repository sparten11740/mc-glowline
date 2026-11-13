package dev.glowline;

import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * What Glowline asks of the loader it runs on: registering its blocks and items under its id, and listing them in the
 * creative menu. Each loader's half of the mod (in {@code dev.glowline.platform}) is one and hands itself to
 * {@link Glowline#init} as the loader starts the mod, so nothing else in the mod names a loader. Registration may come
 * later than asked, as NeoForge and Forge register when the game is ready, so each answer is a supplier of what is
 * registered.
 */
public interface Platform {
    /** The loader's name, as players know it. */
    String name();

    /** Registers a block by its name, made from fresh properties when the game registers blocks. */
    <T extends Block> Supplier<T> block(String name, Function<BlockBehaviour.Properties, T> factory,
        Supplier<BlockBehaviour.Properties> properties);

    /** Registers an item by its name, made from fresh properties when the game registers items. */
    <T extends Item> Supplier<T> item(String name, Function<Item.Properties, T> factory);

    /** Lists an item in one of the game's creative menu tabs. */
    void list(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item);
}

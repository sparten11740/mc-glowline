package dev.glowline;

import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * What Glowline asks of the loader it runs on: registering its blocks, block entities and items under its id, and what
 * it adds to another mod's registries, and listing the items in the creative menu. Each loader's half of the mod (in
 * {@code dev.glowline.platform}) is one and hands itself to {@link Glowline#init} as the loader starts the mod, so
 * nothing else in the mod names a loader. Registration may come later than asked, as NeoForge and Forge register when
 * the game is ready, so each answer is a supplier of what is registered.
 */
public interface Platform {
    /** The loader's name, as players know it. */
    String name();

    /** The folder the game keeps its mods' settings in. */
    java.nio.file.Path configDir();

    /** Whether a mod is loaded beside Glowline, by its id. */
    boolean isModLoaded(String modId);

    /** Registers a block by its name, made from fresh properties when the game registers blocks. */
    <T extends Block> Supplier<T> block(String name, Function<BlockBehaviour.Properties, T> factory,
        Supplier<BlockBehaviour.Properties> properties);

    /** Registers an item by its name, made from fresh properties when the game registers items. */
    <T extends Item> Supplier<T> item(String name, Function<Item.Properties, T> factory);

    /**
     * Registers a block entity type by its name, for the block given, its block entities made by the factory from
     * their position and block state, when the game registers them.
     */
    <T extends BlockEntity> Supplier<BlockEntityType<T>> blockEntity(String name,
        BiFunction<BlockPos, BlockState, T> factory, Supplier<? extends Block> block);

    /**
     * Registers something by its name in another of the game's registries, as another mod adds them (Create's display
     * targets), made when the game registers that registry's entries.
     */
    <T> Supplier<T> register(Registry<T> registry, String name, Supplier<T> factory);

    /** Lists an item in one of the game's creative menu tabs. */
    void list(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item);

    /**
     * Hears a player using an item on a block before the game handles it, on the client and on the server, even
     * sneaking with something in hand, when the game itself passes the block by.
     */
    void usedOnBlock(UsedOnBlock heard);

    /** A player using an item on a block, as {@link #usedOnBlock} hears it. */
    @FunctionalInterface
    interface UsedOnBlock {
        /** Whether it was handled, so the game does nothing more with it and the hand swings. */
        boolean used(Level level, Player player, InteractionHand hand, BlockHitResult hit);
    }
}

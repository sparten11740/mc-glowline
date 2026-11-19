package dev.glowline;

import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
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
 * it adds to another mod's registries, listing the items in its own creative menu tab, and offering its energy stores
 * to the loader's energy API. Each loader's half of the mod (in {@code dev.glowline.platform}) is one and hands itself
 * to {@link Glowline#init} as the loader starts the mod, so nothing else in the mod names a loader. Registration may
 * come later than asked, as NeoForge and Forge register when the game is ready, so each answer is a supplier of what is
 * registered.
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
     * Registers a block entity type by its name, for the blocks given, its block entities made by the factory from
     * their position and block state, when the game registers them.
     */
    <T extends BlockEntity> Supplier<BlockEntityType<T>> blockEntity(String name,
        BiFunction<BlockPos, BlockState, T> factory, List<? extends Supplier<? extends Block>> blocks);

    /**
     * Registers something by its name in another of the game's registries, as another mod adds them (Create's display
     * targets), made when the game registers that registry's entries.
     */
    <T> Supplier<T> register(Registry<T> registry, String name, Supplier<T> factory);

    /**
     * Lists an item in Glowline's own creative menu tab, after those listed before it; the first listed is the tab's
     * icon unless one is shown as it ({@link #showAsTabIcon}).
     */
    void list(Supplier<? extends ItemLike> item);

    /** Has Glowline's creative menu tab show an item as its icon, in place of the first listed. */
    void showAsTabIcon(Supplier<? extends ItemLike> item);

    /**
     * Hears a player using an item on a block before the game handles it, on the client and on the server, even
     * sneaking with something in hand, when the game itself passes the block by.
     */
    void usedOnBlock(UsedOnBlock heard);

    /**
     * The mod beside Glowline whose energy its controllers may take, as a server that turns power on asks: on NeoForge
     * and Forge, whose Forge Energy is always there, the first of the energy mods named that is loaded; on Fabric, Team
     * Reborn Energy, its energy API, where it is loaded. Nothing where there is none.
     */
    Optional<String> energyMod(List<String> energyMods);

    /**
     * Offers the energy store of each block entity of a type to the loader's energy API, so other mods' cables and
     * generators fill it: Forge Energy on NeoForge and Forge, and Team Reborn Energy on Fabric where it is loaded.
     */
    void offerEnergy(EnergyOffer<?> offer);

    /** A player using an item on a block, as {@link #usedOnBlock} hears it. */
    @FunctionalInterface
    interface UsedOnBlock {
        /** Whether it was handled, so the game does nothing more with it and the hand swings. */
        boolean used(Level level, Player player, InteractionHand hand, BlockHitResult hit);
    }

    /**
     * An energy store offered: the block entity type that has one, and each block entity's store, or null while it
     * takes no energy, as a controller where its server takes no power.
     */
    record EnergyOffer<T extends BlockEntity>(Supplier<BlockEntityType<T>> type, Function<T, EnergyStore> store) {
    }

    /**
     * An energy store as the loader's energy API fills it: how much it holds and may hold, energy taken in, none given
     * out. Amounts are in that API's own units, and never pass what an int holds, as Forge Energy counts in ints.
     */
    interface EnergyStore {
        /** How much energy it holds. */
        long stored();

        /** The most energy it holds. */
        long capacity();

        /** Takes in as much of the energy offered as fits, or only says how much would (simulating); how much. */
        long receive(long offered, boolean simulate);

        /** Holds so much energy again, as an energy transfer called off puts back what it held before. */
        void restore(long stored);
    }
}

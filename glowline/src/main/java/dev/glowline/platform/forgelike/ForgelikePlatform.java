package dev.glowline.platform.forgelike;

import dev.glowline.Glowline;
import dev.glowline.Platform;
import dev.glowline.mc.Mc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
//?} else {
/*import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.DeferredRegister;
*///?}

/**
 * Glowline's platform on NeoForge and on Forge, which register alike: through deferred registers the mod's event bus
 * fills when the game is ready, and listing items as each creative menu tab is built. Only their package names differ,
 * which the imports above switch between.
 */
public final class ForgelikePlatform implements Platform {
    private final String name;
    private final DeferredRegister<Block> blocks = DeferredRegister.create(Registries.BLOCK, Glowline.MOD_ID);
    private final DeferredRegister<Item> items = DeferredRegister.create(Registries.ITEM, Glowline.MOD_ID);
    private final DeferredRegister<BlockEntityType<?>> blockEntities =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Glowline.MOD_ID);
    /** The items to list in each creative menu tab, by the tab. */
    private final Map<ResourceKey<CreativeModeTab>, List<Supplier<? extends ItemLike>>> listed = new HashMap<>();
    /** The mod's event bus, and the deferred registers for other mods' registries, made as each is first asked for. */
    private final IEventBus modBus;
    private final Map<ResourceKey<?>, DeferredRegister<?>> others = new HashMap<>();

    /** The platform of the loader named, registering through the mod's event bus. */
    public ForgelikePlatform(String name, IEventBus modBus) {
        this.name = name;
        this.modBus = modBus;
        blocks.register(modBus);
        items.register(modBus);
        blockEntities.register(modBus);
        modBus.addListener(this::fillTab);
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public java.nio.file.Path configDir() {
        return FMLPaths.CONFIGDIR.get();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public <T extends Block> Supplier<T> block(String name, Function<BlockBehaviour.Properties, T> factory,
        Supplier<BlockBehaviour.Properties> properties) {
        return blocks.register(name, () -> factory.apply(Mc.blockProperties(name, properties.get())));
    }

    @Override
    public <T extends Item> Supplier<T> item(String name, Function<Item.Properties, T> factory) {
        return items.register(name, () -> factory.apply(Mc.itemProperties(name, new Item.Properties())));
    }

    /** Registers a block entity type through vanilla's constructor, which Forge and NeoForge open to mods. */
    @Override
    public <T extends BlockEntity> Supplier<BlockEntityType<T>> blockEntity(String name,
        BiFunction<BlockPos, BlockState, T> factory, Supplier<? extends Block> block) {
        //? if >=1.21.2 {
        /*return blockEntities.register(name, () -> new BlockEntityType<>(factory::apply, Set.of(block.get())));
        *///?} else
        return blockEntities.register(name, () -> new BlockEntityType<>(factory::apply, Set.of(block.get()), null));
    }

    @Override
    public <T> Supplier<T> register(Registry<T> registry, String name, Supplier<T> factory) {
        @SuppressWarnings("unchecked")
        DeferredRegister<T> register = (DeferredRegister<T>) others.computeIfAbsent(registry.key(),
            key -> registerOn(registry));
        return register.register(name, factory);
    }

    /** A deferred register for a registry, filled through the mod's event bus. */
    private <T> DeferredRegister<T> registerOn(Registry<T> registry) {
        DeferredRegister<T> register = DeferredRegister.create(registry.key(), Glowline.MOD_ID);
        register.register(modBus);
        return register;
    }

    @Override
    public void list(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item) {
        listed.computeIfAbsent(tab, key -> new ArrayList<>()).add(item);
    }

    /** Lists the items asked for in a creative menu tab, as the game builds it. */
    private void fillTab(BuildCreativeModeTabContentsEvent event) {
        listed.getOrDefault(event.getTabKey(), List.of()).forEach(item -> event.accept(item.get()));
    }

    @Override
    public void usedOnBlock(UsedOnBlock heard) {
        //? if neoforge {
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) -> rightClicked(heard, event));
        //?} else {
        /*MinecraftForge.EVENT_BUS.addListener(
            (PlayerInteractEvent.RightClickBlock event) -> rightClicked(heard, event));
        *///?}
    }

    /** A block right-clicked: handled as heard, the game then doing nothing more, as if the use succeeded. */
    private static void rightClicked(UsedOnBlock heard, PlayerInteractEvent.RightClickBlock event) {
        if (heard.used(event.getLevel(), event.getEntity(), event.getHand(), event.getHitVec())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}

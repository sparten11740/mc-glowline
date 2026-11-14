package dev.glowline.platform.fabric;

import dev.glowline.Platform;
import dev.glowline.mc.Mc;
import net.fabricmc.loader.api.FabricLoader;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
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

/**
 * Glowline's platform on Fabric, which registers at once, as the mod starts, and lists items in a creative menu tab
 * through Fabric API's item group events.
 */
final class FabricPlatform implements Platform {
    @Override
    public String name() {
        return "Fabric";
    }

    @Override
    public java.nio.file.Path configDir() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public <T extends Block> Supplier<T> block(String name, Function<BlockBehaviour.Properties, T> factory,
        Supplier<BlockBehaviour.Properties> properties) {
        T block = factory.apply(Mc.blockProperties(name, properties.get()));
        Registry.register(BuiltInRegistries.BLOCK, Mc.id(name), block);
        return () -> block;
    }

    @Override
    public <T extends Item> Supplier<T> item(String name, Function<Item.Properties, T> factory) {
        T item = factory.apply(Mc.itemProperties(name, new Item.Properties()));
        Registry.register(BuiltInRegistries.ITEM, Mc.id(name), item);
        return () -> item;
    }

    /**
     * Registers a block entity type through Fabric API's builder: on Fabric, vanilla's constructor, or the factory type
     * it takes, is closed to mods.
     */
    @Override
    public <T extends BlockEntity> Supplier<BlockEntityType<T>> blockEntity(String name,
        BiFunction<BlockPos, BlockState, T> factory, Supplier<? extends Block> block) {
        BlockEntityType<T> type = FabricBlockEntityTypeBuilder.<T>create(factory::apply, block.get()).build();
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Mc.id(name), type);
        return () -> type;
    }

    @Override
    public <T> Supplier<T> register(Registry<T> registry, String name, Supplier<T> factory) {
        T made = Registry.register(registry, Mc.id(name), factory.get());
        return () -> made;
    }

    @Override
    public void list(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item) {
        ItemGroupEvents.modifyEntriesEvent(tab).register(entries -> entries.accept(item.get()));
    }

    @Override
    public void usedOnBlock(UsedOnBlock heard) {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> heard.used(level, player, hand, hit)
            ? InteractionResult.SUCCESS : InteractionResult.PASS);
    }
}

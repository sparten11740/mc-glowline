package dev.glowline.platform.fabric;

import dev.glowline.GlowlineTab;
import dev.glowline.Platform;
import dev.glowline.compat.Compat;
import dev.glowline.mc.Mc;
import net.fabricmc.loader.api.FabricLoader;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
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
    /** Glowline's own creative menu tab, and the items listed in it. */
    private final GlowlineTab tab = new GlowlineTab();

    /** The platform on Fabric, registering Glowline's own creative menu tab at once, as Fabric registers. */
    FabricPlatform() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Mc.id(GlowlineTab.NAME),
            tab.build(FabricItemGroup.builder()));
    }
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
        BiFunction<BlockPos, BlockState, T> factory, List<? extends Supplier<? extends Block>> blocks) {
        Block[] valid = blocks.stream().map(Supplier::get).toArray(Block[]::new);
        BlockEntityType<T> type = FabricBlockEntityTypeBuilder.<T>create(factory::apply, valid).build();
        Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, Mc.id(name), type);
        return () -> type;
    }

    @Override
    public <T> Supplier<T> register(Registry<T> registry, String name, Supplier<T> factory) {
        T made = Registry.register(registry, Mc.id(name), factory.get());
        return () -> made;
    }

    @Override
    public void list(Supplier<? extends ItemLike> item) {
        tab.list(item);
    }

    @Override
    public void showAsTabIcon(Supplier<? extends ItemLike> item) {
        tab.showAsIcon(item);
    }

    @Override
    public void usedOnBlock(UsedOnBlock heard) {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> heard.used(level, player, hand, hit)
            ? InteractionResult.SUCCESS : InteractionResult.PASS);
    }

    /** Team Reborn Energy, where it is loaded: Fabric has no energy API of its own, and that is the one mods use. */
    @Override
    public Optional<String> energyMod(List<String> energyMods) {
        return Optional.of(Compat.REBORN_ENERGY).filter(this::isModLoaded);
    }

    /** Offers the stores through Team Reborn Energy's integration, where it is loaded; nowhere else. */
    @Override
    public void offerEnergy(EnergyOffer<?> offer) {
        Compat.offerEnergy(offer, this::isModLoaded);
    }
}

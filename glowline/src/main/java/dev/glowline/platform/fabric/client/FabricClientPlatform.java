package dev.glowline.platform.fabric.client;

import dev.glowline.client.BlockTint;
import dev.glowline.client.ClientCommand;
import dev.glowline.client.ClientPlatform;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
//? if >=1.21.9
/*import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;*/
//? if >=26.1 {
/*import dev.glowline.client.TintSource;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
*///?} else
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
//? if >=26.4 {
/*import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
*///?} else
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;

/**
 * Glowline's client platform on Fabric, which takes tints and renderers at once, as the client starts: tints as a block
 * color up to 1.21.11, as a tint source from 26.1; renderers through Fabric API's registry, and from 26.4, which keeps
 * them in a registry of its own, into that, which Fabric API leaves open while mods start.
 */
final class FabricClientPlatform implements ClientPlatform {
    @Override
    public boolean isModLoaded(String modId) {
        return FabricLoader.getInstance().isModLoaded(modId);
    }

    @Override
    public void tint(Supplier<? extends Block> block, BlockTint tint) {
        //? if >=26.1 {
        /*BlockColorRegistry.register(List.of(new TintSource(tint)), block.get());
        *///?} else
        ColorProviderRegistry.BLOCK.register((state, level, pos, index) -> tint.at(level, pos), block.get());
    }

    //? if >=26.4 {
    /*@Override
    public <T extends BlockEntity, S extends BlockEntityRenderState> void blockEntityRenderer(
        Supplier<BlockEntityType<T>> type, BlockEntityRendererProvider<T, S> provider) {
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
            BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type.get()), provider);
    }
    *///?} else if >=1.21.9 {
    /*@Override
    public <T extends BlockEntity, S extends BlockEntityRenderState> void blockEntityRenderer(
        Supplier<BlockEntityType<T>> type, BlockEntityRendererProvider<T, S> provider) {
        BlockEntityRendererRegistry.register(type.get(), provider);
    }
    *///?} else {
    @Override
    public <T extends BlockEntity> void blockEntityRenderer(Supplier<BlockEntityType<T>> type,
        BlockEntityRendererProvider<T> provider) {
        BlockEntityRendererRegistry.register(type.get(), provider);
    }
    //?}

    //? if >=26.1 {
    /*@Override
    public void worldDrawing(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing) {
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.COLLECT_SUBMITS
            .register(context -> drawing.accept(context.poseStack(), context.submitNodeCollector()));
    }
    *///?}
    //? if >=1.21.11 && <26.1 {
    /*@Override
    public void worldDrawing(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.END_MAIN
            .register(context -> drawing.accept(context.matrices()));
    }
    *///?}
    //? if <1.21.11 {
    @Override
    public void worldDrawing(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.AFTER_TRANSLUCENT
            .register(context -> drawing.accept(context.matrixStack()));
    }
    //?}

    //? if >=26.1 {
    /*/^* Submitted with the rest of the frame, its translucent geometry drawn before translucent terrain. ^/
    @Override
    public void worldDrawingInPass(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing) {
        worldDrawing(drawing);
    }
    *///?}
    //? if >=1.21.11 && <26.1 {
    /*/^* Before translucent terrain, once the entities and block entities are drawn. ^/
    @Override
    public void worldDrawingInPass(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.BEFORE_TRANSLUCENT
            .register(context -> drawing.accept(context.matrices()));
    }
    *///?}
    //? if <1.21.11 {
    /** Before the debug renderers and translucent terrain, once the block entities are drawn. */
    @Override
    public void worldDrawingInPass(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.BEFORE_DEBUG_RENDER
            .register(context -> drawing.accept(context.matrixStack()));
    }
    //?}

    //? if >=26.2 {
    /*/^* Once the level's states are taken for the frame, before its block entities are drawn from them. ^/
    @Override
    public void frameBeginning(Runnable beginning) {
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents.END_EXTRACTION
            .register(context -> beginning.run());
    }
    *///?}
    //? if >=26.1 && <26.2 {
    /*/^* Once the level's states are taken for the frame, before its block entities are drawn from them. ^/
    @Override
    public void frameBeginning(Runnable beginning) {
        net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.END_EXTRACTION
            .register(context -> beginning.run());
    }
    *///?}
    //? if >=1.21.11 && <26.1 {
    /*/^* Once the level's states are taken for the frame, before its block entities are drawn from them. ^/
    @Override
    public void frameBeginning(Runnable beginning) {
        net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.END_EXTRACTION
            .register(context -> beginning.run());
    }
    *///?}
    //? if <1.21.11 {
    /** As the level's drawing begins, before its block entities are drawn. */
    @Override
    public void frameBeginning(Runnable beginning) {
        net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.START.register(context -> beginning.run());
    }
    //?}

    /** Before 1.21.4 through the Fabric Rendering API's emissive material ({@link TintGlow}); after, the models say. */
    @Override
    public void glowing(Supplier<? extends Block> block) {
        //? if <1.21.4
        TintGlow.register(block);
    }

    /** Before 1.21.4 by wrapping the item's model ({@link InventoryIcons}); after, its item definition says. */
    @Override
    public void inventoryIcon(Supplier<? extends Item> item) {
        //? if <1.21.4
        InventoryIcons.register(item);
    }

    @Override
    public void clientCommand(ClientCommand command) {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
            dispatcher.register(command.tree(FabricClientCommandSource::sendFeedback)));
    }

    /** Nothing: Mod Menu finds the screen itself, through Glowline's {@code modmenu} entry point. */
    @Override
    public void settingsScreen(UnaryOperator<Screen> screen) {
    }
}

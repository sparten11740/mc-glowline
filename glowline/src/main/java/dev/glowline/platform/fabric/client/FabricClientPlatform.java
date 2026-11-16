package dev.glowline.platform.fabric.client;

import dev.glowline.client.BlockTint;
import dev.glowline.client.ClientPlatform;
import dev.glowline.mc.Mc;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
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

/**
 * Glowline's client platform on Fabric, which takes tints and renderers at once, as the client starts: tints as a block
 * colour up to 1.21.11, as a tint source from 26.1; renderers through Fabric API's registry.
 */
final class FabricClientPlatform implements ClientPlatform {
    /** The phase of the level's drawing events Glowline draws over a light renderer's light in. */
    private static final ResourceLocation OVER_LIGHT = Mc.id("over_light");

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

    //? if >=1.21.9 {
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

    //? if >=26.3 {
    /*/^* As the main pass ends, after a light renderer's own listener there, in a later phase. ^/
    @Override
    public void worldDrawingOverLight(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        overLight(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents.END_MAIN,
            context -> drawing.accept(context.poseStack()));
    }
    *///?}
    //? if >=26.1 && <26.3 {
    /*/^* Submitted with the rest of the frame, whose translucent geometry is drawn after a light renderer's light. ^/
    @Override
    public void worldDrawingOverLight(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing) {
        worldDrawing(drawing);
    }
    *///?}
    //? if >=1.21.11 && <26.1 {
    /*/^* Before translucent terrain, after a light renderer's own listener there, in a later phase. ^/
    @Override
    public void worldDrawingOverLight(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        overLight(net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents.BEFORE_TRANSLUCENT,
            context -> drawing.accept(context.matrices()));
    }
    *///?}
    //? if <1.21.11 {
    /** Before the debug renderers and translucent terrain, after a light renderer's own listener there. */
    @Override
    public void worldDrawingOverLight(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        overLight(net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents.BEFORE_DEBUG_RENDER,
            context -> drawing.accept(context.matrixStack()));
    }
    //?}

    //? if >=26.1 {
    /*/^* Submitted with the rest of the frame, its translucent geometry drawn before translucent terrain. ^/
    @Override
    public void worldDrawingInPass(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing) {
        worldDrawing(drawing);
    }
    *///?} else {
    /** At the moment drawing over a light renderer's light comes, before translucent terrain on these versions. */
    @Override
    public void worldDrawingInPass(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        worldDrawingOverLight(drawing);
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

    /**
     * Listens to one of the level's drawing events in Glowline's phase over the light, after the default phase, where
     * a light renderer listens (Luminel's), so what is drawn there is drawn over its light.
     */
    private static <T> void overLight(net.fabricmc.fabric.api.event.Event<T> event, T listener) {
        event.addPhaseOrdering(net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE, OVER_LIGHT);
        event.register(OVER_LIGHT, listener);
    }

    /** Before 1.21.4 through the Fabric Rendering API's emissive material ({@link TintGlow}); after, the models say. */
    @Override
    public void glowing(Supplier<? extends Block> block) {
        //? if <1.21.4
        TintGlow.register(block);
    }
}

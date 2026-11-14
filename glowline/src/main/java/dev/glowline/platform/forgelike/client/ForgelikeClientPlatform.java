package dev.glowline.platform.forgelike.client;

import dev.glowline.client.BlockTint;
import dev.glowline.client.ClientPlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
//? if >=1.21.9
/*import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;*/
//? if >=26.1
/*import dev.glowline.client.TintSource;*/
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
//?} else {
/*import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
*///?}

/**
 * Glowline's client platform on NeoForge and Forge, made by the entry point only on a client. Renderers are handed to
 * the game as it registers them, and tints as it registers colour handlers: as a block colour up to 1.21.11, as a tint
 * source from 26.1.
 */
public final class ForgelikeClientPlatform implements ClientPlatform {
    /** Every tint asked for, with its block, to hand to the game as it registers colour handlers. */
    private final List<Tinted> tints = new ArrayList<>();
    /** Every renderer asked for, each handing itself to the game as it registers renderers. */
    private final List<Consumer<EntityRenderersEvent.RegisterRenderers>> renderers = new ArrayList<>();

    public ForgelikeClientPlatform(IEventBus modBus) {
        modBus.addListener(this::registerTints);
        modBus.addListener(this::registerRenderers);
    }

    @Override
    public boolean isModLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    //? if >=1.21.9 {
    /*@Override
    public <T extends BlockEntity, S extends BlockEntityRenderState> void blockEntityRenderer(
        Supplier<BlockEntityType<T>> type, BlockEntityRendererProvider<T, S> provider) {
        renderers.add(event -> event.registerBlockEntityRenderer(type.get(), provider));
    }
    *///?} else {
    @Override
    public <T extends BlockEntity> void blockEntityRenderer(Supplier<BlockEntityType<T>> type,
        BlockEntityRendererProvider<T> provider) {
        renderers.add(event -> event.registerBlockEntityRenderer(type.get(), provider));
    }
    //?}

    private void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        renderers.forEach(renderer -> renderer.accept(event));
    }

    @Override
    public void tint(Supplier<? extends Block> block, BlockTint tint) {
        tints.add(new Tinted(block, tint));
    }

    //? if >=26.1 {
    /*private void registerTints(RegisterColorHandlersEvent.BlockTintSources event) {
        tints.forEach(tinted -> event.register(List.of(new TintSource(tinted.tint())), tinted.block().get()));
    }
    *///?} else {
    private void registerTints(RegisterColorHandlersEvent.Block event) {
        tints.forEach(tinted -> event.register((state, level, pos, index) -> tinted.tint().at(level, pos),
            tinted.block().get()));
    }
    //?}

    //? if neoforge && >=26.1 {
    /*@Override
    public void worldDrawing(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
            (net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent event) -> drawing.accept(
                event.getPoseStack(), event.getSubmitNodeCollector()));
    }
    *///?}
    //? if neoforge && >=1.21.11 && <26.1 {
    /*@Override
    public void worldDrawing(Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
            (net.neoforged.neoforge.client.event.RenderLevelStageEvent.AfterTranslucentBlocks event) -> drawing.accept(
                event.getPoseStack()));
    }
    *///?}
    //? if <1.21.11 {
    @Override
    public void worldDrawing(Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        //? if neoforge {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
            (RenderLevelStageEvent event) -> afterTranslucent(event, drawing));
        //?} else {
        /*net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
            (RenderLevelStageEvent event) -> afterTranslucent(event, drawing));
        *///?}
    }

    /** Hands the level's pose to what draws into it, once its translucent blocks are drawn. */
    private static void afterTranslucent(RenderLevelStageEvent event,
        Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            drawing.accept(event.getPoseStack());
        }
    }
    //?}

    /** A tint asked for, and the block it draws. */
    private record Tinted(Supplier<? extends Block> block, BlockTint tint) {
    }

    /** Nothing to ask: Forge's and NeoForge's own model data, which the generator writes, have the faces glow. */
    @Override
    public void glowing(Supplier<? extends Block> block) {
    }
}

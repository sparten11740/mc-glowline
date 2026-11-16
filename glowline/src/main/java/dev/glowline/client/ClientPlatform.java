package dev.glowline.client;

import java.util.function.Supplier;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
//? if >=1.21.9
/*import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;*/

/**
 * What Glowline's client half asks of the loader it runs on, as {@link dev.glowline.Platform} is for the rest: giving
 * the game how its blocks and block entities are drawn. Each loader's client half (in {@code dev.glowline.platform}) is
 * one and hands itself to {@link GlowlineClient#init} on a client only, so no feature names a loader or a version's way
 * of tinting.
 */
public interface ClientPlatform {
    /** Whether a mod is loaded beside Glowline, by its id, for the integrations only a client enters. */
    boolean isModLoaded(String modId);

    /** Draws a block's tinted faces in the colour a tint gives, once the game takes block tints. */
    void tint(Supplier<? extends Block> block, BlockTint tint);

    /**
     * Draws a block's tinted faces at full brightness whatever the light round them, where the loader must be told:
     * Fabric before 1.21.4, whose block models cannot say so; elsewhere the models the generator writes say it
     * themselves (Forge's and NeoForge's model data, vanilla's light emission from 1.21.4).
     */
    void glowing(Supplier<? extends Block> block);

    /**
     * Draws a block entity type's block entities by the renderer a provider makes, once the game takes renderers: from
     * 1.21.9, as the renderer's own state taken from the block entity each frame.
     */
    //? if >=1.21.9 {
    /*<T extends BlockEntity, S extends BlockEntityRenderState> void blockEntityRenderer(
        Supplier<BlockEntityType<T>> type, BlockEntityRendererProvider<T, S> provider);
    *///?} else {
    <T extends BlockEntity> void blockEntityRenderer(Supplier<BlockEntityType<T>> type,
        BlockEntityRendererProvider<T> provider);
    //?}

    /**
     * Has something drawn into the level each frame, after its translucent blocks, by the pose the level is drawn in:
     * from 26.1 submitted to the frame's collector, which is the only way to draw there.
     */
    //? if >=26.1 {
    /*void worldDrawing(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing);
    *///?} else
    void worldDrawing(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing);

    /**
     * Has something drawn into the level each frame over the light a light renderer lays on its picture (Luminel's,
     * docs/plan.md 4.6), by the pose the level is drawn in, with the game's view as its block entities are drawn in:
     * up to 1.21.11 at once, once its block entities are drawn and that light after them, before translucent terrain;
     * from 26.1 to 26.2 submitted to the frame's collector, whose translucent geometry is drawn after that light; on
     * 26.3, which lays that light once the whole level is drawn, at once after it. Drawn sooner, it would be in the
     * picture as the light is laid over it, which would take it for the colour of the surface beneath and light it.
     */
    //? if >=26.1 && <26.3 {
    /*void worldDrawingOverLight(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing);
    *///?} else
    void worldDrawingOverLight(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing);

    /**
     * Has something drawn into the level each frame within the frame's pass, with the level's own translucent things,
     * before translucent terrain, by the pose the level is drawn in: up to 1.21.11 at once, at the moment {@link
     * #worldDrawingOverLight} has things drawn, which comes before translucent terrain there; from 26.1 submitted to
     * the frame's collector, as {@link #worldDrawing} has things drawn.
     */
    //? if >=26.1 {
    /*void worldDrawingInPass(java.util.function.BiConsumer<com.mojang.blaze3d.vertex.PoseStack,
        net.minecraft.client.renderer.SubmitNodeCollector> drawing);
    *///?} else
    void worldDrawingInPass(java.util.function.Consumer<com.mojang.blaze3d.vertex.PoseStack> drawing);

    /**
     * Tells something each frame before the level's block entities are drawn in it, and after whatever the frame before
     * drew once the level was, its screens and previews: on NeoForge and Forge as each frame begins; on Fabric as the
     * level's drawing begins before 1.21.11, and from 1.21.11, which draws block entities from states taken first, once
     * those are taken.
     */
    void frameBeginning(Runnable beginning);
}

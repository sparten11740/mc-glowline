package dev.glowline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.mc.Mc;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
//? if >=26.1 {
/*import java.util.function.BiConsumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
*///?}
//? if <26.1
import net.minecraft.client.renderer.MultiBufferSource;
//? if >=26.3 {
/*import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.StagedVertexBuffer;
*///?}
//? if <26.1 || >=26.3
import java.util.function.Consumer;

/**
 * Draws light into the level ({@link LitQuads}), as the laying ghost, the chevrons and the halos round runs are, in
 * the terms of Minecraft 1.21.11 to 26.x: as flat quads on a white texture at full brightness through a translucent
 * layer, wherever the client platform has them drawn: at once on 1.21.11; from 26.1 submitted to the frame's
 * collector, which has no other way to draw within the level; on 26.3 over a light renderer's light, which comes once
 * the whole level is drawn, at once again, in a pass of its own.
 */
public final class LitDrawing {
    private static final Identifier WHITE = Mc.id("textures/misc/white.png");
    //? if >=26.3 {
    /*/^* How much room the vertices drawn over a light renderer's light start with, in bytes; it grows as needed. ^/
    private static final int OVER_LIGHT_BYTES = 16 * 1024;

    /^* Where what is drawn over a light renderer's light is staged for the graphics card, made the first time. ^/
    private static StagedVertexBuffer overLight;
    *///?}

    private LitDrawing() {
    }

    /**
     * What draws the light a supplier gives each frame, by the pose the level is drawn in, as {@link
     * ClientPlatform#worldDrawing} takes it: from 26.1 submitted to the frame's collector.
     */
    //? if >=26.1 {
    /*public static BiConsumer<PoseStack, SubmitNodeCollector> drawing(Supplier<? extends LitQuads> light) {
        return (pose, collector) -> submit(pose, collector, light.get());
    }

    /^* Submits light to the frame's collector, by the pose the level is drawn in. ^/
    private static void submit(PoseStack pose, SubmitNodeCollector collector, LitQuads light) {
        if (!light.isEmpty()) {
            collector.submitCustomGeometry(pose, layer(), (last, consumer) -> draw(light, last.pose(), consumer));
        }
    }
    *///?} else {
    public static Consumer<PoseStack> drawing(Supplier<? extends LitQuads> light) {
        return pose -> drawAtOnce(pose, light.get());
    }
    //?}

    /**
     * What draws the light a supplier gives each frame over a light renderer's, as {@link
     * ClientPlatform#worldDrawingOverLight} takes it: at once on 1.21.11 and 26.3, submitted to the frame's collector
     * from 26.1 to 26.2, as {@link #drawing} does.
     */
    //? if >=26.1 && <26.3 {
    /*public static BiConsumer<PoseStack, SubmitNodeCollector> overLight(Supplier<? extends LitQuads> light) {
        return drawing(light);
    }
    *///?} else {
    public static Consumer<PoseStack> overLight(Supplier<? extends LitQuads> light) {
        return pose -> drawAtOnce(pose, light.get());
    }
    //?}

    //? if <26.1 {
    /** Draws light at once, by the pose the level is drawn in. */
    private static void drawAtOnce(PoseStack pose, LitQuads light) {
        if (light.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        draw(light, pose.last().pose(), buffers.getBuffer(layer()));
        buffers.endBatch(layer());
    }
    //?}
    //? if >=26.3 {
    /*/^*
     * Draws light at once, by the pose the level is drawn in, onto the picture of the level: staged as the game stages
     * what the frame's collector is handed, sorted as it sorts translucent quads, and drawn by the layer's own pipeline
     * in a pass of its own, against the depth of the level drawn.
     ^/
    private static void drawAtOnce(PoseStack pose, LitQuads light) {
        if (light.isEmpty()) {
            return;
        }
        RenderType layer = layer();
        StagedVertexBuffer staged = staged();
        try {
            VertexSorting sorting = layer.sortOnUpload() ? RenderSystem.getProjectionType().vertexSorting() : null;
            StagedVertexBuffer.Draw quads = staged.appendDraw(layer.format(), layer.primitiveTopology(), sorting);
            draw(light, pose.last().pose(), staged.getVertexBuilder(quads));
            staged.upload();
            StagedVertexBuffer.ExecuteInfo drawn = staged.getExecuteInfo(quads);
            if (drawn != null) {
                drawOntoLevel(layer, drawn);
            }
        } finally {
            staged.endFrame();
        }
    }

    /^* Draws staged quads by a layer's pipeline onto the picture of the level, against its depth, in a pass. ^/
    private static void drawOntoLevel(RenderType layer, StagedVertexBuffer.ExecuteInfo drawn) {
        RenderTarget level = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Glowline light",
            level.getColorTextureView(), Optional.empty(), level.getDepthTextureView(), OptionalDouble.empty())) {
            layer.prepare().drawFromBuffer(drawn, pass);
        }
    }

    /^* Where what is drawn over a light renderer's light is staged, made the first time it is asked for. ^/
    private static StagedVertexBuffer staged() {
        if (overLight == null) {
            overLight = new StagedVertexBuffer(() -> "Glowline light", OVER_LIGHT_BYTES);
        }
        return overLight;
    }
    *///?}

    private static RenderType layer() {
        return RenderTypes.entityTranslucentEmissive(WHITE);
    }

    /** Draws light, from the camera, by a pose. */
    private static void draw(LitQuads light, Matrix4f pose, VertexConsumer consumer) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        light.draw((x, y, z, argb) -> vertex(consumer, x, y, z, argb), pose, camera);
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

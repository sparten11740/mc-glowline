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
*///?} else
import java.util.function.Consumer;
//? if <26.2
import net.minecraft.client.renderer.MultiBufferSource;
//? if >=26.2 {
/*import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.renderer.StagedVertexBuffer;
*///?}
//? if >=26.3 {
/*import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.Optional;
import java.util.OptionalDouble;
*///?}

/**
 * Draws light into the level ({@link LitQuads}), as the laying ghost, the chevrons and the halos round runs are, in
 * the terms of Minecraft 1.21.11 to 26.x: as flat quads on a white texture at full brightness through a translucent
 * layer, wherever the client platform has them drawn: at once on 1.21.11; from 26.1 submitted to the frame's
 * collector, which has no other way to draw within the level. Over a light renderer's light, they are drawn at once on
 * every version: through the game's buffers up to 26.1; from 26.2, which draws from staged buffers alone, staged for
 * the graphics card and drawn by the layer's own pipeline; on 26.3, where that light is laid once the whole level is
 * drawn, in a pass of its own.
 */
public final class LitDrawing {
    private static final Identifier WHITE = Mc.id("textures/misc/white.png");
    //? if >=26.2 {
    /*/^* How much room the vertices drawn at once start with, in bytes; it grows as needed. ^/
    private static final int AT_ONCE_BYTES = 16 * 1024;

    /^* Where what is drawn at once is staged for the graphics card, made the first time. ^/
    private static StagedVertexBuffer atOnce;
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
        return pose -> drawAtOnce(pose.last().pose(), light.get());
    }
    //?}

    /**
     * What draws the light a supplier gives at once each time it runs, by no pose of its own, the game's model-view
     * holding the level's view: as a light renderer has things drawn over the light it lays on the picture.
     */
    public static Runnable atOnce(Supplier<? extends LitQuads> light) {
        return () -> drawAtOnce(new Matrix4f(), light.get());
    }

    //? if <26.2 {
    /** Draws light at once through the game's buffers, by a pose. */
    private static void drawAtOnce(Matrix4f pose, LitQuads light) {
        if (light.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        draw(light, pose, buffers.getBuffer(layer()));
        buffers.endBatch(layer());
    }
    //?} else {
    /*/^*
     * Draws light at once, by a pose, onto the picture of the level: staged as the game stages what the frame's
     * collector is handed, sorted as it sorts translucent quads, and drawn by the layer's own pipeline.
     ^/
    private static void drawAtOnce(Matrix4f pose, LitQuads light) {
        if (light.isEmpty()) {
            return;
        }
        RenderType layer = layer();
        StagedVertexBuffer staged = staged();
        try {
            VertexSorting sorting = layer.sortOnUpload() ? RenderSystem.getProjectionType().vertexSorting() : null;
            StagedVertexBuffer.Draw quads = staged.appendDraw(layer.format(), layer.primitiveTopology(), sorting);
            draw(light, pose, staged.getVertexBuilder(quads));
            staged.upload();
            StagedVertexBuffer.ExecuteInfo drawn = staged.getExecuteInfo(quads);
            if (drawn != null) {
                drawStaged(layer, drawn);
            }
        } finally {
            staged.endFrame();
        }
    }

    /^* Where what is drawn at once is staged, made the first time it is asked for. ^/
    private static StagedVertexBuffer staged() {
        if (atOnce == null) {
            atOnce = new StagedVertexBuffer(() -> "Glowline light", AT_ONCE_BYTES);
        }
        return atOnce;
    }
    *///?}
    //? if >=26.2 && <26.3 {
    /*/^* Draws staged quads by a layer's pipeline, which opens a pass onto the layer's own target. ^/
    private static void drawStaged(RenderType layer, StagedVertexBuffer.ExecuteInfo drawn) {
        layer.prepare().drawFromBuffer(drawn);
    }
    *///?}
    //? if >=26.3 {
    /*/^* Draws staged quads by a layer's pipeline onto the picture of the level, against its depth, in a pass. ^/
    private static void drawStaged(RenderType layer, StagedVertexBuffer.ExecuteInfo drawn) {
        RenderTarget level = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Glowline light",
            level.getColorTextureView(), Optional.empty(), level.getDepthTextureView(), OptionalDouble.empty())) {
            layer.prepare().drawFromBuffer(drawn, pass);
        }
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

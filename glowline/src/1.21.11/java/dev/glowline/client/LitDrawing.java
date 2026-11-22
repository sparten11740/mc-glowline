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
*///?} else {
import java.util.function.Consumer;
import net.minecraft.client.renderer.MultiBufferSource;
//?}

/**
 * Draws light into the level ({@link LitQuads}), as the laying ghost, the chevrons and the halos round runs are, those
 * where no light renderer draws them over its light, in the terms of Minecraft 1.21.11 to 26.x: as flat quads on a
 * white texture at full brightness through a translucent layer, wherever the client platform has them drawn: at once
 * on 1.21.11; from 26.1 submitted to the frame's collector, which has no other way to draw within the level.
 */
public final class LitDrawing {
    private static final Identifier WHITE = Mc.id("textures/misc/white.png");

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

    private static RenderType layer() {
        return RenderTypes.entityTranslucentEmissive(WHITE);
    }

    /** Draws light, from the camera, by a pose, a hair nearer the camera ({@link DrawnNearer}). */
    private static void draw(LitQuads light, Matrix4f pose, VertexConsumer consumer) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        light.draw(DrawnNearer.into((x, y, z, argb) -> vertex(consumer, x, y, z, argb)), pose, camera);
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

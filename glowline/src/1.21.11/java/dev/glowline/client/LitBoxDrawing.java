package dev.glowline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.mc.Mc;
import java.util.List;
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
/*import net.minecraft.client.renderer.SubmitNodeCollector;
*///?} else
import net.minecraft.client.renderer.MultiBufferSource;

/**
 * Draws boxes of light into the level ({@link Boxes.Lit}), as the laying ghost and the chevrons are, in the terms of
 * Minecraft 1.21.11 to 26.x: from the camera, as flat quads on a white texture at full brightness through a translucent
 * layer, after the level's translucent blocks: drawn at once on 1.21.11, submitted to the frame's collector from 26.1,
 * which has no other way to draw.
 */
public final class LitBoxDrawing {
    private static final Identifier WHITE = Mc.id("textures/misc/white.png");

    private LitBoxDrawing() {
    }

    /**
     * What draws the boxes a supplier gives each frame, by the pose the level is drawn in, as {@link
     * ClientPlatform#worldDrawing} takes it: from 26.1 submitted to the frame's collector.
     */
    //? if >=26.1 {
    /*public static java.util.function.BiConsumer<PoseStack, SubmitNodeCollector> drawing(
        Supplier<List<Boxes.Lit>> boxes) {
        return (pose, collector) -> submit(pose, collector, boxes.get());
    }

    /^* Submits boxes of light to the frame's collector, by the pose the level is drawn in. ^/
    private static void submit(PoseStack pose, SubmitNodeCollector collector, List<Boxes.Lit> boxes) {
        if (!boxes.isEmpty()) {
            collector.submitCustomGeometry(pose, layer(), (last, consumer) -> draw(boxes, last.pose(), consumer));
        }
    }
    *///?} else {
    public static java.util.function.Consumer<PoseStack> drawing(Supplier<List<Boxes.Lit>> boxes) {
        return pose -> draw(pose, boxes.get());
    }

    /** Draws boxes of light at once, by the pose the level is drawn in. */
    private static void draw(PoseStack pose, List<Boxes.Lit> boxes) {
        if (boxes.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        draw(boxes, pose.last().pose(), buffers.getBuffer(layer()));
        buffers.endBatch(layer());
    }
    //?}

    private static RenderType layer() {
        return RenderTypes.entityTranslucentEmissive(WHITE);
    }

    /** Draws boxes of light, from the camera, by a pose. */
    private static void draw(List<Boxes.Lit> boxes, Matrix4f pose, VertexConsumer consumer) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        VertexSink sink = (x, y, z, argb) -> vertex(consumer, x, y, z, argb);
        boxes.forEach(lit -> Boxes.draw(sink, pose, lit.box().move(-camera.x, -camera.y, -camera.z), lit.argb()));
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

package dev.glowline.strip.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.client.Boxes;
import dev.glowline.client.VertexSink;
import dev.glowline.mc.Mc;
import java.util.List;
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
 * Draws the laying ghost ({@link StripGhost}) in the terms of Minecraft 1.21.11 to 26.x: its boxes, from the camera,
 * as flat quads on a white texture at full brightness through a translucent layer, after the level's translucent
 * blocks: drawn at once on 1.21.11, submitted to the frame's collector from 26.1, which has no other way to draw.
 */
public final class GhostRenderer {
    private static final Identifier WHITE = Mc.id("textures/misc/white.png");

    private GhostRenderer() {
    }

    /** Draws the ghost as this client's player sees it now, by the pose the level is drawn in, from 26.1 submitted. */
    //? if >=26.1 {
    /*public static void draw(PoseStack pose, SubmitNodeCollector collector) {
        List<StripGhost.Ghost> ghosts = StripGhost.now();
        if (!ghosts.isEmpty()) {
            collector.submitCustomGeometry(pose, layer(), (last, consumer) -> boxes(ghosts, last.pose(), consumer));
        }
    }
    *///?} else {
    public static void draw(PoseStack pose) {
        List<StripGhost.Ghost> ghosts = StripGhost.now();
        if (ghosts.isEmpty()) {
            return;
        }
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        boxes(ghosts, pose.last().pose(), buffers.getBuffer(layer()));
        buffers.endBatch(layer());
    }
    //?}

    private static RenderType layer() {
        return RenderTypes.entityTranslucentEmissive(WHITE);
    }

    /** Draws the ghost's boxes, from the camera, by a pose. */
    private static void boxes(List<StripGhost.Ghost> ghosts, Matrix4f pose, VertexConsumer consumer) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
        VertexSink sink = (x, y, z, argb) -> vertex(consumer, x, y, z, argb);
        ghosts.forEach(ghost -> Boxes.draw(sink, pose, ghost.box().move(-camera.x, -camera.y, -camera.z),
            ghost.argb()));
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

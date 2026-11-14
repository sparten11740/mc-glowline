package dev.glowline.strip.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.client.Boxes;
import dev.glowline.client.VertexSink;
import dev.glowline.mc.Mc;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the laying ghost ({@link StripGhost}) in Minecraft 1.20.1's terms: its boxes, from the camera, as flat quads
 * on a white texture at full brightness through a translucent layer, drawn at once after the level's translucent
 * blocks.
 */
public final class GhostRenderer {
    private static final ResourceLocation WHITE = Mc.id("textures/misc/white.png");

    private GhostRenderer() {
    }

    /** Draws the ghost as this client's player sees it now, by the pose the level is drawn in. */
    public static void draw(PoseStack pose) {
        List<StripGhost.Ghost> ghosts = StripGhost.now();
        if (ghosts.isEmpty()) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
        MultiBufferSource.BufferSource buffers = game.renderBuffers().bufferSource();
        RenderType layer = RenderType.entityTranslucentEmissive(WHITE);
        VertexConsumer consumer = buffers.getBuffer(layer);
        VertexSink sink = (x, y, z, argb) -> vertex(consumer, x, y, z, argb);
        ghosts.forEach(ghost -> Boxes.draw(sink, pose.last().pose(), ghost.box().move(-camera.x, -camera.y,
            -camera.z), ghost.argb()));
        buffers.endBatch(layer);
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.vertex(x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).uv(0, 0)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }
}

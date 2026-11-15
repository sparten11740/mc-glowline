package dev.glowline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.mc.Mc;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/**
 * Draws boxes of light into the level ({@link Boxes.Lit}), as the laying ghost and the chevrons are, in Minecraft
 * 1.20.1's terms: from the camera, as flat quads on a white texture at full brightness through a translucent layer,
 * drawn at once after the level's translucent blocks.
 */
public final class LitBoxDrawing {
    private static final ResourceLocation WHITE = Mc.id("textures/misc/white.png");

    private LitBoxDrawing() {
    }

    /**
     * What draws the boxes a supplier gives each frame, by the pose the level is drawn in, as {@link
     * ClientPlatform#worldDrawing} takes it.
     */
    public static Consumer<PoseStack> drawing(Supplier<List<Boxes.Lit>> boxes) {
        return pose -> draw(pose, boxes.get());
    }

    /** Draws boxes of light, by the pose the level is drawn in. */
    private static void draw(PoseStack pose, List<Boxes.Lit> boxes) {
        if (boxes.isEmpty()) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
        MultiBufferSource.BufferSource buffers = game.renderBuffers().bufferSource();
        RenderType layer = RenderType.entityTranslucentEmissive(WHITE);
        VertexConsumer consumer = buffers.getBuffer(layer);
        VertexSink sink = (x, y, z, argb) -> vertex(consumer, x, y, z, argb);
        boxes.forEach(lit -> Boxes.draw(sink, pose.last().pose(), lit.box().move(-camera.x, -camera.y, -camera.z),
            lit.argb()));
        buffers.endBatch(layer);
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.vertex(x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).uv(0, 0)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }
}

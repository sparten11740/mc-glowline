package dev.glowline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.mc.Mc;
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
 * Draws light into the level ({@link LitQuads}), as the laying ghost, the chevrons and the halos round runs are, in
 * Minecraft 1.20.1's terms: as flat quads on a white texture at full brightness through a translucent layer, drawn at
 * once wherever the client platform has them drawn.
 */
public final class LitDrawing {
    private static final ResourceLocation WHITE = Mc.id("textures/misc/white.png");

    private LitDrawing() {
    }

    /**
     * What draws the light a supplier gives each frame, by the pose the level is drawn in, as {@link
     * ClientPlatform#worldDrawing} takes it.
     */
    public static Consumer<PoseStack> drawing(Supplier<? extends LitQuads> light) {
        return pose -> draw(pose, light.get());
    }

    /**
     * What draws the light a supplier gives at once each time it runs, by no pose of its own: as a light renderer would
     * have things drawn over the light it lays on the picture, though none does on 1.20.1, which Luminel has no build
     * for.
     */
    public static Runnable atOnce(Supplier<? extends LitQuads> light) {
        return () -> draw(new PoseStack(), light.get());
    }

    /** Draws light into the level, by the pose the level is drawn in. */
    private static void draw(PoseStack pose, LitQuads light) {
        if (light.isEmpty()) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
        MultiBufferSource.BufferSource buffers = game.renderBuffers().bufferSource();
        RenderType layer = RenderType.entityTranslucentEmissive(WHITE);
        VertexConsumer consumer = buffers.getBuffer(layer);
        light.draw((x, y, z, argb) -> vertex(consumer, x, y, z, argb), pose.last().pose(), camera);
        buffers.endBatch(layer);
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.vertex(x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).uv(0, 0)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0, 1, 0).endVertex();
    }
}

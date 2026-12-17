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
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * Draws light into the level ({@link LitQuads}), as the laying ghost and the halos round runs are, in Minecraft
 * 1.20.1's terms: as flat quads on a white texture at full brightness through a translucent layer, drawn at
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
     * Draws light into the level, by the pose the level is drawn in, a hair nearer the camera ({@link DrawnNearer}).
     */
    private static void draw(PoseStack pose, LitQuads light) {
        if (light.isEmpty()) {
            return;
        }
        Minecraft game = Minecraft.getInstance();
        Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
        MultiBufferSource.BufferSource buffers = game.renderBuffers().bufferSource();
        RenderType layer = RenderType.entityTranslucentEmissive(WHITE);
        VertexConsumer consumer = buffers.getBuffer(layer);
        Vector3f up = up(pose.last().normal());
        light.draw(DrawnNearer.into((x, y, z, argb) -> vertex(consumer, up, x, y, z, argb)), pose.last().pose(),
            camera);
        buffers.endBatch(layer);
    }

    /**
     * The level's up, turned by the normal matrix of the pose a renderer is handed, as the game turns the directions
     * its light falls from here, which later versions leave as they lie in the level: the normal of what glows of
     * itself, which the entity shader then lights alike wherever the camera looks. Turned by that pose rather than by
     * the view the game keeps, so a shader pack's bobbing in the level's pose turns it too, and a renderer drawn in
     * another mod's screen lights by that screen's turn, not by where the player last looked.
     */
    public static Vector3f up(Matrix3f normal) {
        return normal.transform(new Vector3f(0, 1, 0)).normalize();
    }

    /** A corner of a quad, in one color, at full brightness. */
    private static void vertex(VertexConsumer consumer, Vector3f up, float x, float y, float z, int argb) {
        consumer.vertex(x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).uv(0, 0)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(up.x, up.y, up.z)
            .endVertex();
    }
}

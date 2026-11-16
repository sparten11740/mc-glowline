package dev.glowline.controller.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.client.Boxes;
import dev.glowline.client.DrawingClock;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.LedPanelBlockEntity;
import dev.glowline.controller.PanelFace;
import dev.glowline.mc.Mc;
import java.util.List;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws a controller's face (see {@link PanelArt}), its moving mode over its runs and their halos (see {@link
 * RunLights}), in Minecraft 1.21.1's terms: each frame, over the panel's casing, as flat quads on a white texture at
 * full brightness, their normal up, which the entity shader lights fully, so tiles keep their colours on every face;
 * the halos fading out in a translucent layer, drawn after the rest, round each bar whose real light does not show
 * ({@link GlowLights}).
 */
public final class LedPanelRenderer implements BlockEntityRenderer<LedPanelBlockEntity> {
    private static final ResourceLocation WHITE = Mc.id("textures/misc/white.png");

    public LedPanelRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(LedPanelBlockEntity panel, float partialTick, PoseStack pose, MultiBufferSource buffers,
        int light, int overlay) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(WHITE));
        VertexSink sink = (x, y, z, argb) -> vertex(consumer, x, y, z, argb);
        Matrix4f at = pose.last().pose();
        Matrix4f frame = new Matrix4f(at).mul(PanelFace.of(panel.getBlockState()).frame());
        PanelLook.Look look = PanelLook.of(panel);
        double ticks = DrawingClock.ticks();
        PanelArt.draw(new Shapes(sink, frame), PanelLook.first(panel, look, ticks));
        PanelArt.View second = PanelLook.second(panel, look, ticks);
        if (second != null) {
            PanelArt.draw(new Shapes(sink, new Matrix4f(frame).translate(1, 0, 0)), second);
        }
        RunLights.Frame lights = RunLights.of(panel, look.control(), ticks);
        lights.lit().forEach(lit -> Boxes.draw(sink, at, lit.box(), lit.argb()));
        List<RunLights.Halo> halos = lights.uncastHalos(GlowLights.cast(panel, lights));
        if (!halos.isEmpty()) {
            VertexConsumer glow = buffers.getBuffer(RenderType.entityTranslucentEmissive(WHITE));
            VertexSink halo = (x, y, z, argb) -> vertex(glow, x, y, z, argb);
            halos.forEach(quad -> Halos.draw(halo, at, quad.quad(), quad.argb()));
        }
    }

    /** Drawn wherever its runs may be seen, though the panel itself is not. */
    @Override
    public boolean shouldRenderOffScreen(LedPanelBlockEntity panel) {
        return true;
    }

    /**
     * The box the game culls it by, where the loader asks the renderer for one (its default is the panel's block,
     * which the game's own loop never asks for): round everything it draws and the light cast for its runs.
     */
    public AABB getRenderBoundingBox(LedPanelBlockEntity panel) {
        return PanelSight.bounds(panel);
    }

    /** As far as the client's render distance reaches, in blocks, so a long run is drawn the whole way out. */
    @Override
    public int getViewDistance() {
        return PanelSight.viewDistance();
    }

    /** Drawn while any of what it draws is within that distance of the camera, not only the panel. */
    @Override
    public boolean shouldRender(LedPanelBlockEntity panel, Vec3 camera) {
        return PanelSight.inView(panel, camera);
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

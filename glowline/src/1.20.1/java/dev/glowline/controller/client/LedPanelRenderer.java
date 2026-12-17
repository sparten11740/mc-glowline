package dev.glowline.controller.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.glowline.client.Boxes;
import dev.glowline.client.DrawingClock;
import dev.glowline.client.LitDrawing;
import dev.glowline.client.OverLight;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.LedPanelBlockEntity;
import dev.glowline.controller.PanelFace;
import dev.glowline.mc.Mc;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Draws a controller's face (see {@link PanelArt}) and its moving mode over its runs (see {@link RunLights}), in
 * Minecraft 1.20.1's terms: each frame, over the panel's casing, as flat quads on a white texture at full brightness,
 * their normal the level's up ({@link LitDrawing#up}), which the entity shader lights fully, so tiles keep their colors
 * on every face, marked full-bright where a light renderer keeps that mark ({@link OverLight#markedFullBright}); and
 * hands over the halos round its runs' bars, each as strong as its real light does not show ({@link GlowLights}), to be
 * drawn over that light ({@link HaloDrawing}), and its face, to be drawn over a light renderer's light as well where it
 * keeps no such mark ({@link FaceDrawing}).
 */
public final class LedPanelRenderer implements BlockEntityRenderer<LedPanelBlockEntity> {
    private static final ResourceLocation WHITE = Mc.id("textures/misc/white.png");

    public LedPanelRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(LedPanelBlockEntity panel, float partialTick, PoseStack pose, MultiBufferSource buffers,
        int light, int overlay) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutout(WHITE));
        Vector3f up = LitDrawing.up(pose.last().normal());
        VertexSink sink = OverLight.markedFullBright((x, y, z, argb) -> vertex(consumer, up, x, y, z, argb));
        Matrix4f at = pose.last().pose();
        Matrix4f frame = new Matrix4f(at).mul(PanelFace.of(panel.getBlockState()).frame());
        PanelLook.Look look = PanelLook.of(panel);
        double ticks = DrawingClock.ticks();
        PanelArt.View first = PanelLook.first(panel, look, ticks);
        PanelArt.draw(new Shapes(sink, frame), first);
        PanelArt.View second = PanelLook.second(panel, look, ticks);
        if (second != null) {
            PanelArt.draw(new Shapes(sink, new Matrix4f(frame).translate(1, 0, 0)), second);
        }
        RunLights.Frame lights = RunLights.of(panel, look.control(), ticks);
        lights.lit().forEach(lit -> Boxes.draw(sink, at, lit.box(), lit.argb()));
        HaloDrawing.handOver(panel, at, lights, GlowLights.shown(panel, lights));
        FaceDrawing.handOver(panel, frame, first, second);
    }

    /** Drawn wherever its runs may be seen, though the panel itself is not. */
    @Override
    public boolean shouldRenderOffScreen(LedPanelBlockEntity panel) {
        return true;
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

    /** A corner of a quad, in one color, at full brightness. */
    private static void vertex(VertexConsumer consumer, Vector3f up, float x, float y, float z, int argb) {
        consumer.vertex(x, y, z).color(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24).uv(0, 0)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(up.x, up.y, up.z)
            .endVertex();
    }
}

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
import javax.annotation.Nullable;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Draws a controller's face (see {@link PanelArt}), its moving mode over its runs and their halos (see {@link
 * RunLights}), in the terms of Minecraft 1.21.11 to 26.x: what it shows taken from its block entity each frame into a
 * render state, then drawn over the panel's casing as flat quads on a white texture at full brightness, their normal
 * up, which the entity shader lights fully, so tiles keep their colours on every face; the halos fading out in a
 * translucent layer of their own, round each bar whose real light does not show ({@link GlowLights}).
 */
public final class LedPanelRenderer implements BlockEntityRenderer<LedPanelBlockEntity, LedPanelRenderer.State> {
    private static final Identifier WHITE = Mc.id("textures/misc/white.png");

    /**
     * What a frame draws of a controller: its block state, its face as seen, its runs' bars lit, and the halos of the
     * bars whose real light does not show.
     */
    public static final class State extends BlockEntityRenderState {
        private BlockState panel;
        private PanelArt.View view;
        @Nullable
        private PanelArt.View second;
        private RunLights.Frame lights = RunLights.Frame.NONE;
        private List<RunLights.Halo> halos = List.of();
    }

    public LedPanelRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(LedPanelBlockEntity panel, State state, float partialTick, Vec3 camera,
        @Nullable ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(panel, state, partialTick, camera, crumbling);
        PanelLook.Look look = PanelLook.of(panel);
        double ticks = DrawingClock.ticks();
        state.panel = panel.getBlockState();
        state.view = PanelLook.first(panel, look, ticks);
        state.second = PanelLook.second(panel, look, ticks);
        state.lights = RunLights.of(panel, look.control(), ticks);
        state.halos = state.lights.uncastHalos(GlowLights.cast(panel, state.lights));
    }

    /** Drawn wherever its runs may be seen, though the panel itself is not. */
    @Override
    public boolean shouldRenderOffScreen() {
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

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(WHITE), (last, consumer) -> draw(state,
            last.pose(), consumer));
        if (!state.halos.isEmpty()) {
            collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE),
                (last, consumer) -> drawHalos(state, last.pose(), consumer));
        }
    }

    private static void draw(State state, Matrix4f pose, VertexConsumer consumer) {
        VertexSink sink = (x, y, z, argb) -> vertex(consumer, x, y, z, argb);
        Matrix4f frame = new Matrix4f(pose).mul(PanelFace.of(state.panel).frame());
        PanelArt.draw(new Shapes(sink, frame), state.view);
        if (state.second != null) {
            PanelArt.draw(new Shapes(sink, new Matrix4f(frame).translate(1, 0, 0)), state.second);
        }
        state.lights.lit().forEach(lit -> Boxes.draw(sink, pose, lit.box(), lit.argb()));
    }

    private static void drawHalos(State state, Matrix4f pose, VertexConsumer consumer) {
        VertexSink sink = (x, y, z, argb) -> vertex(consumer, x, y, z, argb);
        state.halos.forEach(halo -> Halos.draw(sink, pose, halo.quad(), halo.argb()));
    }

    /** A corner of a quad, in one colour, at full brightness. */
    private static void vertex(VertexConsumer consumer, float x, float y, float z, int argb) {
        consumer.addVertex(x, y, z).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}

package dev.glowline.controller.client;

import dev.glowline.controller.PanelBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * How far off a controller is still drawn (docs/plan.md 4.6). The game draws a block entity's renderer only while it
 * is near enough and, on some loaders, while a box of it is in view, and asks the renderer for both; left to the
 * game's answers, the panel's own block and 64 blocks, a run's moving light and halos vanished whenever the panel
 * itself left the view or the player walked along a long run. A controller's renderer answers with the box round
 * everything it draws ({@link PanelBlockEntity#drawnBounds}), grown by as far as the light cast for its runs reaches
 * ({@link GlowLights}), and with the client's render distance, measured to the box of what it draws, so a run shows
 * wherever any of it may be seen and its light wherever any of that may be: a floor lit by strips on the ceiling stays
 * lit while the player looks down at it.
 */
public final class PanelSight {
    /** How many blocks a chunk is across, the unit the client's render distance is set in. */
    private static final int BLOCKS_PER_CHUNK = 16;

    private PanelSight() {
    }

    /** As far as the client's render distance reaches, in blocks: beyond it nothing is loaded to draw over. */
    public static int viewDistance() {
        return Minecraft.getInstance().options.getEffectiveRenderDistance() * BLOCKS_PER_CHUNK;
    }

    /** The box a controller is drawn while any of it is in view: round all it draws and the light cast for it. */
    public static AABB bounds(PanelBlockEntity panel) {
        return panel.drawnBounds().inflate(GlowLights.reach());
    }

    /** Whether any of what a controller draws lies within the view distance of a camera. */
    public static boolean inView(PanelBlockEntity panel, Vec3 camera) {
        double reach = viewDistance();
        return panel.drawnBounds().distanceToSqr(camera) < reach * reach;
    }
}

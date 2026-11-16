package dev.glowline.controller.client;

import dev.glowline.controller.PanelBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * How far off a controller is still drawn (docs/plan.md 4.6). The game draws a block entity's renderer only while it
 * is near enough and, on some loaders, while a box of it is in view, and asks the renderer for both; left to the
 * game's answers, the panel's own block and 64 blocks, a run's moving light and halos vanished whenever the panel
 * itself left the view or the player walked along a long run. A controller's renderer answers with the box round
 * everything it draws ({@link PanelBlockEntity#drawnBounds}), and with the client's render distance, measured to that
 * box, so a run shows wherever any of it may be seen. The light cast for its runs needs neither, as it is cast from the
 * panel's client tick, drawn or not ({@link GlowLights}).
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

    /** Whether any of what a controller draws lies within the view distance of a camera. */
    public static boolean inView(PanelBlockEntity panel, Vec3 camera) {
        double reach = viewDistance();
        return panel.drawnBounds().distanceToSqr(camera) < reach * reach;
    }
}

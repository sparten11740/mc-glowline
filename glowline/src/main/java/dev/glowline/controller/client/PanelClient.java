package dev.glowline.controller.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.controller.Controllers;
import dev.glowline.controller.PanelBlockEntity;

/**
 * The controller feature's client half: its items drawn by their icons in the inventory and plainly elsewhere
 * (docs/plan.md 2.4), its face drawn by its version's renderer ({@link LedPanelRenderer}), and near
 * the camera over the light a light renderer lays on the level as well ({@link FaceDrawing}), the halos round its runs
 * drawn over that light ({@link HaloDrawing}), the light of its runs cast each client tick of a panel and taken away
 * as the panel leaves the client's level ({@link GlowLights}), the runs nothing lights glowing in their own colors as
 * a still run would ({@link LooseRuns}), and the words for the tile the crosshair rests on said over the hotbar
 * ({@link PanelCaptions}).
 */
public final class PanelClient {
    private PanelClient() {
    }

    /** Hands the game the controller's renderer and its halos' drawing, through the loader's client platform. */
    public static void register(ClientPlatform platform) {
        platform.blockEntityRenderer(Controllers::blockEntityType, LedPanelRenderer::new);
        Controllers.items().forEach(platform::inventoryIcon);
        HaloDrawing.register(platform);
        LooseRuns.register(platform);
        FaceDrawing.register(platform);
        PanelBlockEntity.whenTickingClient(GlowLights::tick);
        PanelBlockEntity.whenTickingClient(PanelCaptions::tick);
        PanelBlockEntity.whenLeavingClient(GlowLights::gone);
    }
}

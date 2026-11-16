package dev.glowline.controller.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.controller.Controllers;
import dev.glowline.controller.PanelBlockEntity;

/**
 * The controller feature's client half: its face drawn by its version's renderer ({@link LedPanelRenderer}), and the
 * light of its runs cast each client tick of a panel and taken away as the panel leaves the client's level ({@link
 * GlowLights}).
 */
public final class PanelClient {
    private PanelClient() {
    }

    /** Hands the game the controller's renderer, through the loader's client platform. */
    public static void register(ClientPlatform platform) {
        platform.blockEntityRenderer(Controllers::blockEntityType, LedPanelRenderer::new);
        PanelBlockEntity.whenTickingClient(GlowLights::tick);
        PanelBlockEntity.whenLeavingClient(GlowLights::gone);
    }
}

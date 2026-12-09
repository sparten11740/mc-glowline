package dev.glowline.reel.client;

import dev.glowline.client.ClientPlatform;
import dev.glowline.reel.Reels;

/**
 * The light reel's client half: its item drawn by its icon in the inventory, the hotbar and the creative tab, whose
 * own tab it stands for, and by its plain picture in hand, dropped and in a frame (docs/plan.md 2.4).
 */
public final class ReelClient {
    private ReelClient() {
    }

    /** Hands the game how the reel's item is drawn, through the loader's client platform. */
    public static void register(ClientPlatform platform) {
        platform.inventoryIcon(Reels::item);
    }
}

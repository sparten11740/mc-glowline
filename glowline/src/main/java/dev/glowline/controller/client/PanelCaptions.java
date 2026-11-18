package dev.glowline.controller.client;

import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.PanelControls;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * The words for the tile the crosshair rests on of a controller's face, said over the hotbar for players who read
 * (docs/plan.md 7): its name and what touching it does. Each tile's picture, colour and sound already say it; the words
 * only add to them. Said as the crosshair comes to a tile, and again before the game lets them fade, so they stay while
 * it rests there; left to fade once it moves off.
 */
public final class PanelCaptions {
    /**
     * How often the words for a tile still looked at are said again, in ticks: within the three seconds the game holds
     * words over the hotbar before it fades them.
     */
    private static final int SAY_AGAIN_TICKS = 40;

    /** The tile whose words were said last, or nothing yet; and when, by the level's clock. */
    @Nullable
    private static PanelControls.Control said;
    private static long saidAt;

    private PanelCaptions() {
    }

    /**
     * Each client tick of a controller: the words for its tile under the crosshair said, where that tile is new or its
     * words are due again. Both halves of a wide panel find the same tile, which is said once.
     */
    static void tick(PanelBlockEntity panel) {
        PanelControls.Control looked = PanelLook.of(panel).control();
        long now = panel.getLevel().getGameTime();
        if (looked != null && (!looked.equals(said) || now - saidAt >= SAY_AGAIN_TICKS)) {
            said = looked;
            saidAt = now;
            say(looked.caption());
        }
    }

    /** Says words over the hotbar, where the game says what a jukebox plays. */
    private static void say(Component words) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            //? if >=26.1 {
            /*player.sendOverlayMessage(words);
            *///?} else {
            player.displayClientMessage(words, true);
            //?}
        }
    }
}

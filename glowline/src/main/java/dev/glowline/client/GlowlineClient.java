package dev.glowline.client;

import dev.glowline.compat.Compat;
import dev.glowline.controller.client.PanelClient;
import dev.glowline.reel.client.ReelClient;
import dev.glowline.strip.client.ChevronDrawing;
import dev.glowline.strip.client.StripGhost;
import dev.glowline.strip.client.StripTint;
import java.util.List;
import java.util.function.Consumer;

/**
 * Glowline's client half, the same on every loader: each loader's client entry point starts it on a client, never on
 * a dedicated server, each feature's client half hands the game what it draws by, and the integrations only a client
 * has are entered where their mods are loaded ({@link Compat}).
 */
public final class GlowlineClient {
    /** Every feature's client half, each handing the game what it draws by through the loader's client platform. */
    private static final List<Consumer<ClientPlatform>> FEATURES = List.of(StripTint::register,
        StripGhost::register, ChevronDrawing::register, PanelClient::register, GlowlineCommand::register,
        GlowlineSettingsScreen::register, ReelClient::register);

    private GlowlineClient() {
    }

    /** Starts the client half on the loader whose client platform is given. */
    public static void init(ClientPlatform platform) {
        FEATURES.forEach(feature -> feature.accept(platform));
        Compat.initClient(platform, platform::isModLoaded);
    }
}

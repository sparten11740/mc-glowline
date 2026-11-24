package dev.glowline.compat.modmenu.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.glowline.client.GlowlineSettingsScreen;

/**
 * Mod Menu's way to a player's own Glowline settings on Fabric: its button for Glowline's settings opens their screen
 * ({@link GlowlineSettingsScreen}). Found by Mod Menu itself, through Glowline's {@code modmenu} entry point, only
 * where Mod Menu is installed.
 */
public final class ModMenuPlugin implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return GlowlineSettingsScreen::new;
    }
}

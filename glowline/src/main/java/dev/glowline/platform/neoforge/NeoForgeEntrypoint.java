package dev.glowline.platform.neoforge;

import dev.glowline.Glowline;
import dev.glowline.client.GlowlineClient;
import dev.glowline.platform.forgelike.ForgelikePlatform;
import dev.glowline.platform.forgelike.client.ForgelikeClientPlatform;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

/**
 * Starts Glowline on NeoForge, which makes one of these as it loads the mod, on the client and on a server; on a client
 * its client half too, which a server never loads.
 */
@Mod(Glowline.MOD_ID)
public final class NeoForgeEntrypoint {
    public NeoForgeEntrypoint(IEventBus modBus, Dist dist) {
        Glowline.init(new ForgelikePlatform("NeoForge", modBus));
        if (dist.isClient()) {
            GlowlineClient.init(new ForgelikeClientPlatform(modBus));
        }
    }
}

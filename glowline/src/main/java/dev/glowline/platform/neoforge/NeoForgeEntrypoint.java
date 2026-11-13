package dev.glowline.platform.neoforge;

import dev.glowline.Glowline;
import net.neoforged.fml.common.Mod;

/** Starts Glowline on NeoForge, which makes one of these as it loads the mod, on the client and on a server. */
@Mod(Glowline.MOD_ID)
public final class NeoForgeEntrypoint {
    public NeoForgeEntrypoint() {
        Glowline.init("NeoForge");
    }
}

package dev.glowline.platform.fabric;

import dev.glowline.Glowline;
import net.fabricmc.api.ModInitializer;

/** Starts Glowline on Fabric, on the client and on a dedicated server (fabric.mod.json's main entry point). */
public final class FabricEntrypoint implements ModInitializer {
    @Override
    public void onInitialize() {
        Glowline.init(new FabricPlatform());
    }
}

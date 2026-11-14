package dev.glowline.platform.fabric.client;

import dev.glowline.client.GlowlineClient;
import net.fabricmc.api.ClientModInitializer;

/** Starts Glowline's client half on Fabric, as fabric.mod.json's client entry point, on a client only. */
public final class FabricClientEntrypoint implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        GlowlineClient.init(new FabricClientPlatform());
    }
}

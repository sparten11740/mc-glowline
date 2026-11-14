package dev.glowline.platform.forge;

import dev.glowline.Glowline;
import dev.glowline.client.GlowlineClient;
import dev.glowline.platform.forgelike.ForgelikePlatform;
import dev.glowline.platform.forgelike.client.ForgelikeClientPlatform;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

/**
 * Starts Glowline on Forge 1.20.1, which makes one of these as it loads the mod, on the client and on a server. Its
 * constructor takes nothing: NeoForge 47.1, which also loads this jar, cannot fill the constructor parameters Forge
 * 47.3.10 and later can, and crashes on them (docs/plan.md 2.1). What it needs later comes from
 * {@code FMLJavaModLoadingContext.get()}.
 */
@Mod(Glowline.MOD_ID)
public final class ForgeEntrypoint {
    public ForgeEntrypoint() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        Glowline.init(new ForgelikePlatform("Forge", modBus));
        if (FMLEnvironment.dist.isClient()) {
            GlowlineClient.init(new ForgelikeClientPlatform(modBus));
        }
    }
}

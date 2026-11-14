package dev.glowline.platform.fabric.client;

import dev.glowline.strip.Strips;
//? if >=26.1 {
/*import dev.glowline.strip.client.StripTintSource;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
*///?} else {
import dev.glowline.strip.client.StripTint;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
//?}
import net.fabricmc.api.ClientModInitializer;

/**
 * Glowline's client half on Fabric (fabric.mod.json's client entry point): it gives the game the strip's tint, as a
 * block colour up to 1.21.11 and as a tint source from 26.1.
 */
public final class FabricClientEntrypoint implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        //? if >=26.1 {
        /*BlockColorRegistry.register(List.of(new StripTintSource()), Strips.block());
        *///?} else {
        ColorProviderRegistry.BLOCK.register((state, level, pos, tintIndex) -> StripTint.at(level, pos),
            Strips.block());
        //?}
    }
}

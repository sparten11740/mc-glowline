package dev.glowline.platform.fabric.client;

import dev.glowline.client.BlockTint;
import dev.glowline.client.ClientPlatform;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
//? if >=26.1 {
/*import dev.glowline.client.TintSource;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
*///?} else
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;

/**
 * Glowline's client platform on Fabric, which takes tints at once, as the client starts: as a block colour up to
 * 1.21.11, as a tint source from 26.1.
 */
final class FabricClientPlatform implements ClientPlatform {
    @Override
    public void tint(Supplier<? extends Block> block, BlockTint tint) {
        //? if >=26.1 {
        /*BlockColorRegistry.register(List.of(new TintSource(tint)), block.get());
        *///?} else
        ColorProviderRegistry.BLOCK.register((state, level, pos, index) -> tint.at(level, pos), block.get());
    }
}

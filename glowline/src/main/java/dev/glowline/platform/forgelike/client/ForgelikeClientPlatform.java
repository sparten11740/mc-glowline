package dev.glowline.platform.forgelike.client;

import dev.glowline.client.BlockTint;
import dev.glowline.client.ClientPlatform;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.block.Block;
//? if >=26.1
/*import dev.glowline.client.TintSource;*/
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
//?} else {
/*import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
*///?}

/**
 * Glowline's client platform on NeoForge and Forge, made by the entry point only on a client. Tints are handed to the
 * game as it registers colour handlers: as a block colour up to 1.21.11, as a tint source from 26.1.
 */
public final class ForgelikeClientPlatform implements ClientPlatform {
    /** Every tint asked for, with its block, to hand to the game as it registers colour handlers. */
    private final List<Tinted> tints = new ArrayList<>();

    public ForgelikeClientPlatform(IEventBus modBus) {
        modBus.addListener(this::registerTints);
    }

    @Override
    public void tint(Supplier<? extends Block> block, BlockTint tint) {
        tints.add(new Tinted(block, tint));
    }

    //? if >=26.1 {
    /*private void registerTints(RegisterColorHandlersEvent.BlockTintSources event) {
        tints.forEach(tinted -> event.register(List.of(new TintSource(tinted.tint())), tinted.block().get()));
    }
    *///?} else {
    private void registerTints(RegisterColorHandlersEvent.Block event) {
        tints.forEach(tinted -> event.register((state, level, pos, index) -> tinted.tint().at(level, pos),
            tinted.block().get()));
    }
    //?}

    /** A tint asked for, and the block it draws. */
    private record Tinted(Supplier<? extends Block> block, BlockTint tint) {
    }
}

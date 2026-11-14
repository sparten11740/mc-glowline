package dev.glowline.platform.forgelike.client;

import dev.glowline.strip.Strips;
//? if >=26.1 {
/*import dev.glowline.strip.client.StripTintSource;
import java.util.List;
*///?} else
import dev.glowline.strip.client.StripTint;
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
//?} else {
/*import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
*///?}

/**
 * Glowline's client half on NeoForge and Forge, set going by the entry point only on a client: it gives the game the
 * strip's tint as the colour handlers are registered, as a block colour up to 1.21.11 and as a tint source from 26.1.
 */
public final class ForgelikeClient {
    private ForgelikeClient() {
    }

    /** Listens on the mod's event bus for the colour handlers to be registered. */
    public static void start(IEventBus modBus) {
        modBus.addListener(ForgelikeClient::registerTints);
    }

    //? if >=26.1 {
    /*private static void registerTints(RegisterColorHandlersEvent.BlockTintSources event) {
        event.register(List.of(new StripTintSource()), Strips.block());
    }
    *///?} else {
    private static void registerTints(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> StripTint.at(level, pos), Strips.block());
    }
    //?}
}

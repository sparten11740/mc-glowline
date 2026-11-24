package dev.glowline.client;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.function.BiConsumer;
import net.minecraft.network.chat.Component;

/**
 * A command a player types that their own client answers, sending the server nothing, so it works on any server: built
 * for whatever source each loader gives its client commands, and told how to answer the player who typed it.
 */
public interface ClientCommand {
    /** The command, for a loader's source of client commands, answering the player through the means given. */
    <S> LiteralArgumentBuilder<S> tree(BiConsumer<S, Component> answer);
}

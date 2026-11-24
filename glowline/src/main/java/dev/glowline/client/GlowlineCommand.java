package dev.glowline.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.glowline.Glowline;
import java.util.function.BiConsumer;
import net.minecraft.network.chat.Component;

/**
 * {@code /glowline}, a player's own settings typed in game, answered by their client alone (docs/plan.md 4.6): {@code
 * /glowline reach} says how far the coloured light a light renderer casts from a run reaches ({@link LightReach}),
 * {@code /glowline reach <blocks>} sets it for a strip glowing full, from 1 to 12, and {@code /glowline reach default}
 * puts it back to the default, 6. Each answers with the reach as it now is.
 */
public final class GlowlineCommand implements ClientCommand {
    /** The words a player types, and the name of the number they give. */
    private static final String COMMAND = Glowline.MOD_ID;
    private static final String REACH = "reach";
    private static final String DEFAULT = "default";
    private static final String BLOCKS = "blocks";

    /** Hands the game the command, as a client half's feature does what it draws by. */
    public static void register(ClientPlatform platform) {
        platform.clientCommand(new GlowlineCommand());
    }

    @Override
    public <S> LiteralArgumentBuilder<S> tree(BiConsumer<S, Component> answer) {
        return LiteralArgumentBuilder.<S>literal(COMMAND).then(LiteralArgumentBuilder.<S>literal(REACH)
            .executes(context -> reach(context, answer))
            .then(LiteralArgumentBuilder.<S>literal(DEFAULT).executes(context -> reset(context, answer)))
            .then(RequiredArgumentBuilder.<S, Integer>argument(BLOCKS,
                    IntegerArgumentType.integer(LightReach.NEAREST, LightReach.FARTHEST))
                .executes(context -> reach(context, answer, IntegerArgumentType.getInteger(context, BLOCKS)))));
    }

    /** Sets how far a strip glowing full has its coloured light reach, and says so. */
    private static <S> int reach(CommandContext<S> context, BiConsumer<S, Component> answer, int blocks) {
        LightReach.set(blocks);
        return reach(context, answer);
    }

    /** Puts how far a strip glowing full has its coloured light reach back to the default, and says so. */
    private static <S> int reset(CommandContext<S> context, BiConsumer<S, Component> answer) {
        LightReach.reset();
        return reach(context, answer);
    }

    /** Says how far a strip glowing full has its coloured light reach now. */
    private static <S> int reach(CommandContext<S> context, BiConsumer<S, Component> answer) {
        answer.accept(context.getSource(), LightReach.said(LightReach.atFull()));
        return 1;
    }
}

package dev.glowline.client;

import dev.glowline.Glowline;
import dev.glowline.strip.rules.Glow;
import net.minecraft.network.chat.Component;

/**
 * How far the coloured light a light renderer casts from a run reaches, a player's own setting (docs/plan.md 4.6, Jan,
 * 23 Nov 2026): so many blocks from a strip glowing full, from 1 to 12, a dimmer glow reaching shorter in proportion;
 * by default 12, as far as the strips' own light. Set shorter, the colours of runs lying near each other mix less on
 * what lies between them, and the light renderer has fewer pixels to light; the strips' own light, which keeps monsters
 * away, reaches as far as ever. In config/glowline-client.json as {@code lightReach} ({@link ClientSettings}), and set
 * in game on the settings screen's slider ({@link GlowlineSettingsScreen}) or by {@code /glowline reach}
 * ({@link GlowlineCommand}).
 */
public final class LightReach {
    /** The farthest a strip glowing full may be set to reach, in blocks, as far as its own light, and the nearest. */
    public static final int FARTHEST = Glow.FULL.light();
    public static final int NEAREST = 1;
    /** The setting's name in the player's settings file. */
    private static final String SETTING = "lightReach";
    /** How the reach is said, as lang keys: so many blocks, and so many by default, as far as the strips' light. */
    private static final String SAID = Glowline.MOD_ID + ".reach";
    private static final String SAID_FARTHEST = Glowline.MOD_ID + ".reach.farthest";

    private static int atFull;

    private LightReach() {
    }

    /** How far a glow's coloured light reaches, in blocks, by this player's setting. */
    public static float of(Glow glow) {
        return of(glow, atFull());
    }

    /** How far a glow's coloured light reaches, in blocks, set to reach so far glowing full: shorter, dimmer. */
    static float of(Glow glow, int atFull) {
        return glow.light() * atFull / (float) FARTHEST;
    }

    /** How far this player has a strip glowing full reach, in blocks. */
    public static int atFull() {
        if (atFull == 0) {
            atFull = read(ClientSettings.text(SETTING, Integer.toString(FARTHEST)));
        }
        return atFull;
    }

    /** Sets how far a strip glowing full reaches, in blocks, from the nearest to the farthest, and keeps it. */
    public static void set(int blocks) {
        if (blocks != atFull()) {
            atFull = blocks;
            ClientSettings.set(SETTING, Integer.toString(blocks));
        }
    }

    /** The reach said as the slider and the command say it: so many blocks, and whether as far as the strips' light. */
    public static Component said(int blocks) {
        return Component.translatable(blocks == FARTHEST ? SAID_FARTHEST : SAID, blocks);
    }

    private static int read(String named) {
        try {
            int blocks = Integer.parseInt(named.trim());
            if (blocks >= NEAREST && blocks <= FARTHEST) {
                return blocks;
            }
        } catch (NumberFormatException e) {
            Glowline.LOG.debug("Glowline's light reach is not a number: {}", named);
        }
        Glowline.LOG.warn("Glowline takes a light reach of {} to {} blocks, not {}, so it reaches as far as ever",
            NEAREST, FARTHEST, named);
        return FARTHEST;
    }
}

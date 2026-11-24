package dev.glowline.client;

import dev.glowline.Glowline;
import dev.glowline.strip.rules.Glow;
import net.minecraft.network.chat.Component;

/**
 * How far the coloured light a light renderer casts from a run reaches, a player's own setting (docs/plan.md 4.6, Jan,
 * 23 Nov 2026): so many blocks from a strip glowing full, from 1 to 12, a dimmer glow reaching shorter in proportion;
 * by default 6, half as far as the strips' own light, so the colours of runs lying near each other mix less on what lies
 * between them and the light renderer has fewer pixels to light (Jan, 24 Nov 2026, after a 4K test on Windows: 16 runs
 * 66 to 83 frames a second, 256 lights 31 to 64). The strips' own light, which keeps monsters away, reaches as far as
 * ever. In config/glowline-client.json as {@code lightReach} ({@link ClientSettings}): {@code default} until the player
 * sets a number, so a later default reaches them too; set in game on the settings screen's slider
 * ({@link GlowlineSettingsScreen}) or by {@code /glowline reach} ({@link GlowlineCommand}).
 */
public final class LightReach {
    /** The farthest a strip glowing full may be set to reach, in blocks, as far as its own light, and the nearest. */
    public static final int FARTHEST = Glow.FULL.light();
    public static final int NEAREST = 1;
    /** How far a strip glowing full reaches for a player who has set nothing, in blocks. */
    public static final int DEFAULT = 6;
    /** The setting's name in the player's settings file, and the word there for the default. */
    private static final String SETTING = "lightReach";
    private static final String DEFAULT_WORD = "default";
    /** How the reach is said, as lang keys: so many blocks; the default; and as far as the strips' own light. */
    private static final String SAID = Glowline.MOD_ID + ".reach";
    private static final String SAID_DEFAULT = Glowline.MOD_ID + ".reach.default";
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
            atFull = read(ClientSettings.text(SETTING, DEFAULT_WORD));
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

    /** Puts the reach back to the default, and keeps it as the default, so a later default reaches this player too. */
    public static void reset() {
        atFull = DEFAULT;
        ClientSettings.set(SETTING, DEFAULT_WORD);
    }

    /** The reach said as the slider and the command say it: so many blocks, the default, or as far as their light. */
    public static Component said(int blocks) {
        String key = blocks == DEFAULT ? SAID_DEFAULT : blocks == FARTHEST ? SAID_FARTHEST : SAID;
        return Component.translatable(key, blocks);
    }

    private static int read(String named) {
        if (named.equals(DEFAULT_WORD)) {
            return DEFAULT;
        }
        try {
            int blocks = Integer.parseInt(named.trim());
            if (blocks >= NEAREST && blocks <= FARTHEST) {
                return blocks;
            }
        } catch (NumberFormatException e) {
            Glowline.LOG.debug("Glowline's light reach is not a number: {}", named);
        }
        Glowline.LOG.warn("Glowline takes a light reach of {} to {} blocks or {}, not {}, so it reaches {}", NEAREST,
            FARTHEST, DEFAULT_WORD, named, DEFAULT);
        return DEFAULT;
    }
}

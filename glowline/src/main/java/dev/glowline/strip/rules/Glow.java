package dev.glowline.strip.rules;

import net.minecraft.util.StringRepresentable;

/**
 * How brightly a strip lights its surroundings, as the light a block gives off: dark (none, so monsters may spawn
 * beside it), low, mid and full, which keeps monsters away even in the Nether. A controller's suns pick it for its run,
 * no brighter than the server allows. A strip's block state keeps it, by these names, which saved worlds hold: one laid
 * before strips had it glows full, as every strip did.
 */
public enum Glow implements StringRepresentable {
    DARK("dark", 0, 0.16F),
    LOW("low", 5, 0.75F),
    MID("mid", 9, 0.875F),
    FULL("full", 12, 1);

    private final String name;
    private final int light;
    private final float looks;

    Glow(String name, int light, float looks) {
        this.name = name;
        this.light = light;
        this.looks = looks;
    }

    /**
     * How bright a strip glowing so looks, as a share of its colour at full: dark still shows its colour faintly, as an
     * LED switched off does; low and mid keep most of it, so a dim strip still looks lit beside what its light falls
     * on, which the game's brightness setting may draw nearly as bright as at full. At half its colour, low looked a
     * dark bar under the wall its own light lit (Jan, 23 Nov 2026).
     */
    public float looks() {
        return looks;
    }

    /** The light it gives off, as a block's light level. */
    public int light() {
        return light;
    }

    /** The weakest redstone signal each lit glow takes: low from 1, mid from 6, full from 11. */
    private static final int SIGNAL_MID = 6;
    private static final int SIGNAL_FULL = 11;

    /**
     * How brightly a redstone signal makes a strip glow: dark at none, so its light goes; else one of the three lit
     * glows, brighter as the signal is stronger, so any signal keeps monsters away.
     */
    public static Glow forSignal(int signal) {
        if (signal <= 0) {
            return DARK;
        }
        if (signal < SIGNAL_MID) {
            return LOW;
        }
        return signal < SIGNAL_FULL ? MID : FULL;
    }

    /** It, or the brightest glow allowed where it is brighter than that. */
    public Glow capped(Glow brightest) {
        return compareTo(brightest) > 0 ? brightest : this;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}

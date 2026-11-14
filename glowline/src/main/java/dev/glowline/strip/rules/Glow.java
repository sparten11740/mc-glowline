package dev.glowline.strip.rules;

import net.minecraft.util.StringRepresentable;

/**
 * How brightly a strip lights its surroundings, as the light a block gives off: dark (none, so monsters may spawn
 * beside it), low, mid and full, which keeps monsters away even in the Nether. A controller's suns pick it for its run,
 * no brighter than the server allows. A strip's block state keeps it, by these names, which saved worlds hold: one laid
 * before strips had it glows full, as every strip did.
 */
public enum Glow implements StringRepresentable {
    DARK("dark", 0),
    LOW("low", 5),
    MID("mid", 9),
    FULL("full", 12);

    private final String name;
    private final int light;

    Glow(String name, int light) {
        this.name = name;
        this.light = light;
    }

    /** The light it gives off, as a block's light level. */
    public int light() {
        return light;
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

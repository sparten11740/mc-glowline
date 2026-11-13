package dev.glowline.strip.rules;

import net.minecraft.util.StringRepresentable;

/**
 * What a strip does at one of its ends: stops there or goes on into a strip on the same face (plain), or goes on round
 * the outside of what it lies on into the strip there, its bar reaching a little past its block to fill the corner
 * (round). A strip's block state keeps one for each end, by these names, which saved worlds hold.
 */
public enum EndKind implements StringRepresentable {
    PLAIN("plain"),
    ROUND("round");

    private final String name;

    EndKind(String name) {
        this.name = name;
    }

    @Override
    public String getSerializedName() {
        return name;
    }
}

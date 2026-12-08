package dev.glowline.strip;

/**
 * One of a strip's colors, as strip_colors.json lists it: its name, as a strip's block entity saves it and never
 * renamed; the item a strip of it is laid from; and its light, as red, green and blue.
 */
public record StripColor(String name, String item, int rgb) {
}

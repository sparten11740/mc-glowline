package dev.glowline.strip.client;

import dev.glowline.client.Boxes;
import dev.glowline.client.ClientPlatform;
import dev.glowline.client.LitDrawing;
import dev.glowline.client.OverLight;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripChevrons;
import dev.glowline.strip.StripStates;
import dev.glowline.strip.rules.StripPath;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Draws the chevrons strips carry ({@link StripChevrons}) each frame: over each strip carrying one within sight, a
 * little arrowhead toward the end it points to, in the colour the strip shows, as bright as it glows. Drawn after the
 * level's translucent blocks, by each version's {@link LitDrawing}, or, while a light renderer lays its light on the
 * picture and draws over it, over that light, as what stands over the world ({@link OverLight#overlay}), so a run
 * Luminel lights beside them does not tint them, nor does stained glass or water behind them. But where Luminel has no
 * moment after translucent blocks to draw them in, on 26.3 should Luminel's mixin there not apply, and in a shader
 * pack's frame, Luminel draws them right after what lies on faces, ahead of those blocks, so there those tint them.
 */
public final class ChevronDrawing {
    /** How far from the player's eyes chevrons are drawn, in blocks. */
    private static final double SIGHT = 64;

    private ChevronDrawing() {
    }

    /** Has the chevrons drawn each frame after the level's translucent blocks, or over a light renderer's light. */
    public static void register(ClientPlatform platform) {
        OverLight.overlay(platform, () -> Boxes.inLevel(now()));
    }

    /** The chevrons' boxes now, in the level, within sight of this client's player. */
    private static List<Boxes.Lit> now() {
        Minecraft game = Minecraft.getInstance();
        ClientLevel level = game.level;
        if (level == null || game.player == null) {
            return List.of();
        }
        Vec3 eyes = game.player.getEyePosition();
        List<Boxes.Lit> lit = new ArrayList<>();
        for (BlockPos strip : StripChevrons.in(level)) {
            if (strip.closerToCenterThan(eyes, SIGHT) && level.getBlockEntity(strip) instanceof StripBlockEntity at) {
                add(lit, strip, at);
            }
        }
        return lit;
    }

    /** Adds the boxes of a strip's chevron, where it carries one still, in its colour as bright as its glow looks. */
    private static void add(List<Boxes.Lit> lit, BlockPos strip, StripBlockEntity entity) {
        StripPath.End end = entity.chevron();
        if (end == null) {
            return;
        }
        float looks = entity.getBlockState().getValue(StripStates.GLOW).looks();
        int rgb = entity.shownColour().rgb();
        int argb = 0xFF000000 | scaled(rgb >> 16, looks) << 16 | scaled(rgb >> 8, looks) << 8 | scaled(rgb, looks);
        StripChevrons.boxes(end).forEach(box -> lit.add(new Boxes.Lit(box.move(strip.getX(), strip.getY(),
            strip.getZ()), argb)));
    }

    /** A colour's channel, 0 to 255 in its lowest byte, scaled by a brightness. */
    private static int scaled(int channel, float brightness) {
        return Math.round((channel & 0xFF) * brightness);
    }
}

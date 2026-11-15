package dev.glowline.compat.luminel.client;

import dev.glowline.Glowline;
import dev.glowline.client.ClientPlatform;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.client.GlowLights;
import dev.glowline.controller.client.RunLights;
import dev.glowline.strip.rules.Glow;
import dev.luminel.api.Light;
import dev.luminel.api.LightGroup;
import dev.luminel.api.LightHandle;
import dev.luminel.api.LuminelApi;
import dev.luminel.api.SegmentLight;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Glowline with Luminel (docs/plan.md 4.6, decision 15): while Luminel draws, a panel's runs cast real coloured light
 * on what is round them, in place of their halo. Each panel keeps a group of Luminel's lights, leased and renewed each
 * frame the panel is drawn, so its light goes soon after it stops being drawn, and cleared once it leaves the client's
 * level (a panel being drawn while any of its light may be seen, though its runs are out of view, as
 * {@link #reach()} asks): one segment light along each straight piece of its runs ({@link RunLights.Shine}), facing out of the face its
 * strips lie on, so a strip on a wall lights the room and not the far side of the wall; in its piece's light this
 * frame, so the modes' flashing limits and calm lights hold in the light cast as well; reaching as far as the run's
 * glow lights blocks. A light is set again only when it changes visibly. Where Luminel draws nothing (no renderer of
 * its own on this client yet), where the run is dark or has no strips, and on a Create contraption, whose world is not
 * the player's, the panel keeps its halo. Entered by {@link dev.glowline.compat.Compat}'s client table where Luminel
 * is loaded.
 */
public final class LuminelSink implements GlowLights.Sink, Consumer<ClientPlatform> {
    /** How long a panel's lights outlast the last frame it was drawn in, in client ticks. */
    private static final int LEASE_TICKS = 10;
    /**
     * The least change a light is set again for: more than so many steps of 255 in a channel of its colour, or more
     * than so much of its intensity, from 0 to 1.
     */
    private static final int COLOUR_STEPS = 1;
    private static final float INTENSITY_STEP = 0.01F;
    /** The brightest a channel of a colour is, as red, green and blue have it. */
    private static final int FULL = 0xFF;
    /** How far each channel of a colour is shifted in 0xRRGGBB. */
    private static final int[] CHANNELS = {16, 8, 0};

    /** Each panel's lights, kept no longer than the panel, which they hold nothing of. */
    private final Map<PanelBlockEntity, Cast> casts = new WeakHashMap<>();

    /** Casts every panel's light through Luminel from now on. */
    @Override
    public void accept(ClientPlatform platform) {
        GlowLights.castThrough(this);
    }

    @Override
    public boolean cast(PanelBlockEntity panel, RunLights.Frame frame) {
        boolean casting = LuminelApi.drawing() && frame.glow().light() > 0 && !frame.pieces().isEmpty()
            && panel.getLevel() == Minecraft.getInstance().level;
        if (!casting) {
            gone(panel);
            return false;
        }
        float reach = Light.reachOfLevel(frame.glow().light());
        BlockPos origin = panel.getBlockPos();
        List<SegmentLight> lights = frame.shines().stream().map(shine -> light(origin, shine, reach)).toList();
        casts.computeIfAbsent(panel, key -> new Cast(LuminelApi.owner(Glowline.MOD_ID).group().lease(LEASE_TICKS)))
            .show(lights);
        return true;
    }

    /** As far as the brightest glow's light reaches while Luminel draws, so a lit floor stays lit looked down at. */
    @Override
    public double reach() {
        return LuminelApi.drawing() ? Light.reachOfLevel(Glow.FULL.light()) : 0;
    }

    @Override
    public void gone(PanelBlockEntity panel) {
        Cast cast = casts.remove(panel);
        if (cast != null) {
            cast.group.clear();
        }
    }

    /**
     * A piece of a run's light as Luminel's, in world blocks from the panel's corner: its colour at full strength, its
     * intensity the piece's brightness now, which carries the glow's looks and the mode's own rise and fall, facing out
     * of the face its strips lie on, where they lie on one.
     */
    private static SegmentLight light(BlockPos origin, RunLights.Shine shine, float reach) {
        int brightest = IntStream.of(CHANNELS).map(shift -> channel(shine.rgb(), shift)).max().orElseThrow();
        SegmentLight light = SegmentLight.between(origin.getX() + shine.from().x, origin.getY() + shine.from().y,
            origin.getZ() + shine.from().z, origin.getX() + shine.to().x, origin.getY() + shine.to().y,
            origin.getZ() + shine.to().z).colour(atFull(shine.rgb(), brightest)).intensity(brightest / (float) FULL)
            .reach(reach);
        Direction face = shine.face();
        return face == null ? light : light.facing(-face.getStepX(), -face.getStepY(), -face.getStepZ());
    }

    /** A colour brightened until its brightest channel is full, keeping its hue; black as it is. */
    private static int atFull(int rgb, int brightest) {
        if (brightest == 0) {
            return rgb;
        }
        return IntStream.of(CHANNELS).map(shift -> Math.round(channel(rgb, shift) * (float) FULL / brightest) << shift)
            .sum();
    }

    /** One channel of a colour, 0 to 255, by how far it is shifted. */
    private static int channel(int rgb, int shift) {
        return rgb >> shift & FULL;
    }

    /**
     * Whether a light differs visibly from the one set: put elsewhere, facing or reaching otherwise, or its colour or
     * intensity changed by more than the least change set again.
     */
    private static boolean changedVisibly(SegmentLight set, SegmentLight light) {
        boolean moved = !set.colour(light.colour()).intensity(light.intensity()).equals(light);
        boolean recoloured = IntStream.of(CHANNELS)
            .anyMatch(shift -> Math.abs(channel(set.colour(), shift) - channel(light.colour(), shift)) > COLOUR_STEPS);
        return moved || recoloured || Math.abs(set.intensity() - light.intensity()) > INTENSITY_STEP;
    }

    /** A panel's lights: their group, and each light's handle and the light it was last set to, piece by piece. */
    private static final class Cast {
        private final LightGroup group;
        private final List<LightHandle> handles = new ArrayList<>();
        private final List<SegmentLight> set = new ArrayList<>();

        Cast(LightGroup group) {
            this.group = group;
        }

        /** Shows these lights now, the group's lease renewed, each set only where it changed visibly. */
        void show(List<SegmentLight> lights) {
            group.renew();
            for (int at = 0; at < lights.size(); at++) {
                place(at, lights.get(at));
            }
            while (handles.size() > lights.size()) {
                handles.remove(handles.size() - 1).remove();
                set.remove(set.size() - 1);
            }
        }

        /** Shows a light as the one at a place: added where none is yet or the last was taken away, else set. */
        private void place(int at, SegmentLight light) {
            if (at == handles.size()) {
                handles.add(group.add(light));
                set.add(light);
            } else if (handles.get(at).removed()) {
                handles.set(at, group.add(light));
                set.set(at, light);
            } else if (changedVisibly(set.get(at), light)) {
                handles.get(at).set(light);
                set.set(at, light);
            }
        }
    }
}

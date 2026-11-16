package dev.glowline.compat.luminel.client;

import dev.glowline.Glowline;
import dev.glowline.client.ClientPlatform;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.client.GlowLights;
import dev.glowline.controller.client.RunLights;
import dev.glowline.strip.rules.Glow;
import dev.luminel.api.Light;
import dev.luminel.api.LightGroup;
import dev.luminel.api.LuminelApi;
import dev.luminel.api.SegmentLight;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Glowline with Luminel (docs/plan.md 4.6, decision 15): while Luminel draws, a panel's runs cast real coloured light
 * on what is round them, in place of their halo. Each panel keeps a group of Luminel's lights, given whole each frame
 * the panel is drawn, as its modes move its light frame by frame, which renews the group's lease, so its light goes
 * soon after it stops being drawn, and cleared once it leaves the client's level (a panel being drawn while any of its
 * light may be seen, though its runs are out of view, as {@link #reach()} asks): one segment light along each straight
 * piece of its runs ({@link RunLights.Shine}), facing out of the face its strips lie on, so a strip on a wall lights
 * the room and not the far side of the wall; in its piece's light this frame, its true colour, so the modes' flashing
 * limits and calm lights hold in the light cast as well; reaching as far as the run's glow lights blocks. A piece
 * whose light Luminel did not draw in the last frame, past its cap or while it waits for its shadow, keeps its halo.
 * Where Luminel draws nothing (under a shader pack it leaves alone, say), where the run is dark or has no strips, and
 * on a Create contraption, whose world is not the player's, the panel keeps all its halo. Entered by {@link
 * dev.glowline.compat.Compat}'s client table where Luminel is loaded.
 */
public final class LuminelSink implements GlowLights.Sink, Consumer<ClientPlatform> {
    /** How long a panel's lights outlast the last frame it was drawn in, in client ticks. */
    private static final int LEASE_TICKS = 10;

    /** Each panel's lights, kept no longer than the panel, which they hold nothing of. */
    private final Map<PanelBlockEntity, LightGroup> groups = new WeakHashMap<>();

    /** Casts every panel's light through Luminel from now on. */
    @Override
    public void accept(ClientPlatform platform) {
        GlowLights.castThrough(this);
    }

    @Override
    public GlowLights.Cast cast(PanelBlockEntity panel, RunLights.Frame frame) {
        boolean casting = LuminelApi.drawing() && frame.glow().light() > 0 && !frame.pieces().isEmpty()
            && panel.getLevel() == Minecraft.getInstance().level;
        if (!casting) {
            gone(panel);
            return GlowLights.Cast.NONE;
        }
        float reach = Light.reachOfLevel(frame.glow().light());
        BlockPos origin = panel.getBlockPos();
        LightGroup group = groups.computeIfAbsent(panel,
            key -> LuminelApi.owner(Glowline.MOD_ID).group().lease(LEASE_TICKS));
        group.set(frame.shines().stream().map(shine -> light(origin, shine, reach)).toList());
        return group::drawn;
    }

    /** As far as the brightest glow's light reaches while Luminel draws, so a lit floor stays lit looked down at. */
    @Override
    public double reach() {
        return LuminelApi.drawing() ? Light.reachOfLevel(Glow.FULL.light()) : 0;
    }

    @Override
    public void gone(PanelBlockEntity panel) {
        LightGroup group = groups.remove(panel);
        if (group != null) {
            group.clear();
        }
    }

    /**
     * A piece of a run's light as Luminel's, in world blocks from the panel's corner: in the piece's light now, which
     * carries the glow's looks and the mode's own rise and fall, facing out of the face its strips lie on, where they
     * lie on one.
     */
    private static SegmentLight light(BlockPos origin, RunLights.Shine shine, float reach) {
        SegmentLight light = SegmentLight.between(origin.getX() + shine.from().x, origin.getY() + shine.from().y,
            origin.getZ() + shine.from().z, origin.getX() + shine.to().x, origin.getY() + shine.to().y,
            origin.getZ() + shine.to().z).colour(shine.rgb()).reach(reach);
        Direction face = shine.face();
        return face == null ? light : light.facing(-face.getStepX(), -face.getStepY(), -face.getStepZ());
    }
}

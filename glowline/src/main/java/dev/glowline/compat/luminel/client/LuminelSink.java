package dev.glowline.compat.luminel.client;

import dev.glowline.Glowline;
import dev.glowline.client.ClientPlatform;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.client.GlowLights;
import dev.glowline.controller.client.RunLights;
import dev.luminel.api.Light;
import dev.luminel.api.LightGroup;
import dev.luminel.api.LuminelApi;
import dev.luminel.api.SegmentLight;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * Glowline with Luminel (docs/plan.md 4.6, decision 15): while Luminel draws, a panel's runs cast real coloured light
 * on what is round them, in place of their halo. Each panel keeps a group of Luminel's lights, given whole each client
 * tick of the panel, whether or not it is in view, so its light goes on falling on what is in view though the panel and
 * its runs are not; that renews the group's lease, so its light goes soon after the panel stops ticking, and the group
 * is cleared once the panel leaves the client's level. Luminel eases each light's colour and brightness from one tick
 * to the next, frame by frame, so the modes move in it as smoothly as on the strips. One segment light along each
 * straight piece of its runs ({@link RunLights.Shine}), facing out of its strips' face or corner, so a strip on a wall
 * lights the room and not the far side of the wall; in its piece's light this tick, its true colour, which fades over
 * a few ticks whatever changes it, so the modes' flashing limits and calm lights hold in the light cast as well;
 * reaching as far as the run's glow lights blocks, the brighter look's while one fades into another; and
 * standing in for the game light its strips give off ({@link Light#standingIn}), so the floor beside a light-blue run
 * reads blue rather than pale cyan under the strips' own warm white, though the world keeps their light for mob
 * spawning. Every piece stands in: a run casts light only while it glows, its strips then giving off game light, and
 * Luminel reads each block's light from the world and passes over one giving none (a dark run's, while a brighter sun
 * is previewed on it), so asking strip by strip would change nothing seen. Each piece stops just short of its strips'
 * ends, so it stands in for its own strips alone and not for a torch or a lamp just past a run's end. A piece keeps its
 * halo as strongly as Luminel did not draw its light in the frame drawn ({@link LightGroup#shown}), so the halo of a
 * piece left out past Luminel's cap, or waiting for its shadow, fades back as its light fades out, and out as it fades
 * in; the halos are drawn at Luminel's moment once it has laid its light on the picture ({@link
 * LuminelApi#afterLights}), over that light, while Luminel says it will call it, else within the frame's pass, as
 * without Luminel. Where Luminel draws nothing (under a shader pack it leaves alone, say), where the run is dark or has
 * no strips, and on a Create contraption, whose world is not the player's, the panel keeps all its halo. Entered by
 * {@link dev.glowline.compat.Compat}'s client table where Luminel is loaded.
 */
public final class LuminelSink implements GlowLights.Sink, Consumer<ClientPlatform> {
    /** How long a panel's lights outlast its last client tick, in client ticks, should nothing take them away. */
    private static final int LEASE_TICKS = 10;
    /**
     * How far short of its strips' ends a piece's light stops, in blocks: half a pixel, past the sixty-fourth of a
     * block within which Luminel has a light touch a block and stand in for it too, so a piece ending where its last
     * strip ends stands in for that strip's block alone and not the one beyond, a torch or the block a run turns up a
     * wall against; far too little to see in its light.
     */
    private static final double SHORT_OF_ENDS = 1 / 32.0;

    /** Each panel's lights, kept no longer than the panel, which they hold nothing of. */
    private final Map<PanelBlockEntity, LightGroup> groups = new WeakHashMap<>();

    /** Casts every panel's light through Luminel from now on. */
    @Override
    public void accept(ClientPlatform platform) {
        GlowLights.castThrough(this);
    }

    @Override
    public void cast(PanelBlockEntity panel, RunLights.Frame frame) {
        boolean casting = LuminelApi.drawing() && frame.glow().light() > 0 && !frame.pieces().isEmpty()
            && panel.getLevel() == Minecraft.getInstance().level;
        if (!casting) {
            gone(panel);
            return;
        }
        float reach = Light.reachOfLevel(frame.glow().light());
        BlockPos origin = panel.getBlockPos();
        LightGroup group = groups.computeIfAbsent(panel,
            key -> LuminelApi.owner(Glowline.MOD_ID).group().lease(LEASE_TICKS));
        group.set(frame.shines().stream().map(shine -> light(origin, shine, reach)).toList());
    }

    @Override
    public GlowLights.Shown shown(PanelBlockEntity panel) {
        LightGroup group = groups.get(panel);
        return group == null ? GlowLights.Shown.NONE : group::shown;
    }

    @Override
    public void gone(PanelBlockEntity panel) {
        LightGroup group = groups.remove(panel);
        if (group != null) {
            group.clear();
        }
    }

    /**
     * While Luminel's own renderer lays its light on the picture, and so calls what is drawn after it: not with no
     * backend, under Veil, or where a shader pack draws the light or none is drawn.
     */
    @Override
    public boolean drawsOverLight() {
        return LuminelApi.status().afterLights();
    }

    /** At Luminel's moment once its light is laid on the picture, the game's model-view holding the level's view. */
    @Override
    public void drawingOverLight(Runnable drawing) {
        LuminelApi.afterLights(frame -> drawing.run());
    }

    /**
     * A piece of a run's light as Luminel's, in world blocks from the panel's corner, stopping just short of its ends:
     * in the piece's light now, which carries the glow's looks and the mode's own rise and fall, standing in for its
     * strips' game light, facing as the piece faces, out of its strips' face or corner.
     */
    private static SegmentLight light(BlockPos origin, RunLights.Shine shine, float reach) {
        Vec3 corner = Vec3.atLowerCornerOf(origin);
        Vec3 along = shine.to().subtract(shine.from());
        double length = along.length();
        Vec3 inset = length > 2 * SHORT_OF_ENDS ? along.scale(SHORT_OF_ENDS / length) : Vec3.ZERO;
        Vec3 from = corner.add(shine.from()).add(inset);
        Vec3 to = corner.add(shine.to()).subtract(inset);
        SegmentLight light = SegmentLight.between(from.x, from.y, from.z, to.x, to.y, to.z).colour(shine.rgb())
            .reach(reach).standingIn(true);
        Vec3 facing = shine.facing();
        return facing == null ? light : light.facing(facing.x, facing.y, facing.z);
    }
}

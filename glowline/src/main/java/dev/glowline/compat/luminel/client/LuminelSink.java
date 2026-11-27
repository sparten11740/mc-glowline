package dev.glowline.compat.luminel.client;

import dev.glowline.Glowline;
import dev.glowline.client.ClientPlatform;
import dev.glowline.client.DrawingClock;
import dev.glowline.client.LightReach;
import dev.glowline.client.OverLight;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.client.GlowLights;
import dev.glowline.controller.client.RunLights;
import dev.glowline.controller.rules.Mode;
import dev.glowline.strip.rules.Glow;
import dev.luminel.api.Light;
import dev.luminel.api.LightGroup;
import dev.luminel.api.LitFrame;
import dev.luminel.api.LitQuads;
import dev.luminel.api.LuminelApi;
import dev.luminel.api.SegmentLight;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Glowline with Luminel (docs/plan.md 4.6, decision 15): while Luminel draws, a panel's runs cast real coloured light
 * on what is round them, in place of their halo. Each panel keeps a group of Luminel's lights, given whole each client
 * tick of the panel, whether or not it is in view, so its light goes on falling on what is in view though the panel and
 * its runs are not; that renews the group's lease, so its light goes soon after the panel stops ticking, and the group
 * is given up once the panel leaves the client's level, kept a moment for what casts the same run's light next to take
 * on ({@link GivenUpGroups}), so a run changing hands keeps its lights as they were, else taken away as its lease runs
 * out; made for that level so Luminel clears it too as the client leaves, only ever for the client's own level, so a
 * contraption's world casts none. Luminel eases each light's colour
 * and brightness from one tick
 * to the next, frame by frame, so the modes move in it as smoothly as on the strips. One segment light along each
 * straight piece of its runs ({@link RunLights.Shine}), facing out of its strips' face or corner, so a strip on a wall
 * lights the room and not the far side of the wall; in its piece's light this tick, its true colour, running from the
 * light at its one end to that at its other, so a rainbow or a chase lights the wall beside it without steps where its
 * pieces meet, which fades over a few ticks whatever changes it, so the modes' flashing limits and calm lights hold in
 * the light cast as well; reaching
 * as far as the run's glow lights blocks, the brighter look's while one fades into another; and standing in for the
 * game light its strips give off ({@link Light#standingIn}), so the floor beside a light-blue run reads blue rather
 * than pale cyan under the strips' own warm white, though the world keeps their light for mob spawning. Every piece
 * stands in: a run casts light only while it glows, its strips then giving off game light, and Luminel reads each
 * block's light from the world and passes over one giving none (a dark run's, while a brighter sun is previewed on it),
 * so asking strip by strip would change nothing seen. Each piece reaches right to its strips' ends, as Luminel stands a
 * segment in for none of the blocks it only ends against, so a torch or a lamp just past a run's end keeps its own
 * light. A piece keeps its halo as strongly as Luminel did not draw its light in the frame drawn ({@link
 * LightGroup#shown}), so the halo of a piece left out past Luminel's cap, or waiting for its shadow, fades back as its
 * light fades out, and out as it fades in. Luminel is also the light renderer what glows of itself is drawn over
 * ({@link OverLight}), the halos among it: handed to Luminel as quads it draws over its light once it has laid it on
 * the picture, by the one drawing handed to {@link LuminelApi#drawAfterLights}, blended as they are in the frame's
 * pass, what lies on faces ahead of translucent blocks ({@link LitFrame#quads}) and what stands over the world once
 * they are drawn ({@link LitFrame#overlayQuads}), while Luminel's handle on that drawing says it calls it in the frame
 * drawn, else drawn within the frame's pass, as without Luminel.
 * Where Luminel draws nothing (under a shader pack it leaves alone, say), where the run is dark or has no strips, and
 * on a Create contraption, whose world is not the player's, the panel keeps all its halo. A run nothing lights casts
 * its light the same way, its group owned by the run while it is near and given up once it is broken or far, its
 * strips' own colours standing in for their game light as a panel's do. Entered by
 * {@link dev.glowline.compat.Compat}'s client table where Luminel is loaded.
 */
public final class LuminelSink implements GlowLights.Sink, OverLight.Renderer, Consumer<ClientPlatform> {
    /** How long an owner's lights outlast its last client tick, in client ticks, should nothing take them away. */
    private static final int LEASE_TICKS = 10;

    /**
     * Each owner's lights, a panel's or a run's that nothing lights, kept no longer than their owner, with where they
     * were last cast.
     */
    private final Map<Object, Held> held = new WeakHashMap<>();
    /** The groups owners gave up a moment ago, for what casts the same runs' light next to take on. */
    private final GivenUpGroups<LightGroup> givenUp = new GivenUpGroups<>();
    /**
     * Luminel's handle on what is drawn over its light, which says each frame whether Luminel calls it, and stops it;
     * null until that is handed over as the client starts, then asked on the thread drawing. Named in full, as
     * Glowline's own {@code LitDrawing} draws what is not drawn over the light.
     */
    private volatile dev.luminel.api.LitDrawing overLightHandle;

    /** Casts every panel's light through Luminel from now on, and draws over Luminel's light what glows of itself. */
    @Override
    public void accept(ClientPlatform platform) {
        GlowLights.castThrough(this);
        OverLight.drawThrough(this);
    }

    @Override
    public void cast(Object owner, Level level, BlockPos corner, RunLights.Frame frame) {
        boolean casting = LuminelApi.drawing() && frame.glow().light() > 0 && !frame.pieces().isEmpty()
            && level == Minecraft.getInstance().level;
        if (!casting) {
            letGo(owner);
            return;
        }
        PieceOrder order = PieceOrder.of(corner, frame.shines());
        Held lights = held.get(owner);
        if (lights == null) {
            lights = new Held(takenOverOrNew(level, corner, order.shines()));
            held.put(owner, lights);
        }
        lights.castAt(level, corner, order);
        Glow glow = frame.glow();
        float reach = LightReach.of(glow);
        lights.group.set(order.shines().stream().map(shine -> light(corner, shine, glow, reach)).toList());
    }

    /**
     * The group of an owner casting its light the first time: one given up of late whose lights lay over any of the
     * same strips, so a run changing hands keeps its lights as they were, else one anew; leased for as long as an
     * owner's lights outlast its last tick.
     */
    private LightGroup takenOverOrNew(Level level, BlockPos corner, List<RunLights.Shine> shines) {
        LightGroup taken = givenUp.take(level, GivenUpGroups.blocksUnder(corner, shines), DrawingClock.ticks());
        LightGroup group = taken != null ? taken : LuminelApi.owner(Glowline.MOD_ID).group(level);
        return group.lease(LEASE_TICKS);
    }

    /**
     * How strongly each piece's light shows, by the light the order handed over for it ({@link PieceOrder}); for an
     * owner yet to cast, a run changing hands, by the light the last owner gave up over the same strips, still lit
     * until the new owner's tick takes it on, so its halo does not show whole over it meanwhile.
     */
    @Override
    public GlowLights.Shown shown(Object owner, Level level, BlockPos corner, RunLights.Frame frame) {
        Held lights = held.get(owner);
        if (lights != null) {
            return lights::shown;
        }
        double now = DrawingClock.ticks();
        if (level == null || !givenUp.any(now)) {
            return GlowLights.Shown.NONE;
        }
        PieceOrder order = PieceOrder.of(corner, frame.shines());
        LightGroup still = givenUp.find(level, GivenUpGroups.blocksUnder(corner, order.shines()), now);
        return still == null ? GlowLights.Shown.NONE : piece -> still.shown(order.lightOf(piece));
    }

    /**
     * Lets the lights of an owner still there but casting none now go at once, each fading out over three ticks: its
     * run gone dark, Luminel drawing nothing, or its runs empty. No other owner takes that run over meanwhile, so none
     * is kept for one; kept, a run switched dark held its dimmed light still for the lease before it faded on, the
     * floor beside it staying at 33 red for six ticks (27 Nov 2026).
     */
    private void letGo(Object owner) {
        Held lights = held.remove(owner);
        if (lights != null) {
            lights.group.clear();
        }
    }

    /**
     * Gives an owner's lights up: kept a moment, its lease cut to a little longer, for what casts the same run's light
     * next to take on as they are (see {@link GivenUpGroups}); else Luminel takes them away as the lease runs out, each
     * fading out over three ticks.
     */
    @Override
    public void gone(Object owner) {
        Held lights = held.remove(owner);
        if (lights == null) {
            return;
        }
        lights.group.lease(GivenUpGroups.LEASED_TICKS);
        Level level = lights.level.get();
        if (level != null) {
            givenUp.add(lights.group, level, GivenUpGroups.blocksUnder(lights.corner, lights.order.shines()),
                DrawingClock.ticks());
        }
    }

    /**
     * An owner's lights, and where they were last cast: in which level, held weakly, as the level holds the panel that
     * keys them, from which corner, and the pieces in the order handed over.
     */
    private static final class Held {
        final LightGroup group;
        WeakReference<Level> level = new WeakReference<>(null);
        BlockPos corner = BlockPos.ZERO;
        PieceOrder order = PieceOrder.of(BlockPos.ZERO, List.of());

        Held(LightGroup group) {
            this.group = group;
        }

        /** Notes where the lights are cast now. */
        void castAt(Level castIn, BlockPos castFrom, PieceOrder castInOrder) {
            if (level.get() != castIn) {
                level = new WeakReference<>(castIn);
            }
            corner = castFrom;
            order = castInOrder;
        }

        /** How strongly a piece of the frame's light shows, by the light handed over for it; 0 for one with none. */
        float shown(int piece) {
            return group.shown(order.lightOf(piece));
        }
    }

    /**
     * While Luminel calls what is drawn over its light in the frame being drawn, as its handle says: while its own
     * renderer lays its light on the picture, an answer that holds for the whole frame from its start (not with no
     * backend, under Veil, or where a shader pack draws the light or none is drawn); never before that drawing is
     * handed over, as the client starts; and never again once Luminel has stopped calling it, which it does for good:
     * once the drawing has thrown in Luminel's call, which Luminel logs, as only Glowline's reading of the frame can,
     * before what the features hand over is written, {@link OverLight} catching a failure in that itself; or once
     * Glowline has stopped it ({@link #stopDrawingOverLight}), as it does then. So what waits for that call is drawn
     * within the frame's pass whenever Luminel will not make it, but in the one frame the drawing fails in, which may
     * show some of it in both places or in neither ({@link OverLight.Renderer#drawsOverLight}).
     */
    @Override
    public boolean drawsOverLight() {
        dev.luminel.api.LitDrawing handed = overLightHandle;
        return handed != null && handed.called();
    }

    /**
     * Hands Luminel, once, what it calls each frame once its light is laid on the picture, keeping its handle, as each
     * hand-over would be another drawing: writing into the batches of quads Luminel then draws over that light, blended
     * by their opacity ({@link #batches}), from where the frame's camera is, those past the most it draws in a frame,
     * every mod's and every batch's together, dropped.
     */
    @Override
    public void drawingOverLight(BiConsumer<OverLight.Batches, Vec3> drawing) {
        overLightHandle = LuminelApi.drawAfterLights(frame -> drawing.accept(batches(frame),
            new Vec3(frame.cameraX(), frame.cameraY(), frame.cameraZ())));
    }

    /** Stops Luminel calling what is drawn over its light, by its handle, from the next frame. */
    @Override
    public void stopDrawingOverLight() {
        dev.luminel.api.LitDrawing handed = overLightHandle;
        if (handed != null) {
            handed.remove();
        }
    }

    /**
     * A frame of Luminel's batches of quads drawn over its light, as Glowline's: what lies on faces into its quads,
     * which it draws ahead of translucent blocks, so water and stained glass in front show it through; what stands over
     * the world into its overlay quads, which it draws once they are, so it shows in front of those behind it.
     */
    private static OverLight.Batches batches(LitFrame frame) {
        return new OverLight.Batches(overLight(frame, frame.quads()), overLight(frame, frame.overlayQuads()));
    }

    /**
     * A batch of the quads a frame of Luminel's draws over its light, taking corners from the camera: each moved back
     * to its place in the world, where Luminel takes it, by where the frame's camera is, which Luminel takes off again;
     * with room for as many more quads as Luminel says the frame takes, every mod's and every batch's together, a quad
     * begun among them ({@link LitQuads#room}), past which it drops each quad.
     */
    private static VertexSink overLight(LitFrame frame, LitQuads quads) {
        return new VertexSink() {
            @Override
            public void vertex(float x, float y, float z, int argb) {
                quads.corner(frame.cameraX() + x, frame.cameraY() + y, frame.cameraZ() + z, argb);
            }

            @Override
            public boolean room(int more) {
                return quads.room(more);
            }
        };
    }

    /**
     * A piece's light as a share of how bright its glow looks, so it carries the mode's own rise and fall and a
     * dimmer's step within its glow alone: the glow's own brightness Luminel takes from the strips' game light, which
     * the light stands in for, and from its reach, so a mid glow handed as it is drawn would be dimmed twice.
     */
    static int ofItsGlow(int rgb, Glow glow) {
        return Mode.scaled(rgb, 1 / glow.looks());
    }

    /**
     * A piece of a run's light as Luminel's, in world blocks from its owner's corner, end to end: its light running
     * from the piece's at one end to its light at the other, each as its glow shows it ({@link #ofItsGlow}), so pieces
     * meeting along a stretch meet in one light; standing in for its strips' game light at their glow's level, reaching
     * as far as the player has it reach ({@link LightReach}), as far as that light does unless they set it shorter;
     * facing as the piece faces, out of its strips' face or corner.
     */
    static SegmentLight light(BlockPos origin, RunLights.Shine shine, Glow glow, float reach) {
        Vec3 corner = Vec3.atLowerCornerOf(origin);
        Vec3 from = corner.add(shine.from());
        Vec3 to = corner.add(shine.to());
        SegmentLight light = SegmentLight.between(from.x, from.y, from.z, to.x, to.y, to.z)
            .colours(ofItsGlow(shine.fromRgb(), glow), ofItsGlow(shine.toRgb(), glow))
            .standingInFor(glow.light()).reach(reach);
        Vec3 facing = shine.facing();
        return facing == null ? light : light.facing(facing.x, facing.y, facing.z);
    }
}

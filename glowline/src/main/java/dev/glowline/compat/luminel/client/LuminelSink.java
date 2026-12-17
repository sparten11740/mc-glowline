package dev.glowline.compat.luminel.client;

import dev.glowline.Glowline;
import dev.glowline.client.ClientPlatform;
import dev.glowline.client.LightReach;
import dev.glowline.client.OverLight;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.client.GlowLights;
import dev.glowline.controller.client.RunLights;
import dev.glowline.controller.client.RunStretches;
import dev.glowline.controller.rules.Mode;
import dev.glowline.mc.Mc;
import dev.glowline.strip.rules.Glow;
import dev.luminel.api.Light;
import dev.luminel.api.KeyedLightGroup;
import dev.luminel.api.LightKey;
import dev.luminel.api.LightStatus;
import dev.luminel.api.LitFrame;
import dev.luminel.api.LitQuads;
import dev.luminel.api.LuminelApi;
import dev.luminel.api.SegmentLight;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Glowline with Luminel (docs/plan.md 4.6, decision 15): while Luminel draws, a panel's runs cast real colored light
 * on what is round them, in place of their halo. Each panel keeps a group of Luminel's lights, given whole each client
 * tick of the panel, whether or not it is in view, so its light goes on falling on what is in view though the panel and
 * its runs are not; that renews the group's lease, so its light goes soon after the panel stops ticking, and the group
 * is cleared once the panel leaves the client's level; made for that level so Luminel clears it too as the client
 * leaves, only ever for the client's own level, so a contraption's world casts none. Each light is kept by where it
 * lies ({@link LightKey#byPlace}), every owner's group sharing keys, so a light let go, fading out, is taken
 * on as it is by what casts the same piece next, from whichever corner and either way round it is laid out: a run
 * changing hands keeps its lights as they were. Luminel eases each light's
 * color and brightness from one tick to the next, frame by frame, so the modes move in it as smoothly as on the
 * strips. One segment light along each
 * straight piece of its runs ({@link RunLights.Shine}), facing out of its strips' face or corner, so a strip on a wall
 * lights the room and not the far side of the wall; in its piece's light this tick, its true color, running from the
 * light at its one end to that at its other, so a rainbow or a chase lights the wall beside it without steps where its
 * pieces meet, which fades over a few ticks whatever changes it, so the modes' flashing limits and calm lights hold in
 * the light cast as well; reaching
 * as far as the run's glow lights blocks, the brighter look's while one fades into another; and standing in for the
 * game light its strips give off ({@link Light#standsInFor}), so the floor beside a light-blue run reads blue rather
 * than pale cyan under the strips' own warm white, though the world keeps their light for mob spawning. Every piece
 * stands in: a run casts light only while it glows, its strips then giving off game light, and Luminel reads each
 * block's light from the world and passes over one giving none (a dark run's, while a brighter sun is previewed on it),
 * so asking strip by strip would change nothing seen. Each piece reaches right to its strips' ends, as Luminel stands a
 * segment in for none of the blocks it only ends against, so a torch or a lamp just past a run's end keeps its own
 * light. A piece keeps its halo as strongly as Luminel did not draw its light in the frame drawn ({@link
 * KeyedLightGroup#visibility}), or the light let go that its owner's next cast will take on, so the halo of a piece
 * left out past Luminel's cap, or waiting for its shadow, fades back as its light fades out, and out as it fades in.
 * Luminel is
 * also the light renderer what glows of itself is drawn over ({@link OverLight}), the halos among it: handed to Luminel
 * as quads it draws over its light once it has laid it on the picture, by the one drawing handed to {@link
 * LuminelApi#drawAfterLights}, blended as they are in the frame's pass, what lies on faces ahead of translucent blocks
 * ({@link LitFrame#beforeTranslucents}) and what stands over the world once they are drawn
 * ({@link LitFrame#afterTranslucents}), while
 * Luminel's handle on that drawing says it calls it in the frame drawn, else drawn within the frame's pass, as without
 * Luminel. What the panel draws at full brightness within the frame's pass, its face and the lit bars it shows on its
 * runs, it draws marked full-bright while Luminel keeps that mark ({@link LightStatus#keepsFullBright}), Glowline
 * having said it marks as the client starts ({@link dev.luminel.api.LightOwner#marksFullBright}), so Luminel leaves
 * them as drawn instead of relighting them with the light of the runs round them; where it keeps none, the face is
 * written over its light as well ({@link OverLight#copyOnFaces}).
 * Where Luminel draws nothing (under a shader pack it leaves alone, say), where the run is dark or has no strips, and
 * on a Create contraption, whose world is not the player's, the panel keeps all its halo. A run nothing lights casts
 * its light the same way, its group owned by the run while it is near and given up once it is broken or far, its
 * strips' own colors standing in for their game light as a panel's do. Entered by
 * {@link dev.glowline.compat.Compat}'s client table where Luminel is loaded.
 */
public final class LuminelSink implements GlowLights.Sink, OverLight.Renderer, Consumer<ClientPlatform> {
    /** How long an owner's lights outlast its last client tick, in client ticks, should nothing take them away. */
    private static final int LEASE_TICKS = 10;

    /**
     * Each owner's lights, a panel's or a run's that nothing lights, kept no longer than their owner, with the keys of
     * the pieces it last laid out.
     */
    private final Map<Object, Held> held = new WeakHashMap<>();
    /**
     * Luminel's handle on what is drawn over its light, which says each frame whether Luminel calls it, and stops it;
     * null until that is handed over as the client starts, then asked on the thread drawing. Named in full, as
     * Glowline's own {@code LitDrawing} draws what is not drawn over the light.
     */
    private volatile dev.luminel.api.LitDrawing overLightHandle;

    /**
     * Casts every panel's light through Luminel from now on, draws over Luminel's light what glows of itself, and says
     * Glowline marks what it draws at full brightness.
     */
    @Override
    public void accept(ClientPlatform platform) {
        GlowLights.castThrough(this);
        OverLight.drawThrough(this);
        LuminelApi.owner(Glowline.MOD_ID).marksFullBright(true);
    }

    @Override
    public void cast(Object owner, Level level, BlockPos corner, RunLights.Frame frame) {
        if (!casts(level, frame)) {
            gone(owner);
            return;
        }
        Glow glow = frame.glow();
        float reach = LightReach.of(glow);
        heldFor(owner, level).group.set(LightKey.byPlace(frame.shines().stream()
            .map(shine -> light(corner, shine, glow, reach)).toList()));
    }

    /**
     * Whether a frame casts light through Luminel: while Luminel draws, its runs glowing and holding strips, in the
     * client's own level, not a contraption's.
     */
    private static boolean casts(@Nullable Level level, RunLights.Frame frame) {
        return LuminelApi.drawing() && frame.glow().light() > 0 && !frame.pieces().isEmpty() && level != null
            && level == Minecraft.getInstance().level;
    }

    /**
     * An owner's lights, made the first time it casts or shows them: a group for its level, leased for as long as an
     * owner's lights outlast its last tick, and sharing keys with every owner's, so its first set takes on as they are
     * the lights another let go of a moment ago where the same pieces lie.
     */
    private Held heldFor(Object owner, Level level) {
        return held.computeIfAbsent(owner, newOwner -> new Held(
            LuminelApi.owner(Glowline.MOD_ID).<LightKey>newKeyedGroup(level).lease(LEASE_TICKS).shareKeys(true)));
    }

    /**
     * How strongly each piece's light shows, by its key: the owner's own light, or for an owner yet to cast, a run
     * changing hands, the light the last owner let go over the same strips, which its first cast will take on, so its
     * halo does not show whole over it meanwhile.
     */
    @Override
    public GlowLights.Shown shown(Object owner, Level level, BlockPos corner, RunLights.Frame frame) {
        if (!held.containsKey(owner) && !casts(level, frame)) {
            return GlowLights.Shown.NONE;
        }
        Held lights = heldFor(owner, level);
        List<LightKey> keys = lights.keysFor(corner, frame.pieces());
        return piece -> piece >= 0 && piece < keys.size() ? lights.group.visibility(keys.get(piece)) : 0;
    }

    /**
     * Lets an owner's lights go, each fading out over three ticks: its run gone dark, Luminel drawing nothing, its runs
     * empty, or the owner gone from the client's level. Each stays its piece's while it fades, and at least until the
     * next frame, so what casts the same piece next takes it on as it is: another owner, a run changing hands, or the
     * same one, a run switched off and on again rising from where it fell.
     */
    @Override
    public void gone(Object owner) {
        Held lights = held.remove(owner);
        if (lights != null) {
            lights.group.clear();
        }
    }

    /**
     * An owner's lights, and where the pieces it last laid out lie, by their places in its frame, for the halo to ask
     * each frame how strongly each piece's light shows.
     */
    private static final class Held {
        final KeyedLightGroup<LightKey> group;
        /** The pieces last keyed, as the frame holds them until its runs are walked again, and from which corner. */
        private List<RunStretches.Piece> keyedPieces = List.of();
        private BlockPos keyedFrom = BlockPos.ZERO;
        private List<LightKey> keys = List.of();

        Held(KeyedLightGroup<LightKey> group) {
            this.group = group;
        }

        /** Where a frame's pieces laid out from a corner lie, worked out again only once they are walked again. */
        List<LightKey> keysFor(BlockPos corner, List<RunStretches.Piece> pieces) {
            if (pieces != keyedPieces || !corner.equals(keyedFrom)) {
                keys = pieces.stream().map(piece -> placeOf(corner, piece.from(), piece.to(), piece.facing())).toList();
                keyedPieces = pieces;
                keyedFrom = corner;
            }
            return keys;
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
        return handed != null && handed.calledThisFrame();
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

    /**
     * Luminel's full-bright alpha while it keeps that mark in the frame being drawn, as it says each frame: with its
     * own renderer outside a shader pack, unless the player turned it off; else 0.
     */
    @Override
    public int fullBrightAlpha() {
        return LuminelApi.status().keepsFullBright() ? LuminelApi.FULL_BRIGHT_ALPHA : 0;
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
     * the world into its overlay quads, which it draws once they are, so it shows in front of those behind it. Both
     * take corners by the pose the level is drawn in, which on 1.20.1 is Luminel's whole view of the frame.
     */
    private static OverLight.Batches batches(LitFrame frame) {
        Matrix4f pose = Mc.levelPose(frame.view());
        Matrix4f takenOff = new Matrix4f(pose).invert();
        return new OverLight.Batches(overLight(frame, frame.beforeTranslucents(), takenOff),
            overLight(frame, frame.afterTranslucents(), takenOff), pose);
    }

    /**
     * A batch of the quads a frame of Luminel's draws over its light, taking corners by the pose the level is drawn in:
     * each moved back to its place in the world, where Luminel takes it, by what takes that pose off and by where the
     * frame's camera is, which Luminel takes off again;
     * with room for as many more quads as Luminel says the frame takes, every mod's and every batch's together, a quad
     * begun among them ({@link LitQuads#room}), past which it drops each quad.
     */
    private static VertexSink overLight(LitFrame frame, LitQuads quads, Matrix4f takenOff) {
        Vector3f at = new Vector3f();
        return new VertexSink() {
            @Override
            public void vertex(float x, float y, float z, int argb) {
                takenOff.transformPosition(x, y, z, at);
                quads.corner(frame.cameraX() + at.x, frame.cameraY() + at.y, frame.cameraZ() + at.z, argb);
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
        return lying(origin, shine.from(), shine.to(), shine.facing())
            .colors(ofItsGlow(shine.fromRgb(), glow), ofItsGlow(shine.toRgb(), glow))
            .standsInFor(glow.light()).reach(reach);
    }

    /**
     * Where a piece laid out from a corner lies, as Luminel keeps its light ({@link LightKey#at}): the same whichever
     * owner lays it out, from whichever corner and either way round, as its light is cast ({@link #light}).
     */
    static LightKey placeOf(BlockPos origin, Vec3 from, Vec3 to, @Nullable Vec3 facing) {
        return LightKey.at(lying(origin, from, to, facing));
    }

    /**
     * A segment light lying along a piece, in world blocks from its owner's corner, facing as the piece faces: the one
     * place both a piece's light and its key are worked out from, so the two always agree.
     */
    private static SegmentLight lying(BlockPos origin, Vec3 from, Vec3 to, @Nullable Vec3 facing) {
        Vec3 corner = Vec3.atLowerCornerOf(origin);
        Vec3 one = corner.add(from);
        Vec3 other = corner.add(to);
        SegmentLight light = SegmentLight.between(one.x, one.y, one.z, other.x, other.y, other.z);
        return facing == null ? light : light.facing(facing.x, facing.y, facing.z);
    }
}

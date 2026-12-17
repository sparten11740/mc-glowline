package dev.glowline.compat.luminel.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.Glowline;
import dev.glowline.client.Boxes;
import dev.glowline.client.OverLight;
import dev.glowline.client.TestHandOver;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.client.GlowLights;
import dev.glowline.controller.client.Halos;
import dev.glowline.controller.client.RunLights;
import dev.glowline.controller.rules.Mode;
import dev.glowline.mc.Mc;
import dev.glowline.strip.rules.Glow;
import dev.luminel.api.LightKey;
import dev.luminel.api.LitFrame;
import dev.luminel.api.LitQuads;
import dev.luminel.api.LuminelApi;
import dev.luminel.api.SegmentLight;
import dev.luminel.testkit.TestLuminel;
import dev.luminel.testkit.TestLuminel.Corner;
import dev.luminel.testkit.TestLuminel.Status;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What Glowline writes over Luminel's light reaches Luminel's frame as it was written (docs/plan.md 4.6, decision 15):
 * a halo's corners in their order, from the camera once Luminel takes the camera off again, the halo clear at its soft
 * edge; into the batch of Luminel's it was handed over for, what lies on faces into its quads and what stands over the
 * world into its overlay quads; and each batch has room for as many more quads as Luminel says the frame takes, both
 * batches together, so the writing stops there, never with a box or a halo half written. It is written there only while
 * Luminel calls Glowline's drawing, by Luminel's word: not where Luminel lays no light, and never once Luminel has
 * dropped the drawing, as it drops one that throws in its call, or Glowline has stopped it, so what a feature hands
 * over to wait for it goes back to the frame's pass. Played against Luminel's test kit, without the game.
 */
class LuminelSinkTest {
    /** Where the frame's camera is in the world, in blocks, far from the origin as a player's often is. */
    private static final double[] CAMERA = {1000.5, 70.25, -2000.75};
    /** Where the strip's block lies from the camera, as its panel's renderer's pose places it, in blocks. */
    private static final float[] FROM_CAMERA = {2, -1, 3};
    /** The bar of a floor strip running north and south, in blocks from its block's corner. */
    private static final AABB BAR = new AABB(7 / 16.0, 0, 0, 9 / 16.0, 1 / 16.0, 1);
    /** The halo's color at the bar: red, faint. */
    private static final int HALO = 0x66FF0000;
    /** How strongly a halo's quad shows at each corner: whole at the bar, clear at its soft edge. */
    private static final float[] FADING = {1, 1, 0, 0};
    /** The face beside a bar's block going on neither way, so its halo stays on the bar's own block. */
    private static final Halos.Open CLOSED = new Halos.Open(false, false);
    /** The laying ghost's color: warm white, as faint as the strip it shows. */
    private static final int GHOST = 0x99FFE0B0;
    /** A box of light filling the strip's block, where it lies in the world, in blocks, as the laying ghost is. */
    private static final AABB GHOST_BOX = new AABB(0, 0, 0, 1, 1, 1)
        .move(CAMERA[0] + FROM_CAMERA[0], CAMERA[1] + FROM_CAMERA[1], CAMERA[2] + FROM_CAMERA[2]);
    /** How many corners a quad has, and how many numbers place them. */
    private static final int CORNERS = 4;
    private static final int COORDINATES = 3;
    /** How near a corner read back must lie to where it was written, in blocks. */
    private static final float NEAR = 1e-4F;
    /** How high above its block's floor a floor strip's light runs, in blocks: through the middle of its bar. */
    private static final double ON_FLOOR = 1 / 32.0;
    /** The way a floor strip's light faces. */
    private static final Vec3 UP = new Vec3(0, 1, 0);

    /** A drawing over Luminel's light that writes nothing, for a sink that is only to be called. */
    private static final BiConsumer<OverLight.Batches, Vec3> NOTHING = (batches, camera) -> { };

    /** Luminel's test kit in Luminel's place. */
    private static TestLuminel luminel;

    /**
     * The kit put back as each test begins, calling none of the drawings over its light that tests before it handed
     * over, and Luminel's own renderer laying its light, as the kit starts with none drawn.
     */
    @BeforeEach
    void start() {
        luminel = TestLuminel.start().status(Status.ownRenderer());
    }

    /**
     * What glows of itself, and where every panel's light is cast through, put back as a client starts them, for the
     * tests after it in the same JVM.
     */
    @AfterEach
    void putBack() {
        OverLight.reset();
        GlowLights.reset();
    }

    /**
     * A run's light goes to Luminel as a share of how bright its glow looks, the glow's own brightness coming from its
     * strips' game light: a still red run glowing mid, drawn at seven eighths of red, at full red; one breathing at
     * its dimmest, at the breath's share of full red; a full glow's light as it is.
     */
    @Test
    void aRunsLightIsHandedAsAShareOfItsGlowsLook() {
        int red = 0xFF0000;
        assertEquals(red, LuminelSink.ofItsGlow(Mode.scaled(red, Glow.MID.looks()), Glow.MID), "a still red run, mid");
        assertEquals(Mode.scaled(red, Mode.FLOOR),
            LuminelSink.ofItsGlow(Mode.scaled(red, Mode.FLOOR * Glow.MID.looks()), Glow.MID),
            "a red run glowing mid, breathing at its dimmest");
        assertEquals(red, LuminelSink.ofItsGlow(red, Glow.FULL), "a still red run, full");
    }

    /**
     * A piece of a run's light goes to Luminel as one segment light, in world blocks from its owner's corner, its light
     * running from the piece's at one end to its light at the other, each as a share of its glow's look, standing in at
     * its glow's level and reaching as far, facing out of its strips' face: red to blue along a floor run glowing full
     * as they are; at mid glow each end handed at full of its own, standing in for light of level 9.
     */
    @Test
    void aPieceGoesToLuminelInItsLightAtEachEndStandingInAtItsGlowsLevel() {
        BlockPos corner = new BlockPos(10, 64, 20);
        RunLights.Shine full = new RunLights.Shine(new Vec3(0.5, 0.03, 0), new Vec3(0.5, 0.03, 4), new Vec3(0, 1, 0),
            0xFF0000, 0x0000FF);
        SegmentLight along = SegmentLight.between(10.5, 64.03, 20, 10.5, 64.03, 24);
        assertEquals(along.colors(0xFF0000, 0x0000FF).standsInFor(Glow.FULL.light()).facing(0, 1, 0),
            LuminelSink.light(corner, full, Glow.FULL, Glow.FULL.light()), "red to blue, glowing full");
        int red = Mode.scaled(0xFF0000, Glow.MID.looks());
        int blue = Mode.scaled(0x0000FF, Glow.MID.looks());
        RunLights.Shine mid = new RunLights.Shine(full.from(), full.to(), full.facing(), red, blue);
        assertEquals(along.colors(0xFF0000, 0x0000FF).standsInFor(Glow.MID.light()).facing(0, 1, 0),
            LuminelSink.light(corner, mid, Glow.MID, Glow.MID.light()), "red to blue, glowing mid");
    }

    /**
     * A piece of a run's light set by its player to reach shorter than its strips' own light still stands in for that
     * light, at its glow's level, but reaches only as far as set: a red run glowing full set to reach 7 blocks.
     */
    @Test
    void aPieceSetToReachShorterStandsInForItsGlowsLevelReachingAsSet() {
        RunLights.Shine red = new RunLights.Shine(new Vec3(0.5, 0.03, 0), new Vec3(0.5, 0.03, 4), new Vec3(0, 1, 0),
            0xFF0000, 0xFF0000);
        SegmentLight shorter = LuminelSink.light(new BlockPos(10, 64, 20), red, Glow.FULL, 7);
        assertEquals(7, shorter.reach(), "reaching 7 blocks");
        assertTrue(shorter.standsIn(), "standing in for its strips' light");
        assertEquals(SegmentLight.between(10.5, 64.03, 20, 10.5, 64.03, 24).colors(0xFF0000, 0xFF0000)
            .standsInFor(Glow.FULL.light()).reach(7).facing(0, 1, 0), shorter, "as Luminel is asked for it");
    }

    /**
     * A run's pieces lie alike to Luminel whichever owner casts them: laid out from the run's own corner, or from a
     * panel's a block east, each the other way round, so a run changing hands keeps its lights as they were.
     */
    @Test
    void aRunsPiecesLieAlikeWhicheverOwnerLaysThemOut() {
        BlockPos runCorner = new BlockPos(10, 64, 20);
        BlockPos panelCorner = new BlockPos(11, 64, 20);
        Set<LightKey> asLoose = Set.of(
            LuminelSink.placeOf(runCorner, new Vec3(0.5, ON_FLOOR, 0), new Vec3(0.5, ON_FLOOR, 4), null),
            LuminelSink.placeOf(runCorner, new Vec3(0.5, ON_FLOOR, 4), new Vec3(4.5, ON_FLOOR, 4), null));
        Set<LightKey> asPanels = Set.of(
            LuminelSink.placeOf(panelCorner, new Vec3(3.5, ON_FLOOR, 4), new Vec3(-0.5, ON_FLOOR, 4), null),
            LuminelSink.placeOf(panelCorner, new Vec3(-0.5, ON_FLOOR, 4), new Vec3(-0.5, ON_FLOOR, 0), null));
        assertEquals(asLoose, asPanels, "each piece where it lies, either way round, from either corner");
    }

    /**
     * The halo asks for each piece's light where Luminel keeps the light cast along it, whatever its colors, glow and
     * reach; a piece lying further or facing otherwise lies apart.
     */
    @Test
    void theHaloAsksForEachPieceWhereItsLightIsKept() {
        BlockPos corner = new BlockPos(10, 64, 20);
        Vec3 from = new Vec3(0.5, ON_FLOOR, 0);
        Vec3 to = new Vec3(0.5, ON_FLOOR, 4);
        RunLights.Shine shine = new RunLights.Shine(from, to, UP, 0xFF0000, 0x0000FF);
        LightKey kept = LightKey.at(LuminelSink.light(corner, shine, Glow.MID, 6));
        assertEquals(kept, LuminelSink.placeOf(corner, from, to, UP), "where its light is kept");
        assertNotEquals(kept, LuminelSink.placeOf(corner, from, new Vec3(0.5, ON_FLOOR, 5), UP), "ends apart");
        assertNotEquals(kept, LuminelSink.placeOf(corner, from, to, null), "facing apart");
    }

    @Test
    void aHalosCornersReachLuminelInOrderFromTheCameraClearAtTheirSoftEdge() {
        float[] quad = haloQuad();
        Vec3[] told = new Vec3[1];
        BiConsumer<OverLight.Batches, Vec3> halo = (batches, camera) -> {
            told[0] = camera;
            Halos.draw(batches.onFaces(), panelPose(), quad, HALO, FADING);
        };
        writing(halo);
        LitFrame frame = frame();
        assertEquals(new Vec3(CAMERA[0], CAMERA[1], CAMERA[2]), told[0], "told where the frame's camera is");
        List<Corner> corners = TestLuminel.cornersBeforeTranslucents(frame);
        assertEquals(CORNERS, corners.size(), "one whole quad");
        for (int corner = 0; corner < CORNERS; corner++) {
            Corner read = corners.get(corner);
            assertEquals(0, inWorld(quad, corner).distanceTo(new Vec3(read.x(), read.y(), read.z())), NEAR,
                "corner " + corner + " in its place in the world");
        }
        assertEquals(List.of(Corner.blended(HALO), Corner.blended(HALO), 0, 0), colors(corners),
            "red and faint at the bar, clear at its soft edge");
    }

    /**
     * Whatever the frame's view, what is handed over lands in its place in the world: a halo placed by its panel's
     * renderer, whose pose is the level's and the panel's, and a box of light placed as the level lies. The view here
     * is turned and moved, as a shader pack has the game's bobbing in it on 1.20.1, where the level's pose is the view.
     */
    @Test
    void whatIsHandedOverLandsInItsPlaceInTheWorldWhateverTheView() {
        Matrix4f view = new Matrix4f().translation(0.05F, -0.1F, 0).rotateZ(0.2F).rotateX(0.6F).rotateY(2.1F);
        BiConsumer<OverLight.Batches, Vec3> both = (batches, camera) -> {
            Halos.draw(batches.onFaces(), Mc.levelPose(view).mul(panelPose()), haloQuad(), HALO, FADING);
            ghost().drawOverLight(batches.overlay(), batches.pose(), camera);
        };
        writing(both);
        LitFrame frame = TestLuminel.newFrame(view, CAMERA[0], CAMERA[1], CAMERA[2], 0);
        luminel.callAfterLights(frame);
        List<Corner> halo = TestLuminel.cornersBeforeTranslucents(frame);
        assertEquals(CORNERS, halo.size(), "the halo's whole quad");
        for (int corner = 0; corner < CORNERS; corner++) {
            assertEquals(0, inWorld(haloQuad(), corner).distanceTo(placeOf(halo.get(corner))), NEAR,
                "the halo's corner " + corner + " in its place in the world");
        }
        List<Corner> box = TestLuminel.cornersAfterTranslucents(frame);
        assertFalse(box.isEmpty(), "the box of light written");
        assertTrue(box.stream().allMatch(corner -> GHOST_BOX.inflate(NEAR).contains(placeOf(corner))),
            "every corner of it on the box");
    }

    /** Where a corner read back lies in the world. */
    private static Vec3 placeOf(Corner corner) {
        return new Vec3(corner.x(), corner.y(), corner.z());
    }

    /**
     * What a feature hands over goes into the batch of Luminel's it names: a box of light handed over to stand over the
     * world, as the laying ghost's, into its overlay quads, drawn once translucent blocks are, so it shows in front of
     * stained glass and water behind it; a halo handed over to lie on a face into its quads, drawn ahead of those
     * blocks, so water in front of it shows it through, as it shows the face.
     */
    @Test
    void theGhostGoesIntoLuminelsOverlayQuadsAndAHaloIntoItsQuads() {
        TestHandOver.overlay(LuminelSinkTest::ghost);
        TestHandOver.onFaces(Halo::new);
        OverLight.drawThrough(new LuminelSink());
        LitFrame frame = frame();
        List<Integer> overlay = colors(TestLuminel.cornersAfterTranslucents(frame));
        assertFalse(overlay.isEmpty(), "the ghost's box written over the light");
        assertTrue(overlay.stream().allMatch(color -> color == Corner.blended(GHOST)),
            "into the overlay quads, alone there");
        assertEquals(List.of(Corner.blended(HALO), Corner.blended(HALO), 0, 0),
            colors(TestLuminel.cornersBeforeTranslucents(frame)),
            "the halo's quad into the quads, alone there");
    }

    /**
     * Each batch has the room Luminel's frame says it has, and Luminel's batches draw from the one most quads it draws
     * in a frame, so what is written into the one counts against the room the other has, and what was handed over first
     * keeps its quads past that, whichever batch it went into.
     */
    @Test
    void eachBatchHasRoomForNoMoreQuadsThanTheFrameStillTakesInBoth() {
        boolean[] room = new boolean[2];
        writing((batches, camera) -> fillAllButOne(batches.overlay(), batches.onFaces(), room));
        LitFrame frame = frame();
        assertEquals(LitQuads.MAX_QUADS - 1, quadsIn(TestLuminel.cornersAfterTranslucents(frame)),
            "the frame filled but for one quad, in its overlay quads");
        assertEquals(0, quadsIn(TestLuminel.cornersBeforeTranslucents(frame)), "none in its quads");
        assertTrue(room[0], "with room for that one in the quads");
        assertFalse(room[1], "and none for two");
    }

    /**
     * As the client starts it, the sink says Glowline marks what it draws at full brightness. Without that, Luminel
     * would light the marked face as any surface, while the face's copy over its light stays off wherever Luminel keeps
     * the mark: the face relit at every distance.
     */
    @Test
    void theSinkSaysGlowlineMarksFullBrightAsTheClientStarts() {
        new LuminelSink().accept(null);
        assertTrue(luminel.marksFullBright(LuminelApi.owner(Glowline.MOD_ID)), "Glowline marks, by Luminel's word");
    }

    /**
     * The sink gives Luminel's full-bright alpha while Luminel keeps that mark, as its own renderer does, so what the
     * panel draws at full brightness is left as drawn; and none where Luminel keeps no mark, as under a shader pack.
     */
    @Test
    void theSinkGivesLuminelsFullBrightAlphaWhileLuminelKeepsTheMark() {
        LuminelSink sink = new LuminelSink();
        assertEquals(LuminelApi.FULL_BRIGHT_ALPHA, sink.fullBrightAlpha(), "Luminel's under its own renderer");
        luminel.status(Status.ownRenderer().keepsFullBright(false));
        assertEquals(0, sink.fullBrightAlpha(), "none where it keeps no mark");
        luminel.status(Status.none());
        assertEquals(0, sink.fullBrightAlpha(), "nor where it draws nothing");
    }

    @Test
    void nothingIsDrawnOverTheLightWhereLuminelLaysNone() {
        LuminelSink sink = writing(NOTHING);
        assertTrue(sink.drawsOverLight(), "while Luminel's own renderer lays its light");
        luminel.status(Status.none());
        assertFalse(sink.drawsOverLight(), "where it lays none");
    }

    /**
     * A drawing that throws in Luminel's call, wherever in it, is never called again, and the sink says so, so what
     * waits for it is drawn within the frame's pass; another's goes on being called. Nor does a sink draw over the
     * light before its drawing is handed over.
     */
    @Test
    void aSinkWhoseDrawingThrewNoLongerDrawsOverTheLight() {
        LuminelSink other = writing(NOTHING);
        LuminelSink breaking = new LuminelSink();
        assertFalse(breaking.drawsOverLight(), "not before its drawing is handed over");
        breaking.drawingOverLight(LuminelSinkTest::missingFromLuminel);
        assertTrue(breaking.drawsOverLight(), "while Luminel calls its drawing");
        assertThrows(NoSuchMethodError.class, LuminelSinkTest::frame, "Luminel's call of the drawing fails");
        assertFalse(breaking.drawsOverLight(), "nor once its drawing has thrown");
        assertTrue(other.drawsOverLight(), "while another sink's drawing is still called");
    }

    /**
     * A sink told to stop drawing over Luminel's light, as Glowline tells it once what it writes there has failed, has
     * Luminel stop calling its drawing, and says it no longer draws over the light; before its drawing is handed over,
     * there is nothing to stop.
     */
    @Test
    void aSinkToldToStopNoLongerDrawsOverTheLight() {
        LuminelSink stopping = new LuminelSink();
        stopping.stopDrawingOverLight();
        assertEquals(List.of(), luminel.calls(), "nothing to stop before its drawing is handed over");
        LuminelSink other = writing(NOTHING);
        stopping.drawingOverLight(NOTHING);
        stopping.stopDrawingOverLight();
        assertEquals(List.of("after lights", "after lights", "stop after lights"), luminel.calls(),
            "Luminel told to stop calling one of the two drawings handed to it");
        assertFalse(stopping.drawsOverLight(), "and the sink says it no longer draws over the light");
        assertTrue(other.drawsOverLight(), "while another sink's drawing is still called");
    }

    /**
     * What a feature hands over, drawn over Luminel's light through a sink, waits for Luminel's call while Luminel
     * makes it, and is written over the light then; it is drawn within the frame's pass again whenever Luminel will not
     * make that call: where it lays no light, and for good once what was handed over has thrown within Luminel's call,
     * which Glowline catches, having Luminel drop the drawing.
     */
    @Test
    void whatIsHandedOverGoesBackToTheFrameWheneverLuminelWillNotCallTheDrawing() {
        AtomicBoolean breaking = new AtomicBoolean();
        Supplier<dev.glowline.client.LitQuads> inFrame = TestHandOver.overlay(LuminelSinkTest::ghost);
        TestHandOver.overlay(() -> ghostUnless(breaking));
        LuminelSink joined = new LuminelSink();
        OverLight.drawThrough(joined);
        assertTrue(inFrame.get().isEmpty(), "what is handed over waits for Luminel's call");
        LitFrame written = frame();
        assertTrue(quadsIn(TestLuminel.cornersAfterTranslucents(written)) > 0,
            "and is written over Luminel's light in it, in its overlay");
        assertEquals(0, quadsIn(TestLuminel.cornersBeforeTranslucents(written)), "none of it in its quads");

        luminel.status(Status.none());
        assertFalse(inFrame.get().isEmpty(), "drawn within the frame's pass where Luminel lays no light");
        luminel.status(Status.ownRenderer());

        breaking.set(true);
        frame();
        assertFalse(joined.drawsOverLight(), "Luminel no longer calls the drawing once writing in it threw");
        assertFalse(inFrame.get().isEmpty(), "so what was handed over is drawn within the frame's pass again");
    }

    /**
     * What a feature hands over goes back to the frame's pass once Luminel drops Glowline's drawing over its light, as
     * it drops one that throws in its call, whatever threw there.
     */
    @Test
    void whatIsHandedOverGoesBackToTheFrameOnceLuminelDropsTheDrawing() {
        Supplier<dev.glowline.client.LitQuads> inFrame = TestHandOver.overlay(LuminelSinkTest::ghost);
        OverLight.drawThrough(new LuminelSink());
        assertTrue(inFrame.get().isEmpty(), "what is handed over waits for Luminel's call");
        luminel.dropAfterLights();
        assertFalse(inFrame.get().isEmpty(), "and is drawn within the frame's pass once Luminel drops the drawing");
    }

    /** A sink whose drawing over Luminel's light, handed to the kit, writes into Luminel's batches as the test says. */
    private static LuminelSink writing(BiConsumer<OverLight.Batches, Vec3> writing) {
        LuminelSink sink = new LuminelSink();
        sink.drawingOverLight(writing);
        return sink;
    }

    /** A frame of Luminel's from the camera, the drawings over its light handed to the kit called once. */
    private static LitFrame frame() {
        LitFrame frame = TestLuminel.newFrame(CAMERA[0], CAMERA[1], CAMERA[2]);
        luminel.callAfterLights(frame);
        return frame;
    }

    /** The laying ghost's box of light beside the camera. */
    private static dev.glowline.client.LitQuads ghost() {
        return Boxes.inLevel(List.of(new Boxes.Lit(GHOST_BOX, GHOST)));
    }

    /** A halo's quad beside the bar of a floor strip, as Glowline's halos lay it out. */
    private static float[] haloQuad() {
        return Halos.spread(BAR, Direction.DOWN, Direction.NORTH, CLOSED).get(0).corners();
    }

    /** The pose the strip's panel's renderer draws it in, which places the strip's block from the camera. */
    private static Matrix4f panelPose() {
        return new Matrix4f().translation(FROM_CAMERA[0], FROM_CAMERA[1], FROM_CAMERA[2]);
    }

    /** Where a corner of a halo's quad lies in the world, its panel's renderer's pose placing it from the camera. */
    private static Vec3 inWorld(float[] quad, int corner) {
        int at = corner * COORDINATES;
        return new Vec3(quad[at], quad[at + 1], quad[at + 2]).add(FROM_CAMERA[0], FROM_CAMERA[1], FROM_CAMERA[2])
            .add(CAMERA[0], CAMERA[1], CAMERA[2]);
    }

    /** A halo beside the bar of a floor strip, placed from the camera by its panel's renderer's pose. */
    private static final class Halo implements dev.glowline.client.LitQuads {
        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            Halos.draw(sink, panelPose(), haloQuad(), HALO, FADING);
        }
    }

    /**
     * How many whole quads a batch of a frame holds, its own alone, by its corners read back: where the frame's size
     * counts both batches together, so a quad written into the wrong one would count alike.
     */
    private static int quadsIn(List<Corner> corners) {
        return corners.size() / CORNERS;
    }

    /** The color of each corner read back, in order, as Luminel lays it on the picture: times its alpha. */
    private static List<Integer> colors(List<Corner> corners) {
        return corners.stream().map(Corner::argb).toList();
    }

    /** The laying ghost's box, unless breaking, when it fails as what a feature hands over may. */
    private static dev.glowline.client.LitQuads ghostUnless(AtomicBoolean breaking) {
        if (breaking.get()) {
            throw new IllegalStateException("The laying ghost failed as it was written over the light");
        }
        return ghost();
    }

    /** A drawing over the light failing as it would with a Luminel missing what Glowline calls. */
    private static void missingFromLuminel(OverLight.Batches batches, Vec3 camera) {
        throw new NoSuchMethodError("dev.luminel.api.LitFrame.beforeTranslucents()");
    }

    /**
     * Writes quads into a batch while it has room for two, or until the most Luminel draws should it always have; then
     * notes whether a batch asked has room for one more and for two.
     */
    private static void fillAllButOne(VertexSink filled, VertexSink asked, boolean[] room) {
        for (int quads = 0; filled.room(2) && quads < LitQuads.MAX_QUADS; quads++) {
            writeQuad(filled);
        }
        room[0] = asked.room(1);
        room[1] = asked.room(2);
    }

    /** Writes one quad of halo into a sink. */
    private static void writeQuad(VertexSink corners) {
        for (int corner = 0; corner < CORNERS; corner++) {
            corners.vertex(corner, 0, corner % 2, HALO);
        }
    }
}

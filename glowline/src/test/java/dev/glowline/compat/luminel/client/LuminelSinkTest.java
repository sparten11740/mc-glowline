package dev.glowline.compat.luminel.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.client.Boxes;
import dev.glowline.client.OverLight;
import dev.glowline.client.VertexSink;
import dev.glowline.controller.client.Halos;
import dev.luminel.api.LightStatus;
import dev.luminel.api.LitFrame;
import dev.luminel.api.LitQuads;
import dev.luminel.api.LuminelApi;
import dev.luminel.testkit.TestLuminel;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * What Glowline writes over Luminel's light reaches Luminel's frame as it was written (docs/plan.md 4.6, decision 15):
 * a halo's corners in their order, from the camera once Luminel takes the camera off again, the halo clear at its soft
 * edge; into the batch of Luminel's it was handed over for, what lies on faces into its quads and what stands over the
 * world into its overlay quads; and each batch has room for as many more quads as the frame takes, both batches
 * together, before it holds the most Luminel draws, so the writing stops there, never with a box or a halo half
 * written. It is written there only while Luminel calls Glowline's drawing, by Luminel's word: not where Luminel lays
 * no light, and never once the drawing has thrown in Luminel's call or Glowline has stopped it, so what a feature hands
 * over to wait for it goes back to the frame's pass. Played against Luminel's test kit, without the game.
 */
class LuminelSinkTest {
    /** Where the frame's camera is in the world, in blocks, far from the origin as a player's often is. */
    private static final double[] CAMERA = {1000.5, 70.25, -2000.75};
    /** Where the strip's block lies from the camera, as its panel's renderer's pose places it, in blocks. */
    private static final float[] FROM_CAMERA = {2, -1, 3};
    /** The bar of a floor strip running north and south, in blocks from its block's corner. */
    private static final AABB BAR = new AABB(7 / 16.0, 0, 0, 9 / 16.0, 1 / 16.0, 1);
    /** The halo's colour at the bar: red, faint. */
    private static final int HALO = 0x66FF0000;
    /** The laying ghost's colour: warm white, as faint as the strip it shows. */
    private static final int GHOST = 0x99FFE0B0;
    /** A box of light filling the strip's block, where it lies in the world, in blocks, as the laying ghost is. */
    private static final AABB GHOST_BOX = new AABB(0, 0, 0, 1, 1, 1)
        .move(CAMERA[0] + FROM_CAMERA[0], CAMERA[1] + FROM_CAMERA[1], CAMERA[2] + FROM_CAMERA[2]);
    /** How many bytes each corner takes in the frame's corners, and where its alpha lies among them. */
    private static final int CORNER_BYTES = 16;
    private static final int ALPHA_BYTE = 15;
    /** How many corners a quad has, and how many numbers place them. */
    private static final int CORNERS = 4;
    private static final int COORDINATES = 3;
    /** How near a corner read back must lie to where it was written, in blocks. */
    private static final float NEAR = 1e-4F;

    /** Luminel's test kit in Luminel's place. */
    private static TestLuminel luminel;
    /** The sink whose drawing over Luminel's light writes what the test says. */
    private static LuminelSink sink;
    /** What the test writes into Luminel's batches over its light in the next frame, with where its camera is. */
    private static BiConsumer<OverLight.Batches, Vec3> writing;

    /** Glowline's drawing over Luminel's light, handed to the kit once, as Luminel takes it. */
    @BeforeAll
    static void handOver() {
        luminel = TestLuminel.start();
        sink = new LuminelSink();
        sink.drawingOverLight((batches, camera) -> writing.accept(batches, camera));
    }

    /** The kit put back, and nothing written over its light until the test says what. */
    @BeforeEach
    void reset() {
        luminel = TestLuminel.start();
        writing = (batches, camera) -> { };
    }

    /** What glows of itself put back as a client starts it, for the tests after it in the same JVM. */
    @AfterEach
    void putBack() {
        OverLight.reset();
    }

    /**
     * The sink's drawing taken back from the kit, which keeps what was handed over to it across its resets, so no test
     * after these in the same JVM has it called.
     */
    @AfterAll
    static void takeBack() {
        sink.stopDrawingOverLight();
    }

    @Test
    void aHalosCornersReachLuminelInOrderFromTheCameraClearAtTheirSoftEdge() {
        float[] quad = haloQuad();
        Vec3[] told = new Vec3[1];
        writing = (batches, camera) -> {
            told[0] = camera;
            Halos.draw(batches.onFaces(), panelPose(), quad, HALO);
        };
        LitFrame frame = frame();
        assertEquals(new Vec3(CAMERA[0], CAMERA[1], CAMERA[2]), told[0], "told where the frame's camera is");
        ByteBuffer corners = frame.quads().corners();
        assertEquals(CORNERS * CORNER_BYTES, corners.remaining(), "one whole quad");
        for (int corner = 0; corner < CORNERS; corner++) {
            for (int axis = 0; axis < COORDINATES; axis++) {
                float written = quad[corner * COORDINATES + axis] + FROM_CAMERA[axis];
                assertEquals(written, corners.getFloat(corner * CORNER_BYTES + axis * Float.BYTES), NEAR,
                    "corner " + corner + " in its place from the camera");
            }
        }
        assertEquals(List.of(HALO >>> 24, HALO >>> 24, 0, 0), alphas(corners),
            "faint at the bar, clear at its soft edge");
    }

    /**
     * What a feature hands over goes into the batch of Luminel's it names: a box of light handed over to stand over the
     * world, as the laying ghost's, into its overlay quads, drawn once translucent blocks are, so it shows in front of
     * stained glass and water behind it; a halo handed over to lie on a face into its quads, drawn ahead of those
     * blocks, so water in front of it shows it through, as it shows the face.
     */
    @Test
    void theGhostGoesIntoLuminelsOverlayQuadsAndAHaloIntoItsQuads() {
        OverLight.orInFrame(OverLight.Batches::overlay, LuminelSinkTest::ghost);
        OverLight.orInFrame(OverLight.Batches::onFaces, Halo::new);
        LuminelSink joined = new LuminelSink();
        OverLight.drawThrough(joined);
        LitFrame frame = frame();
        joined.stopDrawingOverLight();
        List<Integer> overlay = alphas(frame.overlayQuads().corners());
        assertFalse(overlay.isEmpty(), "the ghost's box written over the light");
        assertTrue(overlay.stream().allMatch(alpha -> alpha == GHOST >>> 24), "into the overlay quads, alone there");
        assertEquals(List.of(HALO >>> 24, HALO >>> 24, 0, 0), alphas(frame.quads().corners()),
            "the halo's quad into the quads, alone there");
    }

    @Test
    void theSinkHasNoRoomOnceTheFrameHoldsTheMostQuadsLuminelDraws() {
        int[] written = new int[1];
        writing = (batches, camera) -> written[0] = fill(batches.onFaces());
        LitFrame frame = frame();
        assertEquals(LitQuads.max(), quadsIn(frame.quads()), "the frame filled, in its quads");
        assertEquals(0, quadsIn(frame.overlayQuads()), "none in its overlay quads");
        assertEquals(LitQuads.max(), written[0], "and the writing stopped there");
    }

    @Test
    void theSinkHasRoomForAsManyQuadsAsTheFrameStillTakes() {
        boolean[] room = new boolean[2];
        writing = (batches, camera) -> fillAllButOne(batches.onFaces(), batches.onFaces(), room);
        LitFrame frame = frame();
        assertEquals(LitQuads.max() - 1, quadsIn(frame.quads()), "the frame filled but for one quad, in its quads");
        assertEquals(0, quadsIn(frame.overlayQuads()), "none in its overlay quads");
        assertTrue(room[0], "with room for that one");
        assertFalse(room[1], "and none for two");
    }

    /**
     * Luminel's batches draw from the one most quads it draws in a frame, so what is written into the one counts
     * against the room the other has, and what was handed over first keeps its quads past that, whichever batch it went
     * into.
     */
    @Test
    void eachBatchHasRoomForNoMoreQuadsThanTheFrameStillTakesInBoth() {
        boolean[] room = new boolean[2];
        writing = (batches, camera) -> fillAllButOne(batches.overlay(), batches.onFaces(), room);
        LitFrame frame = frame();
        assertEquals(LitQuads.max() - 1, quadsIn(frame.overlayQuads()),
            "the frame filled but for one quad, in its overlay quads");
        assertEquals(0, quadsIn(frame.quads()), "none in its quads");
        assertTrue(room[0], "with room for that one in the quads");
        assertFalse(room[1], "and none for two");
    }

    @Test
    void nothingIsDrawnOverTheLightWhereLuminelLaysNone() {
        assertTrue(sink.drawsOverLight(), "while Luminel's own renderer lays its light");
        luminel.status(LightStatus.none());
        assertFalse(sink.drawsOverLight(), "where it lays none");
    }

    /**
     * A drawing that throws in Luminel's call, wherever in it, is never called again, and the sink says so, so what
     * waits for it is drawn within the frame's pass; another's goes on being called. Nor does a sink draw over the
     * light before its drawing is handed over.
     */
    @Test
    void aSinkWhoseDrawingThrewNoLongerDrawsOverTheLight() {
        LuminelSink breaking = new LuminelSink();
        assertFalse(breaking.drawsOverLight(), "not before its drawing is handed over");
        breaking.drawingOverLight(LuminelSinkTest::missingFromLuminel);
        assertTrue(breaking.drawsOverLight(), "while Luminel calls its drawing");
        assertThrows(NoSuchMethodError.class, LuminelSinkTest::frame, "Luminel's call of the drawing fails");
        assertFalse(breaking.drawsOverLight(), "nor once its drawing has thrown");
        assertTrue(sink.drawsOverLight(), "while another sink's drawing is still called");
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
        stopping.drawingOverLight((corners, camera) -> { });
        stopping.stopDrawingOverLight();
        assertEquals(List.of("after lights", "stop after lights"), luminel.calls(), "Luminel told to stop calling it");
        assertFalse(stopping.drawsOverLight(), "and the sink says it no longer draws over the light");
        assertTrue(sink.drawsOverLight(), "while another sink's drawing is still called");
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
        Supplier<dev.glowline.client.LitQuads> inFrame = OverLight.orInFrame(OverLight.Batches::overlay,
            LuminelSinkTest::ghost);
        OverLight.orInFrame(OverLight.Batches::overlay, () -> ghostUnless(breaking));
        LuminelSink joined = new LuminelSink();
        OverLight.drawThrough(joined);
        assertTrue(inFrame.get().isEmpty(), "what is handed over waits for Luminel's call");
        LitFrame written = frame();
        assertTrue(quadsIn(written.overlayQuads()) > 0, "and is written over Luminel's light in it, in its overlay");
        assertEquals(0, quadsIn(written.quads()), "none of it in its quads");

        LightStatus laying = LuminelApi.status();
        luminel.status(LightStatus.none());
        assertFalse(inFrame.get().isEmpty(), "drawn within the frame's pass where Luminel lays no light");
        luminel.status(laying);

        breaking.set(true);
        frame();
        assertFalse(joined.drawsOverLight(), "Luminel no longer calls the drawing once writing in it threw");
        assertFalse(inFrame.get().isEmpty(), "so what was handed over is drawn within the frame's pass again");
    }

    /** A frame of Luminel's from the camera, its drawing over the light called once. */
    private static LitFrame frame() {
        LitFrame frame = new LitFrame(new Matrix4f(), CAMERA[0], CAMERA[1], CAMERA[2], 0);
        luminel.callAfterLights(frame);
        return frame;
    }

    /** The laying ghost's box of light beside the camera. */
    private static dev.glowline.client.LitQuads ghost() {
        return Boxes.inLevel(List.of(new Boxes.Lit(GHOST_BOX, GHOST)));
    }

    /** A halo's quad beside the bar of a floor strip, as Glowline's halos lay it out. */
    private static float[] haloQuad() {
        return Halos.beside(BAR, Direction.DOWN, Direction.NORTH).get(0);
    }

    /** The pose the strip's panel's renderer draws it in, which places the strip's block from the camera. */
    private static Matrix4f panelPose() {
        return new Matrix4f().translation(FROM_CAMERA[0], FROM_CAMERA[1], FROM_CAMERA[2]);
    }

    /** A halo beside the bar of a floor strip, placed from the camera by its panel's renderer's pose. */
    private static final class Halo implements dev.glowline.client.LitQuads {
        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public void draw(VertexSink sink, Matrix4f pose, Vec3 camera) {
            Halos.draw(sink, panelPose(), haloQuad(), HALO);
        }
    }

    /**
     * How many whole quads a batch of a frame holds, its own alone, read back from its corners: where the frame's size
     * counts both batches together, so a quad written into the wrong one would count alike.
     */
    private static int quadsIn(LitQuads batch) {
        return batch.corners().remaining() / (CORNERS * CORNER_BYTES);
    }

    /** The alpha of each corner of a batch's corners, in order, 0 to 255. */
    private static List<Integer> alphas(ByteBuffer corners) {
        return IntStream.range(0, corners.remaining() / CORNER_BYTES)
            .mapToObj(corner -> corners.get(corner * CORNER_BYTES + ALPHA_BYTE) & 0xFF).toList();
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
        throw new NoSuchMethodError("dev.luminel.api.LitFrame.quads()");
    }

    /**
     * Writes quads into a sink while it has room for one, or one past the most Luminel draws should it always have;
     * how many.
     */
    private static int fill(VertexSink corners) {
        int quads = 0;
        while (corners.room(1) && quads <= LitQuads.max()) {
            writeQuad(corners);
            quads++;
        }
        return quads;
    }

    /**
     * Writes quads into a batch while it has room for two, or until the most Luminel draws should it always have; then
     * notes whether a batch asked has room for one more and for two.
     */
    private static void fillAllButOne(VertexSink filled, VertexSink asked, boolean[] room) {
        for (int quads = 0; filled.room(2) && quads < LitQuads.max(); quads++) {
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

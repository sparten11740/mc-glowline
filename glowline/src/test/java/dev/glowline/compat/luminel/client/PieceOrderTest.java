package dev.glowline.compat.luminel.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.glowline.controller.client.RunLights;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/**
 * The order a run's pieces of light are handed to Luminel in: the same lights, end for end and in the same order,
 * whichever owner lays them out from its own corner and in its own order, each piece turned least end first with its
 * colours; and each piece of an owner's frame found again at the light standing for it.
 */
class PieceOrderTest {
    private static final int RED = 0xFF0000;
    private static final int BLUE = 0x0000FF;
    private static final double ON_FLOOR = 1 / 32.0;

    @Test
    void aRunHandsTheSameLightsInTheSameOrderWhicheverOwnerCastsIt() {
        BlockPos runCorner = new BlockPos(10, 64, 20);
        BlockPos panelCorner = new BlockPos(11, 64, 20);
        List<RunLights.Shine> asLoose = List.of(
            shine(new Vec3(0.5, ON_FLOOR, 0), new Vec3(0.5, ON_FLOOR, 4), RED, BLUE),
            shine(new Vec3(0.5, ON_FLOOR, 4), new Vec3(4.5, ON_FLOOR, 4), BLUE, RED));
        List<RunLights.Shine> asPanels = List.of(
            shine(new Vec3(3.5, ON_FLOOR, 4), new Vec3(-0.5, ON_FLOOR, 4), RED, BLUE),
            shine(new Vec3(-0.5, ON_FLOOR, 4), new Vec3(-0.5, ON_FLOOR, 0), BLUE, RED));
        assertEquals(inWorld(runCorner, PieceOrder.of(runCorner, asLoose)),
            inWorld(panelCorner, PieceOrder.of(panelCorner, asPanels)),
            "each light at the same index with the same ends and colours, so nothing moves as the run changes hands");
    }

    @Test
    void aPieceIsTurnedLeastEndFirstWithItsColoursAndFoundAgainAtItsLight() {
        BlockPos corner = new BlockPos(0, 64, 0);
        List<RunLights.Shine> frame = List.of(
            shine(new Vec3(0.5, ON_FLOOR, 8), new Vec3(0.5, ON_FLOOR, 4), RED, BLUE),
            shine(new Vec3(0.5, ON_FLOOR, 0), new Vec3(0.5, ON_FLOOR, 4), BLUE, RED));
        PieceOrder order = PieceOrder.of(corner, frame);
        RunLights.Shine first = order.shines().get(0);
        RunLights.Shine second = order.shines().get(1);
        assertEquals(new Vec3(0.5, ON_FLOOR, 0), first.from(), "the piece nearest the world's least corner first");
        assertEquals(new Vec3(0.5, ON_FLOOR, 4), second.from(), "the other turned round, least end first");
        assertEquals(BLUE, second.fromRgb(), "its colours turned with it, so the same light shows");
        assertEquals(RED, second.toRgb());
        assertEquals(1, order.lightOf(0), "the frame's first piece is the second light");
        assertEquals(0, order.lightOf(1));
        assertEquals(-1, order.lightOf(2), "a piece the frame has beyond those cast has no light");
    }

    /** The lights an order hands over, as their ends in the world and colours, in order. */
    private static List<List<Object>> inWorld(BlockPos corner, PieceOrder order) {
        Vec3 origin = Vec3.atLowerCornerOf(corner);
        return order.shines().stream().map(shine -> List.<Object>of(origin.add(shine.from()), origin.add(shine.to()),
            shine.fromRgb(), shine.toRgb())).toList();
    }

    private static RunLights.Shine shine(Vec3 from, Vec3 to, int fromRgb, int toRgb) {
        return new RunLights.Shine(from, to, null, fromRgb, toRgb);
    }
}

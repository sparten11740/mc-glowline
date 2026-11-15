package dev.glowline.strip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.strip.rules.StripPath;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

/**
 * A chevron is an arrowhead lying over its bar, inside its block, its tip toward the end it points to and its wings
 * spreading back from there, on every face and toward every edge.
 */
class StripChevronsTest {
    /** The pixels in a block's width. */
    private static final double PIXELS = 16;

    /** Toward the north on a floor: a tip as wide as the bar, then two rows each a pixel back and a pixel wider. */
    @Test
    void pointsAlongItsBar() {
        List<AABB> boxes = StripChevrons.boxes(new StripPath.End(Direction.DOWN, Direction.NORTH));
        List<AABB> expected = List.of(
            pixels(7, 1, 3, 9, 1.5, 4),
            pixels(6, 1, 4, 7, 1.5, 5), pixels(9, 1, 4, 10, 1.5, 5),
            pixels(5, 1, 5, 6, 1.5, 6), pixels(10, 1, 5, 11, 1.5, 6));
        assertEquals(expected, boxes);
    }

    /**
     * Toward any end of any path, every box lies inside its block, just over the face the end lies on, and the tip lies
     * nearer the end's edge than the rows behind it.
     */
    @Test
    void liesOverItsFaceTowardItsEnd() {
        for (StripPath path : StripPath.ALL) {
            for (StripPath.End end : path.ends()) {
                List<AABB> boxes = StripChevrons.boxes(end);
                boxes.forEach(box -> assertTrue(inside(box) && overFace(box, end.face()), end + ": " + box));
                double tip = towardEdge(boxes.get(0), end.edge());
                assertTrue(boxes.subList(1, boxes.size()).stream().allMatch(box -> towardEdge(box, end.edge()) < tip),
                    end + ": the tip is not foremost");
            }
        }
    }

    private static AABB pixels(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new AABB(x0 / PIXELS, y0 / PIXELS, z0 / PIXELS, x1 / PIXELS, y1 / PIXELS, z1 / PIXELS);
    }

    private static boolean inside(AABB box) {
        return box.minX >= 0 && box.minY >= 0 && box.minZ >= 0 && box.maxX <= 1 && box.maxY <= 1 && box.maxZ <= 1;
    }

    /** Whether a box stands within two pixels of a face, on its side of the block. */
    private static boolean overFace(AABB box, Direction face) {
        Direction.Axis axis = face.getAxis();
        boolean far = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return far ? box.min(axis) >= 1 - 2 / PIXELS : box.max(axis) <= 2 / PIXELS;
    }

    /** How far a box's middle lies toward an edge, along the edge's axis. */
    private static double towardEdge(AABB box, Direction edge) {
        double middle = (box.min(edge.getAxis()) + box.max(edge.getAxis())) / 2;
        return edge.getAxisDirection() == Direction.AxisDirection.POSITIVE ? middle : -middle;
    }
}

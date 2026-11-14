package dev.glowline.controller.rules;

import java.util.ArrayList;
import java.util.List;

/**
 * The tiles on a touch panel's face, worked out alike on the server and on clients, so that what lights up under a
 * player's crosshair is what touching it does (ported from Skyliners' touch panels): rectangles measured in blocks from
 * the face's bottom left corner as the viewer sees it, x to the right and y up; layouts that set them out in a grid or
 * a row over part of the face; and which tile a touch lands on.
 */
public final class PanelTiles {
    private PanelTiles() {
    }

    /** A tile on the face, from its lower left corner to its upper right, in blocks. */
    public record Tile(double left, double bottom, double right, double top) {
        /** Whether a point on the face, across and up from its lower left corner, is on the tile. */
        public boolean holds(double across, double up) {
            return across >= left && across < right && up >= bottom && up < top;
        }

        public double width() {
            return right - left;
        }

        public double height() {
            return top - bottom;
        }

        public double middleX() {
            return (left + right) / 2;
        }

        public double middleY() {
            return (bottom + top) / 2;
        }

        /** Its shorter side, which a picture on it is sized to. */
        public double side() {
            return Math.min(width(), height());
        }

        /** The tile shrunk by so much on every side (grown, for a negative amount). */
        public Tile inset(double by) {
            return new Tile(left + by, bottom + by, right - by, top - by);
        }
    }

    /** Tiles in order, each known by its place in the list. */
    public record Layout(List<Tile> tiles) {
        public Layout {
            tiles = List.copyOf(tiles);
        }

        /** The tile at a point on the face, across and up from its lower left corner: its place; -1 off every tile. */
        public int at(double across, double up) {
            for (int tile = 0; tile < tiles.size(); tile++) {
                if (tiles.get(tile).holds(across, up)) {
                    return tile;
                }
            }
            return -1;
        }

        public Tile get(int tile) {
            return tiles.get(tile);
        }

        public int size() {
            return tiles.size();
        }

        /**
         * So many tiles in rows of so many over an area of the face, the first row at its top, each row from the left;
         * the tiles of a last row that is not full share its whole width. Tiles side by side share each edge exactly,
         * worked out the same way for both, so none overlaps the next by a rounding.
         */
        public static Layout grid(int count, int columns, Tile area) {
            int rows = Math.max(1, (count + columns - 1) / columns);
            double rowHeight = area.height() / rows;
            List<Tile> tiles = new ArrayList<>();
            for (int tile = 0; tile < count; tile++) {
                int row = tile / columns;
                double width = area.width() / Math.min(columns, count - row * columns);
                double left = area.left() + tile % columns * width;
                double right = area.left() + (tile % columns + 1) * width;
                tiles.add(new Tile(left, area.top() - (row + 1) * rowHeight, right, area.top() - row * rowHeight));
            }
            return new Layout(tiles);
        }

        /** So many tiles side by side across an area of the face, from the left. */
        public static Layout row(int count, Tile area) {
            return grid(count, count, area);
        }
    }
}

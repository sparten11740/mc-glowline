package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.controller.rules.PanelTiles;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.rules.Glow;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/**
 * The controller's face: the swatches' order, and every page's tiles on each part of a panel, each touched where it is
 * drawn.
 */
class PanelControlsTest {
    /** The swatches go round the colour wheel from red to pink, then brown, then the whites and greys, then own. */
    @Test
    void swatchesGoRoundTheWheel() {
        List<String> names = PanelControls.SWATCHES.stream().map(colour -> colour == null ? "own" : colour.name())
            .toList();
        assertEquals(List.of("red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "black",
            "purple", "magenta", "pink", "brown", "warm_white", "white", "light_gray", "gray", "own"), names);
    }

    /** Every page of every part has a tile for each of its controls and each tab, none overlapping, all on the face. */
    @Test
    void tilesLieApartOnTheFace() {
        for (Face face : faces()) {
            PanelTiles.Layout layout = PanelControls.layout(face.page(), face.part());
            assertEquals(PanelControls.controls(face.page(), face.part()).size(), layout.size(),
                face + " has a tile per control");
            assertTilesApart(face, layout);
        }
    }

    /** Each tile of a face's layout lies on the face, and no two overlap. */
    private static void assertTilesApart(Face face, PanelTiles.Layout layout) {
        for (int one = 0; one < layout.size(); one++) {
            PanelTiles.Tile tile = layout.get(one);
            assertTrue(tile.left() >= 0 && tile.bottom() >= 0 && tile.right() <= 1 && tile.top() <= 1);
            for (int other = one + 1; other < layout.size(); other++) {
                assertFalse(overlap(tile, layout.get(other)), face + ": tiles " + one + " and " + other);
            }
        }
    }

    /** A touch on the middle of each tile is its control: the swatches, the suns and the tabs to each page. */
    @Test
    void touchesFindTheirControls() {
        for (Face face : faces()) {
            PanelTiles.Layout layout = PanelControls.layout(face.page(), face.part());
            for (int tile = 0; tile < layout.size(); tile++) {
                PanelTiles.Tile at = layout.get(tile);
                assertEquals(PanelControls.controls(face.page(), face.part()).get(tile),
                    PanelControls.at(face.page(), face.part(), at.middleX(), at.middleY()));
            }
        }
        assertNull(PanelControls.at(PanelControls.Page.COLOURS, PanelPart.SINGLE, 0.01, 0.99),
            "the casing is no control");
    }

    /**
     * A wide panel's halves never show one tab twice: its left half shows the colours, with no tabs, reaching down
     * over their row, and its right half a tab for each other page; a single panel has a tab for every page.
     */
    @Test
    void wideHalvesShareTheTabs() {
        assertEquals(List.of(), tabs(PanelControls.Page.COLOURS, PanelPart.LEFT));
        assertEquals(List.of(PanelControls.Page.LIGHT, PanelControls.Page.REDSTONE),
            tabs(PanelControls.Page.LIGHT, PanelPart.RIGHT));
        assertEquals(List.of(PanelControls.Page.values()), tabs(PanelControls.Page.COLOURS, PanelPart.SINGLE));
        double lowest = PanelControls.layout(PanelControls.Page.COLOURS, PanelPart.LEFT).tiles().stream()
            .mapToDouble(PanelTiles.Tile::bottom).min().orElseThrow();
        assertTrue(lowest < 0.1, "the colours reach down over the tabs' row, from " + lowest);
        assertEquals(PanelControls.Page.COLOURS, PanelPart.LEFT.shown(PanelControls.Page.LIGHT));
        assertEquals(PanelControls.Page.LIGHT, PanelPart.RIGHT.shown(PanelControls.Page.COLOURS));
    }

    /** A page as the face of a part of a panel shows it. */
    private record Face(PanelControls.Page page, PanelPart part) {
    }

    /** Every page each part of a panel shows. */
    private static List<Face> faces() {
        return Arrays.stream(PanelPart.values()).flatMap(part -> part.pages().stream().map(page -> new Face(page,
            part))).toList();
    }

    /** The pages a face's tabs turn to, in their order. */
    private static List<PanelControls.Page> tabs(PanelControls.Page page, PanelPart part) {
        return PanelControls.controls(page, part).stream().filter(PanelControls.Tab.class::isInstance)
            .map(control -> ((PanelControls.Tab) control).page()).toList();
    }

    /** The swatches set the colour, the own colours' swatch none; the suns set the glow; the tabs turn the page. */
    @Test
    void controlsChangeTheSetting() {
        StripColour red = PanelControls.SWATCHES.get(0);
        LightSetting placed = LightSetting.PLACED;
        assertEquals(red, new PanelControls.Swatch(red).changed(placed).colour());
        assertNull(new PanelControls.Swatch(null).changed(placed.withColour(red)).colour());
        assertEquals(Glow.LOW, new PanelControls.Sun(Glow.LOW).changed(placed).glow());
        assertEquals(PanelControls.Page.LIGHT,
            new PanelControls.Tab(PanelControls.Page.LIGHT).pageAfter(PanelControls.Page.COLOURS));
        assertTrue(PanelControls.SWATCHES.stream().filter(Objects::isNull).count() == 1);
    }

    private static boolean overlap(PanelTiles.Tile one, PanelTiles.Tile other) {
        return one.left() < other.right() && other.left() < one.right() && one.bottom() < other.top()
            && other.bottom() < one.top();
    }
}

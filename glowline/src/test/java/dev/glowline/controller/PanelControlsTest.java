package dev.glowline.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.controller.rules.PanelTiles;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.rules.Glow;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Test;

/** The controller's face: the swatches' order, and every page's tiles, each touched where it is drawn. */
class PanelControlsTest {
    /** The swatches go round the colour wheel from red to pink, then brown, then the whites and greys, then own. */
    @Test
    void swatchesGoRoundTheWheel() {
        List<String> names = PanelControls.SWATCHES.stream().map(colour -> colour == null ? "own" : colour.name())
            .toList();
        assertEquals(List.of("red", "orange", "yellow", "lime", "green", "cyan", "light_blue", "blue", "black",
            "purple", "magenta", "pink", "brown", "warm_white", "white", "light_gray", "gray", "own"), names);
    }

    /** Every page has a tile for each of its controls and each tab, none overlapping, all on the face. */
    @Test
    void tilesLieApartOnTheFace() {
        for (PanelControls.Page page : PanelControls.Page.values()) {
            PanelTiles.Layout layout = PanelControls.layout(page);
            assertEquals(PanelControls.controls(page).size(), layout.size(), page + " has a tile per control");
            for (int one = 0; one < layout.size(); one++) {
                PanelTiles.Tile tile = layout.get(one);
                assertTrue(tile.left() >= 0 && tile.bottom() >= 0 && tile.right() <= 1 && tile.top() <= 1);
                for (int other = one + 1; other < layout.size(); other++) {
                    assertFalse(overlap(tile, layout.get(other)), page + ": tiles " + one + " and " + other);
                }
            }
        }
    }

    /** A touch on the middle of each tile is its control: the swatches, the suns and the tabs to each page. */
    @Test
    void touchesFindTheirControls() {
        for (PanelControls.Page page : PanelControls.Page.values()) {
            PanelTiles.Layout layout = PanelControls.layout(page);
            for (int tile = 0; tile < layout.size(); tile++) {
                PanelTiles.Tile at = layout.get(tile);
                assertEquals(PanelControls.controls(page).get(tile),
                    PanelControls.at(page, at.middleX(), at.middleY()));
            }
        }
        assertNull(PanelControls.at(PanelControls.Page.COLOURS, 0.01, 0.99), "the casing is no control");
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

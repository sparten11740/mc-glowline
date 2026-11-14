package dev.glowline.controller.client;

import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelStatus;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.PanelTiles;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.rules.Glow;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A controller's face as it is drawn, all pictures (ported from Skyliners' LED panel): dark glass in a black casing; on
 * the paint drop's page a swatch of each colour and, for the run's own colours, one striped in several; on the sun's
 * page a sun for each glow, a dark ring struck through for dark, two eyes peering out of it, since in the dark monsters
 * come, and brighter with more rays up to full, in the colour the runs show; along the bottom the tabs, a paint drop
 * and a sun. The tile under the crosshair brightens and stands out a hair; what is set now, the colour, the glow and
 * the page shown, has a white border round the inside of its edge. Everything is in blocks on the face, at full
 * brightness.
 */
public final class PanelArt {
    private static final int CASING = 0xFF15171C;
    private static final int GLASS = 0xFF090A0D;
    private static final int TILE = 0xFF1F232A;
    private static final int DARK_ICON = 0xFF5B616C;
    private static final int EYES = 0xFFFFD34D;
    private static final int WHITE = 0xFFF2F6FB;
    private static final int BORDER_DARK = 0xFF0B0D10;
    /** The colours striped across the run's own colours' swatch, as a hand-laid pattern might be. */
    private static final int[] OWN_STRIPES = {0xFFFF3040, 0xFFF2F6FB, 0xFF4070FF, 0xFFFFD840};
    /** The casing round the glass, in blocks on the face. */
    private static final double CASING_WIDTH = 0.025;
    /** Lifts each layer off the one below it, in blocks. */
    private static final float LAYER = 0.001F;
    /** The tile looked at: how far its colour is brightened toward white, as a share, and how far out it stands. */
    private static final float LOOKED_LIGHTER = 0.25F;
    private static final double LOOKED_GROW = 0.006;
    /** The border of what is set now, and the dark line inside it, each as a share of the tile's shorter side. */
    private static final double BORDER_WIDTH = 0.06;
    private static final double BORDER_LINE = 0.025;
    /** The suns: the off ring, its hole and stroke, where rays start and how far each glow reaches, as shares. */
    private static final double RING = 0.3;
    private static final double RING_HOLE = 0.21;
    private static final double STROKE = 0.06;
    private static final double RAY_FROM = 0.24;
    private static final double RAY_STEP = 0.07;
    /** The eyes in the off ring: how far apart, how big, as shares of the tile. */
    private static final double EYE_APART = 0.07;
    private static final double EYE_SIZE = 0.035;
    /** The lamp: its dot, as a share of its size; how dim a blink goes, as a share; and how long a blink takes. */
    private static final double LAMP_SIZE = 0.28;
    private static final double LAMP_DIM = 0.25;
    private static final double LAMP_BLINK_TICKS = 40;
    /** How many pieces a round shape is drawn of. */
    private static final int ROUND = 16;
    /**
     * A mode's tile: how many lights its little strip has, how much of the tile's width it spans and how much of its
     * height it is thick, as shares, and the gap between two lights, as a share of a light's width.
     */
    private static final int MODE_LIGHTS = 6;
    private static final double MODE_STRIP = 0.8;
    private static final double MODE_THICKNESS = 0.22;
    private static final double MODE_GAP = 0.12;

    /** How each kind of control is drawn on its tile, by its class. */
    private static final Map<Class<?>, Painter> PAINTERS = Map.of(
        PanelControls.Swatch.class, PanelArt::swatch,
        PanelControls.Sun.class, PanelArt::sun,
        PanelControls.ModeTile.class, PanelArt::mode,
        PanelControls.Tab.class, PanelArt::tab);

    /** How a control is drawn on its tile, set as it is and looked at or not. */
    @FunctionalInterface
    private interface Painter {
        void paint(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face, Look look);
    }

    /** What the face shows: the page, the setting its runs are set to, and the time, by the drawing clock. */
    private record Face(PanelControls.Page page, LightSetting setting, double ticks) {
    }

    /**
     * A controller as a frame draws its face: the page it shows, what its runs are set to, the tile looked at (or none,
     * -1), whether it lights a run, the time, by the drawing clock, and whether the player sees lights calmly, its
     * mode tiles then standing still.
     */
    public record View(PanelControls.Page page, LightSetting setting, int looked, PanelStatus status, double ticks,
        boolean calm) {
    }

    /** How a tile stands: looked at under the crosshair, and set now. */
    private record Look(boolean looked, boolean set) {
    }

    private PanelArt() {
    }

    /** Draws a controller's face as a frame sees it; its mode tiles and its lamp move by the drawing clock. */
    public static void draw(Shapes shapes, View view) {
        PanelControls.Page page = view.page();
        LightSetting setting = view.setting();
        int looked = view.looked();
        double ticks = view.ticks();
        shapes.rect(0, 0, 1, 1, LAYER, CASING);
        shapes.rect(CASING_WIDTH, CASING_WIDTH, 1 - CASING_WIDTH, 1 - CASING_WIDTH, 2 * LAYER, GLASS);
        Face face = new Face(page, setting, view.calm() ? 0 : ticks);
        PanelTiles.Layout layout = PanelControls.layout(page);
        List<PanelControls.Control> controls = PanelControls.controls(page);
        for (int tile = 0; tile < layout.size(); tile++) {
            PanelControls.Control control = controls.get(tile);
            Look look = new Look(tile == looked, isSet(control, face));
            PanelTiles.Tile button = layout.get(tile).inset(PanelControls.INSET);
            PAINTERS.getOrDefault(control.getClass(), PanelArt::blank).paint(shapes,
                look.looked() ? button.inset(-LOOKED_GROW) : button, control, face, look);
            if (look.set()) {
                border(shapes, button);
            }
        }
        lamp(shapes, PanelControls.LAMP.inset(PanelControls.INSET), view);
    }

    /**
     * The lamp at the end of the bottom row, saying whether the panel lights a run: a dot in the run's colour while it
     * does; a strip broken by a gap while it touches none; a grey dot slowly blinking while another panel lights it.
     */
    private static void lamp(Shapes shapes, PanelTiles.Tile lamp, View view) {
        double x = lamp.middleX();
        double y = lamp.middleY();
        double size = lamp.side();
        if (view.status() == PanelStatus.NO_RUN) {
            shapes.rect(lamp.left(), y - 0.08 * size, x - 0.12 * size, y + 0.08 * size, 3 * LAYER, DARK_ICON);
            shapes.rect(x + 0.12 * size, y - 0.08 * size, lamp.right(), y + 0.08 * size, 3 * LAYER, DARK_ICON);
            return;
        }
        int colour = view.status() == PanelStatus.LIT ? scaled(shownColour(view.setting()), view.setting().glow()
            .looks()) : scaled(WHITE, (float) (LAMP_DIM + (1 - LAMP_DIM) * blink(view.ticks())));
        shapes.disc(x, y, LAMP_SIZE * size, ROUND, 3 * LAYER, colour);
    }

    /** A slow blink, from 0 to 1 and back, once in {@link #LAMP_BLINK_TICKS}, smooth so it never flashes. */
    private static double blink(double ticks) {
        return 0.5 - 0.5 * Math.cos(2 * Math.PI * ticks / LAMP_BLINK_TICKS);
    }

    /** Whether a control is what the face is set to now: its colour, its glow, or its page shown. */
    private static boolean isSet(PanelControls.Control control, Face face) {
        return control.changed(face.setting()).equals(face.setting()) && control.pageAfter(face.page()) == face.page();
    }

    /** A swatch: its colour, or the run's own colours striped. */
    private static void swatch(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face,
        Look look) {
        StripColour colour = ((PanelControls.Swatch) control).colour();
        if (colour != null) {
            shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(0xFF000000 | colour.rgb(),
                look));
            return;
        }
        double width = tile.width() / OWN_STRIPES.length;
        for (int stripe = 0; stripe < OWN_STRIPES.length; stripe++) {
            double left = tile.left() + stripe * width;
            shapes.rect(left, tile.bottom(), left + width, tile.top(), 3 * LAYER, lit(OWN_STRIPES[stripe], look));
        }
    }

    /** A sun on its tile: a dark ring struck through, eyes peering out, for dark; lit, bigger and with more rays. */
    private static void sun(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face, Look look) {
        Glow glow = ((PanelControls.Sun) control).glow();
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
        double x = tile.middleX();
        double y = tile.middleY();
        double size = tile.side();
        if (glow == Glow.DARK) {
            shapes.disc(x, y, RING * size, ROUND, 4 * LAYER, DARK_ICON);
            shapes.disc(x, y, RING_HOLE * size, ROUND, 5 * LAYER, lit(TILE, look));
            shapes.disc(x - EYE_APART * size, y, EYE_SIZE * size, ROUND, 6 * LAYER, EYES);
            shapes.disc(x + EYE_APART * size, y, EYE_SIZE * size, ROUND, 6 * LAYER, EYES);
            double reach = RING * size;
            shapes.line(x - reach, y - reach, x + reach, y + reach, 7 * LAYER, STROKE * size, DARK_ICON);
            return;
        }
        int colour = scaled(shownColour(face.setting()), glow.looks());
        int rays = 4 * glow.ordinal();
        double out = RAY_FROM + RAY_STEP * (glow.ordinal() + 1);
        for (int ray = 0; ray < rays; ray++) {
            double angle = 2 * Math.PI * ray / rays;
            shapes.line(x + Math.sin(angle) * RAY_FROM * size, y + Math.cos(angle) * RAY_FROM * size,
                x + Math.sin(angle) * out * size, y + Math.cos(angle) * out * size, 4 * LAYER, STROKE * size, colour);
        }
        shapes.disc(x, y, (RAY_FROM - RAY_STEP + 0.03 * glow.ordinal()) * size, ROUND, 5 * LAYER, colour);
    }

    /**
     * A mode's tile: a little strip of a few lights across its middle, doing now what the mode does, in the colour the
     * runs show and its partner.
     */
    private static void mode(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face,
        Look look) {
        Mode mode = ((PanelControls.ModeTile) control).mode();
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
        int colour = shownColour(face.setting());
        int partner = 0xFF000000 | PanelControls.partner(face.setting().colour()).rgb();
        double width = tile.width() * MODE_STRIP / MODE_LIGHTS;
        double left = tile.middleX() - tile.width() * MODE_STRIP / 2;
        double half = tile.height() * MODE_THICKNESS / 2;
        for (int light = 0; light < MODE_LIGHTS; light++) {
            int rgb = mode.light(face.ticks(), light, MODE_LIGHTS - 1, colour & 0xFFFFFF, partner & 0xFFFFFF);
            double from = left + light * width;
            shapes.rect(from + width * MODE_GAP, tile.middleY() - half, from + width * (1 - MODE_GAP),
                tile.middleY() + half, 4 * LAYER, 0xFF000000 | rgb);
        }
    }

    /** A tab: a paint drop for the colours' page, a sun for the glow's, in the colour the runs show. */
    private static void tab(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face, Look look) {
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
        double x = tile.middleX();
        double y = tile.middleY();
        double size = tile.side();
        int colour = shownColour(face.setting());
        if (((PanelControls.Tab) control).page() == PanelControls.Page.COLOURS) {
            shapes.disc(x, y - 0.08 * size, 0.24 * size, ROUND, 4 * LAYER, colour);
            shapes.triangle(x - 0.21 * size, y + 0.02 * size, x + 0.21 * size, y + 0.02 * size, x, y + 0.4 * size,
                4 * LAYER, colour);
            return;
        }
        shapes.disc(x, y, 0.18 * size, ROUND, 4 * LAYER, colour);
        for (int ray = 0; ray < 8; ray++) {
            double angle = Math.PI * ray / 4;
            shapes.line(x + Math.sin(angle) * 0.26 * size, y + Math.cos(angle) * 0.26 * size,
                x + Math.sin(angle) * 0.4 * size, y + Math.cos(angle) * 0.4 * size, 4 * LAYER, 0.06 * size, colour);
        }
    }

    /** A tile of a control with no picture of its own: plain. */
    private static void blank(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face,
        Look look) {
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
    }

    /** The white border round the inside of a tile's edge, a dark line inside it, over its picture. */
    private static void border(Shapes shapes, PanelTiles.Tile tile) {
        double width = BORDER_WIDTH * tile.side();
        double line = BORDER_LINE * tile.side();
        ring(shapes, tile, width, 8 * LAYER, WHITE);
        ring(shapes, tile.inset(width), line, 8 * LAYER, BORDER_DARK);
    }

    /** A ring of rectangles so wide round the inside of a tile's edge. */
    private static void ring(Shapes shapes, PanelTiles.Tile tile, double width, float z, int argb) {
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.bottom() + width, z, argb);
        shapes.rect(tile.left(), tile.top() - width, tile.right(), tile.top(), z, argb);
        shapes.rect(tile.left(), tile.bottom() + width, tile.left() + width, tile.top() - width, z, argb);
        shapes.rect(tile.right() - width, tile.bottom() + width, tile.right(), tile.top() - width, z, argb);
    }

    /** The colour the runs show, as opaque red, green and blue: the setting's, or warm white for their own. */
    private static int shownColour(LightSetting setting) {
        return 0xFF000000 | Objects.requireNonNullElse(setting.colour(), dev.glowline.strip.StripColours.WARM_WHITE)
            .rgb();
    }

    /** A tile's colour as it stands: brightened toward white while looked at. */
    private static int lit(int argb, Look look) {
        if (!look.looked()) {
            return argb;
        }
        int red = (int) ((argb >> 16 & 0xFF) + (255 - (argb >> 16 & 0xFF)) * LOOKED_LIGHTER);
        int green = (int) ((argb >> 8 & 0xFF) + (255 - (argb >> 8 & 0xFF)) * LOOKED_LIGHTER);
        int blue = (int) ((argb & 0xFF) + (255 - (argb & 0xFF)) * LOOKED_LIGHTER);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }

    /** A colour at a share of its brightness, opaque. */
    private static int scaled(int argb, float share) {
        int red = Math.round((argb >> 16 & 0xFF) * share);
        int green = Math.round((argb >> 8 & 0xFF) * share);
        int blue = Math.round((argb & 0xFF) * share);
        return 0xFF000000 | red << 16 | green << 8 | blue;
    }
}

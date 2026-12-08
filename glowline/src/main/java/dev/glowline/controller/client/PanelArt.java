package dev.glowline.controller.client;

import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelControls;
import dev.glowline.controller.PanelPart;
import dev.glowline.controller.PanelStatus;
import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.controller.rules.PanelTiles;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.rules.Glow;
import java.util.EnumMap;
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
    /** Redstone's red, a lit lamp's yellow, a lever's wood and a copper bulb's casing. */
    private static final int WIRE = 0xFFD8251E;
    private static final int LAMP_LIT = 0xFFFFD34D;
    private static final int WOOD = 0xFF8A6A3D;
    /** A redstone torch's head with no signal: a dull, dark red. */
    private static final int UNLIT_RED = 0xFF5E1712;
    private static final int COPPER = 0xFFC46A3C;
    /** A zombie's skin and the dark of its eyes and mouth, and a bell's gold; how much of the lamp its face fills. */
    private static final int ZOMBIE = 0xFF4F8A3B;
    private static final int ZOMBIE_DARK = 0xFF1E3318;
    private static final int BELL = 0xFFE5B23C;
    private static final double MONSTER_FACE = 0.8;
    /** How wide the redstone wire across a locked tile is, as a share of the tile's shorter side. */
    private static final double WIRE_WIDTH = 0.06;
    /** How long the pulse's dot takes to run along its line, in ticks. */
    private static final double PULSE_TICKS = 30;
    /** The colours striped across the run's own colours' swatch, as a hand-laid pattern might be. */
    private static final int[] OWN_STRIPES = {0xFFFF3040, 0xFFF2F6FB, 0xFF2040FF, 0xFFFFD840};
    /** The casing round the glass, in blocks on the face. */
    private static final double CASING_WIDTH = 0.025;
    /**
     * Lifts each layer off the one below it, in blocks; also how far a layer's copy over a light renderer's light may
     * be drawn nearer than it lies and stay behind the layer over it ({@link FaceDrawing#FARTHEST}).
     */
    static final float LAYER = 0.001F;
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
    /** Half the width of the unlit torch's stick and of its head, as shares of the lamp's side. */
    private static final double TORCH_STICK = 0.06;
    private static final double TORCH_HEAD = 0.1;
    private static final double LAMP_BLINK_TICKS = 40;
    /**
     * The red of a panel that cannot pay for its light, a redstone lamp's, and how long its blink takes, in ticks: a
     * third of a cycle a second, so its red changes less than once a second, as plan 4.5 asks of red.
     */
    private static final int UNPOWERED_RED = 0xFFE0322A;
    private static final double UNPOWERED_BLINK_TICKS = 60;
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
        PanelControls.RedstoneTile.class, PanelArt::redstone,
        PanelControls.SceneTile.class, PanelArt::scene,
        PanelControls.AlarmTile.class, PanelArt::alarm,
        PanelControls.Tab.class, PanelArt::tab);
    /** Each redstone setting's picture, drawn round a tile's middle, so big. */
    private static final Map<RedstoneSetting, Picture> REDSTONE_PICTURES = redstonePictures();
    /** How the lamp shows each status. */
    private static final Map<PanelStatus, Lamp> LAMPS = lamps();

    /** A picture drawn round a point of a face, so big, at a time by the drawing clock. */
    @FunctionalInterface
    private interface Picture {
        void draw(Shapes shapes, double x, double y, double size, double ticks);
    }

    /** How the lamp is drawn on its tile for a status, as a frame sees the panel. */
    @FunctionalInterface
    private interface Lamp {
        void draw(Shapes shapes, PanelTiles.Tile lamp, View view);
    }

    /** How a control is drawn on its tile, set as it is and looked at or not. */
    @FunctionalInterface
    private interface Painter {
        void paint(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face, Look look);
    }

    /**
     * What the face shows: the page, the setting its runs are set to, the time, by the drawing clock, the signal
     * redstone gives, and the scenes saved.
     */
    private record Face(PanelControls.Page page, LightSetting setting, double ticks, int signal,
        List<LightSetting> scenes) {
    }

    /**
     * A controller as a frame draws its face: the page it shows, on which part of a panel, what its runs are set to and
     * what they show now, redstone having its say, the tile looked at (or none, -1), whether it lights a run, the time,
     * by the drawing clock, whether the player sees lights calmly, its mode tiles then standing still, the signal
     * redstone gives it, its scenes (each, or nothing where none is saved), and whether its alarm sees a monster, its
     * lamp then showing a monster's face; the lamp only on a part with tabs.
     */
    public record View(PanelControls.Page page, PanelPart part, LightSetting setting, LightSetting shown, int looked,
        PanelStatus status, double ticks, boolean calm, int signal, List<LightSetting> scenes, boolean alarmed) {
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
        Face face = new Face(page, setting, view.calm() ? 0 : ticks, view.signal(), view.scenes());
        PanelTiles.Layout layout = PanelControls.layout(page, view.part());
        List<PanelControls.Control> controls = PanelControls.controls(page, view.part());
        for (int tile = 0; tile < layout.size(); tile++) {
            PanelControls.Control control = controls.get(tile);
            Look look = new Look(tile == looked, control.isSet(setting, page, view.signal()));
            PanelTiles.Tile button = layout.get(tile).inset(PanelControls.INSET);
            PAINTERS.getOrDefault(control.getClass(), PanelArt::blank).paint(shapes,
                look.looked() ? button.inset(-LOOKED_GROW) : button, control, face, look);
            if (control.locked(setting)) {
                shapes.line(button.left(), button.bottom(), button.right(), button.top(), 9 * LAYER,
                    WIRE_WIDTH * button.side(), WIRE);
            }
            if (look.set()) {
                border(shapes, button);
            }
        }
        if (view.part().tabbed()) {
            lamp(shapes, PanelControls.LAMP.inset(PanelControls.INSET), view);
        }
    }

    /**
     * The lamp at the end of the bottom row, saying whether the panel lights a run, and if not, why not, by its status
     * ({@link #LAMPS}); a monster's face while its alarm rings.
     */
    private static void lamp(Shapes shapes, PanelTiles.Tile lamp, View view) {
        if (view.alarmed()) {
            monsterFace(shapes, lamp.middleX(), lamp.middleY(), lamp.side() * MONSTER_FACE);
            return;
        }
        LAMPS.get(view.status()).draw(shapes, lamp, view);
    }

    /**
     * How the lamp shows each status: lighting a run, a dot in the colour the run shows, as bright, or an unlit
     * redstone torch while redstone keeps the run dark; touching no strip, a strip broken by a gap; another panel
     * lighting it, a grey dot slowly blinking; unable to pay for its light, a red dot blinking more slowly still.
     */
    private static Map<PanelStatus, Lamp> lamps() {
        Map<PanelStatus, Lamp> lamps = new EnumMap<>(PanelStatus.class);
        lamps.put(PanelStatus.LIT, PanelArt::litLamp);
        lamps.put(PanelStatus.NO_RUN, PanelArt::gapLamp);
        lamps.put(PanelStatus.TAKEN, (shapes, lamp, view) -> blinkingLamp(shapes, lamp, WHITE,
            blink(view.ticks(), LAMP_BLINK_TICKS)));
        lamps.put(PanelStatus.UNPOWERED, (shapes, lamp, view) -> blinkingLamp(shapes, lamp, UNPOWERED_RED,
            blink(view.ticks(), UNPOWERED_BLINK_TICKS)));
        return lamps;
    }

    /** The lamp of a panel lighting a run: a dot as its run shows, or an unlit torch while redstone keeps it dark. */
    private static void litLamp(Shapes shapes, PanelTiles.Tile lamp, View view) {
        if (darkByRedstone(view)) {
            unlitTorch(shapes, lamp.middleX(), lamp.middleY(), lamp.side());
            return;
        }
        shapes.disc(lamp.middleX(), lamp.middleY(), LAMP_SIZE * lamp.side(), ROUND, 3 * LAYER,
            scaled(shownColour(view.shown()), view.shown().glow().looks()));
    }

    /** The lamp of a panel touching no strip: a strip broken by a gap. */
    private static void gapLamp(Shapes shapes, PanelTiles.Tile lamp, View view) {
        double x = lamp.middleX();
        double y = lamp.middleY();
        double size = lamp.side();
        shapes.rect(lamp.left(), y - 0.08 * size, x - 0.12 * size, y + 0.08 * size, 3 * LAYER, DARK_ICON);
        shapes.rect(x + 0.12 * size, y - 0.08 * size, lamp.right(), y + 0.08 * size, 3 * LAYER, DARK_ICON);
    }

    /** The lamp as a dot of a colour, dimmed as far as a blink has it, 0 dim to 1 bright. */
    private static void blinkingLamp(Shapes shapes, PanelTiles.Tile lamp, int colour, double blink) {
        shapes.disc(lamp.middleX(), lamp.middleY(), LAMP_SIZE * lamp.side(), ROUND, 3 * LAYER,
            scaled(colour, (float) (LAMP_DIM + (1 - LAMP_DIM) * blink)));
    }

    /** Whether redstone keeps the runs dark though the panel is set to light them (plan 4.3). */
    private static boolean darkByRedstone(View view) {
        return view.shown().glow() == Glow.DARK && view.setting().glow() != Glow.DARK;
    }

    /** A redstone torch, unlit: a wooden stick under a dull red head, as one with no signal stands. */
    private static void unlitTorch(Shapes shapes, double x, double y, double size) {
        shapes.rect(x - TORCH_STICK * size, y - 0.34 * size, x + TORCH_STICK * size, y + 0.12 * size, 3 * LAYER,
            WOOD);
        shapes.rect(x - TORCH_HEAD * size, y + 0.08 * size, x + TORCH_HEAD * size, y + 0.3 * size, 4 * LAYER,
            UNLIT_RED);
    }

    /** A slow blink, from 0 to 1 and back, once in so many ticks, smooth so it never flashes. */
    private static double blink(double ticks, double blinkTicks) {
        return 0.5 - 0.5 * Math.cos(2 * Math.PI * ticks / blinkTicks);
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

    /** A redstone setting's tile: its picture, in redstone's red and the lamp's yellow. */
    private static void redstone(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face,
        Look look) {
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
        REDSTONE_PICTURES.get(((PanelControls.RedstoneTile) control).redstone()).draw(shapes, tile.middleX(),
            tile.middleY(), tile.side(), face.ticks());
    }

    /** The alarm's tile: a zombie's head, and a bell beside it, gold while armed, dim while not. */
    private static void alarm(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face,
        Look look) {
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
        double size = tile.side();
        monsterFace(shapes, tile.middleX() - 0.14 * size, tile.middleY(), 0.5 * size);
        int bell = face.setting().alarm() ? BELL : DARK_ICON;
        double bx = tile.middleX() + 0.24 * size;
        shapes.triangle(bx - 0.14 * size, tile.middleY() - 0.14 * size, bx + 0.14 * size, tile.middleY() - 0.14 * size,
            bx, tile.middleY() + 0.16 * size, 4 * LAYER, bell);
        shapes.disc(bx, tile.middleY() - 0.18 * size, 0.04 * size, ROUND, 4 * LAYER, bell);
    }

    /** A zombie's face, so big, round a point: green, with dark eyes and mouth. */
    private static void monsterFace(Shapes shapes, double x, double y, double size) {
        double half = size / 2;
        shapes.rect(x - half, y - half, x + half, y + half, 4 * LAYER, ZOMBIE);
        shapes.rect(x - 0.32 * size, y + 0.04 * size, x - 0.1 * size, y + 0.2 * size, 5 * LAYER, ZOMBIE_DARK);
        shapes.rect(x + 0.1 * size, y + 0.04 * size, x + 0.32 * size, y + 0.2 * size, 5 * LAYER, ZOMBIE_DARK);
        shapes.rect(x - 0.18 * size, y - 0.3 * size, x + 0.18 * size, y - 0.18 * size, 5 * LAYER, ZOMBIE_DARK);
    }

    /** A scene's tile: its number as so many bars, in the colour saved as that scene, dim where none is. */
    private static void scene(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face,
        Look look) {
        int scene = ((PanelControls.SceneTile) control).scene();
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
        LightSetting saved = face.scenes().get(scene);
        int colour = saved == null ? DARK_ICON : shownColour(saved);
        double size = tile.side();
        double width = 0.12 * size;
        double left = tile.middleX() - (scene + 1) * width;
        for (int bar = 0; bar <= scene; bar++) {
            double from = left + 2 * bar * width + width / 2;
            shapes.rect(from, tile.middleY() - 0.3 * size, from + width, tile.middleY() + 0.3 * size, 4 * LAYER,
                colour);
        }
    }

    /**
     * The redstone settings' pictures: dust struck through for off; a lever beside a lamp for the switch, the lamp
     * dark for its inverse; a copper bulb for the toggle; a torch beside growing suns for the dimmer; four bars rising
     * for the scenes; a bar half filled for the gauge; a dot running along a line for the pulse.
     */
    private static Map<RedstoneSetting, Picture> redstonePictures() {
        Map<RedstoneSetting, Picture> pictures = new EnumMap<>(RedstoneSetting.class);
        pictures.put(RedstoneSetting.OFF, (shapes, x, y, size, ticks) -> struckDust(shapes, x, y, size));
        pictures.put(RedstoneSetting.SWITCH, (shapes, x, y, size, ticks) -> leverAndLamp(shapes, x, y, size, LAMP_LIT));
        pictures.put(RedstoneSetting.INVERTED, (shapes, x, y, size, ticks) -> leverAndLamp(shapes, x, y, size,
            DARK_ICON));
        pictures.put(RedstoneSetting.TOGGLE, (shapes, x, y, size, ticks) -> bulb(shapes, x, y, size));
        pictures.put(RedstoneSetting.DIMMER, (shapes, x, y, size, ticks) -> dimmer(shapes, x, y, size));
        pictures.put(RedstoneSetting.SCENES, (shapes, x, y, size, ticks) -> risingBars(shapes, x, y, size));
        pictures.put(RedstoneSetting.GAUGE, (shapes, x, y, size, ticks) -> gauge(shapes, x, y, size));
        pictures.put(RedstoneSetting.PULSE, (shapes, x, y, size, ticks) -> pulse(shapes, x, y, size, ticks));
        return pictures;
    }

    private static void struckDust(Shapes shapes, double x, double y, double size) {
        for (int speck = 0; speck < 5; speck++) {
            double angle = 2 * Math.PI * speck / 5;
            shapes.disc(x + Math.cos(angle) * 0.18 * size, y + Math.sin(angle) * 0.18 * size, 0.07 * size, ROUND,
                4 * LAYER, WIRE);
        }
        shapes.line(x - 0.3 * size, y - 0.3 * size, x + 0.3 * size, y + 0.3 * size, 5 * LAYER, STROKE * size,
            DARK_ICON);
    }

    private static void leverAndLamp(Shapes shapes, double x, double y, double size, int lamp) {
        shapes.rect(x - 0.36 * size, y - 0.3 * size, x - 0.12 * size, y - 0.2 * size, 4 * LAYER, DARK_ICON);
        shapes.line(x - 0.24 * size, y - 0.22 * size, x - 0.1 * size, y + 0.2 * size, 4 * LAYER, 0.06 * size,
            WOOD);
        shapes.disc(x + 0.2 * size, y, 0.16 * size, ROUND, 4 * LAYER, lamp);
    }

    private static void bulb(Shapes shapes, double x, double y, double size) {
        shapes.rect(x - 0.26 * size, y - 0.26 * size, x + 0.26 * size, y + 0.26 * size, 4 * LAYER, COPPER);
        shapes.disc(x, y, 0.15 * size, ROUND, 5 * LAYER, LAMP_LIT);
    }

    private static void dimmer(Shapes shapes, double x, double y, double size) {
        shapes.rect(x - 0.34 * size, y - 0.3 * size, x - 0.28 * size, y + 0.1 * size, 4 * LAYER, WOOD);
        shapes.disc(x - 0.31 * size, y + 0.16 * size, 0.06 * size, ROUND, 4 * LAYER, WIRE);
        for (int sun = 0; sun < 3; sun++) {
            shapes.disc(x - 0.08 * size + sun * 0.17 * size, y, (0.05 + 0.03 * sun) * size, ROUND, 4 * LAYER,
                LAMP_LIT);
        }
    }

    private static void risingBars(Shapes shapes, double x, double y, double size) {
        for (int bar = 0; bar < RedstoneSetting.SCENES_KEPT; bar++) {
            double left = x - 0.32 * size + bar * 0.17 * size;
            shapes.rect(left, y - 0.3 * size, left + 0.11 * size, y - 0.3 * size + (bar + 1) * 0.15 * size,
                4 * LAYER, WIRE);
        }
    }

    private static void gauge(Shapes shapes, double x, double y, double size) {
        shapes.rect(x - 0.36 * size, y - 0.12 * size, x + 0.36 * size, y + 0.12 * size, 4 * LAYER, DARK_ICON);
        shapes.rect(x - 0.33 * size, y - 0.09 * size, x + 0.05 * size, y + 0.09 * size, 5 * LAYER, WIRE);
    }

    private static void pulse(Shapes shapes, double x, double y, double size, double ticks) {
        shapes.line(x - 0.36 * size, y, x + 0.36 * size, y, 4 * LAYER, 0.04 * size, DARK_ICON);
        double along = (ticks % PULSE_TICKS) / PULSE_TICKS;
        shapes.disc(x - 0.36 * size + along * 0.72 * size, y, 0.09 * size, ROUND, 5 * LAYER, WIRE);
    }

    /** A tab: a paint drop for the colours' page, a sun for the glow's, in the colour the runs show. */
    private static void tab(Shapes shapes, PanelTiles.Tile tile, PanelControls.Control control, Face face, Look look) {
        shapes.rect(tile.left(), tile.bottom(), tile.right(), tile.top(), 3 * LAYER, lit(TILE, look));
        double x = tile.middleX();
        double y = tile.middleY();
        double size = tile.side();
        int colour = shownColour(face.setting());
        PanelControls.Page page = ((PanelControls.Tab) control).page();
        if (page == PanelControls.Page.REDSTONE) {
            struckFree(shapes, x, y, size);
            return;
        }
        if (page == PanelControls.Page.COLOURS) {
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

    /** The redstone page's tab: a pinch of redstone dust. */
    private static void struckFree(Shapes shapes, double x, double y, double size) {
        for (int speck = 0; speck < 5; speck++) {
            double angle = 2 * Math.PI * speck / 5 + 0.4;
            shapes.disc(x + Math.cos(angle) * 0.16 * size, y + Math.sin(angle) * 0.16 * size, 0.08 * size, ROUND,
                4 * LAYER, WIRE);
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

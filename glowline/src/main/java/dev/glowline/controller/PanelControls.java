package dev.glowline.controller;

import dev.glowline.controller.rules.PanelTiles;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.rules.Glow;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

/**
 * Where a controller's controls lie on its face, as touch-panel tiles (see {@link PanelTiles}), so the server makes out
 * what a touch landed on and a client lights up the tile under the crosshair by the same tiles (docs/plan.md 4.3).
 * Every control is a picture or a colour, never a word. The face shows one page at a time, picked by the tabs along its
 * bottom, each a picture: the paint drop's page holds a swatch for each of the strip's colours, round the colour wheel
 * and then the whites and greys, and one for the run's own colours; the sun's page holds four suns, from a dark ring
 * struck through (dark) to blazing. Positions are in blocks on the face, from its bottom left corner as the viewer sees
 * it.
 */
public final class PanelControls {
    /** What touching a tile does: to the setting of the runs, and to the page the face shows; and how it sounds. */
    public interface Control {
        /** The setting once this control is touched. */
        LightSetting changed(LightSetting setting);

        /** The sound it makes as it is touched. */
        Note note();

        /** The page the face shows once this control is touched. */
        default Page pageAfter(Page shown) {
            return shown;
        }
    }

    /** A sound a control makes as it is touched, and how high. */
    public record Note(SoundEvent sound, float pitch) {
        /** Plays it at a controller, for everyone near. */
        void play(Level level, BlockPos pos) {
            level.playSound(null, pos, sound, SoundSource.BLOCKS, VOLUME, pitch);
        }
    }

    /**
     * A swatch: its colour, or (nothing) the run's own colours, each strip lit in the colour it was laid in. It chimes,
     * higher the further along the swatches it is, two octaves from the first to the last.
     */
    public record Swatch(@Nullable StripColour colour) implements Control {
        @Override
        public LightSetting changed(LightSetting setting) {
            return setting.withColour(colour);
        }

        @Override
        public Note note() {
            double along = SWATCHES.indexOf(colour) / (double) (SWATCHES.size() - 1);
            int semitones = (int) Math.round(along * SWATCH_RANGE);
            return new Note(SoundEvents.NOTE_BLOCK_CHIME.value(), LOWEST_PITCH * (float) Math.pow(2, semitones / 12.0));
        }
    }

    /**
     * A sun: how brightly the runs glow. A lit sun rings, higher the brighter; the dark one powers down, as a beacon
     * switched off does.
     */
    public record Sun(Glow glow) implements Control {
        @Override
        public LightSetting changed(LightSetting setting) {
            return setting.withGlow(glow);
        }

        @Override
        public Note note() {
            return glow == Glow.DARK ? new Note(SoundEvents.BEACON_DEACTIVATE, DARK_PITCH)
                : new Note(SoundEvents.AMETHYST_BLOCK_CHIME, LOWEST_PITCH + SUN_STEP * glow.ordinal());
        }
    }

    /** A tab, turning the face to its page, as a book's page turns. */
    public record Tab(Page page) implements Control {
        @Override
        public LightSetting changed(LightSetting setting) {
            return setting;
        }

        @Override
        public Note note() {
            return new Note(SoundEvents.BOOK_PAGE_TURN, 1);
        }

        @Override
        public Page pageAfter(Page shown) {
            return page;
        }
    }

    /** The pages a controller's face shows, one at a time, in the order of their tabs. */
    public enum Page {
        COLOURS,
        LIGHT
    }

    /** How loud the controls are; how high the lowest note is, as a pitch; and how far the swatches' notes rise. */
    private static final float VOLUME = 0.6F;
    private static final float LOWEST_PITCH = 0.7F;
    private static final int SWATCH_RANGE = 24;
    /** How much higher each lit sun rings than the one below it, and how high the dark one powers down. */
    private static final float SUN_STEP = 0.35F;
    private static final float DARK_PITCH = 1.4F;
    /** How far in from its tile each control is drawn: half the gap between two, so a touch in the gap picks one. */
    public static final double INSET = 0.012;
    /** Where the tabs lie, side by side along the bottom, and where a page's controls lie, above them. */
    private static final PanelTiles.Tile TABS = new PanelTiles.Tile(0.06, 0.04, 0.94, 0.17);
    private static final PanelTiles.Tile PAGE = new PanelTiles.Tile(0.06, 0.22, 0.94, 0.94);
    /** How many swatches a row holds. */
    private static final int SWATCH_COLUMNS = 6;
    /**
     * How much colour a colour must have, as saturation from 0 to 1, and how bright its brightest part must be, 0 to
     * 255, to stand on the colour wheel; deep colours with less brightness (brown) follow it, then the whites and
     * greys.
     */
    private static final float WHEEL_SATURATION = 0.35F;
    private static final int WHEEL_BRIGHTNESS = 204;
    /** Where the wheel starts, as a hue from 0 to 1: a little before pure red, so reds a hair toward pink lead it. */
    private static final float WHEEL_START = 0.96F;

    /**
     * The swatches' colours in the order their tiles show them: round the colour wheel from red to pink, then deep
     * colours (brown), then the whites and greys from brightest, the undyed warm white first of equals, and the run's
     * own colours (null) last. Worked out from the strip's colour table, so a colour added there finds its place.
     */
    public static final List<StripColour> SWATCHES = swatches();

    /** Each page's controls, then the tabs, in the order of its tiles; and the tiles. */
    private static final Map<Page, List<Control>> CONTROLS = new EnumMap<>(Page.class);
    private static final Map<Page, PanelTiles.Layout> LAYOUTS = new EnumMap<>(Page.class);

    static {
        page(Page.COLOURS, SWATCHES.stream().<Control>map(Swatch::new).toList(), SWATCH_COLUMNS);
        List<Control> suns = Arrays.stream(Glow.values()).<Control>map(Sun::new).toList();
        page(Page.LIGHT, suns, suns.size());
    }

    private PanelControls() {
    }

    /** A page's controls, then the tabs, in the order of its tiles. */
    public static List<Control> controls(Page page) {
        return CONTROLS.get(page);
    }

    /** A page's tiles: its controls', in rows from the top, then the tabs', along the bottom. */
    public static PanelTiles.Layout layout(Page page) {
        return LAYOUTS.get(page);
    }

    /** The control at a point on the face showing a page; nothing off every tile. */
    @Nullable
    public static Control at(Page page, double across, double up) {
        int tile = layout(page).at(across, up);
        return tile < 0 ? null : controls(page).get(tile);
    }

    /** Lays out a page: its own controls in rows of so many over the page's area, then a tab for every page. */
    private static void page(Page page, List<Control> own, int columns) {
        List<Control> controls = new ArrayList<>(own);
        Arrays.stream(Page.values()).map(Tab::new).forEach(controls::add);
        List<PanelTiles.Tile> tiles = new ArrayList<>(PanelTiles.Layout.grid(own.size(), columns, PAGE.inset(-INSET))
            .tiles());
        tiles.addAll(PanelTiles.Layout.row(Page.values().length, TABS.inset(-INSET)).tiles());
        CONTROLS.put(page, List.copyOf(controls));
        LAYOUTS.put(page, new PanelTiles.Layout(tiles));
    }

    private static List<StripColour> swatches() {
        Comparator<StripColour> byHue = Comparator.comparingDouble(colour -> (hue(colour.rgb()) - WHEEL_START + 1) % 1);
        Comparator<StripColour> byBrightness = Comparator.comparingInt(colour -> -brightest(colour.rgb()));
        List<StripColour> all = new ArrayList<>();
        all.addAll(StripColours.ALL.stream().filter(PanelControls::onWheel).sorted(byHue).toList());
        all.addAll(StripColours.ALL.stream().filter(colour -> deep(colour) && !onWheel(colour)).sorted(byHue)
            .toList());
        all.addAll(StripColours.ALL.stream().filter(colour -> !deep(colour)).sorted(byBrightness).toList());
        all.add(null);
        return Collections.unmodifiableList(all);
    }

    /** Whether a colour has colour enough to be more than a white or grey. */
    private static boolean deep(StripColour colour) {
        return saturation(colour.rgb()) >= WHEEL_SATURATION;
    }

    /** Whether a colour stands on the colour wheel: colourful and bright. */
    private static boolean onWheel(StripColour colour) {
        return deep(colour) && brightest(colour.rgb()) >= WHEEL_BRIGHTNESS;
    }

    /** A colour's brightest part, red, green or blue, 0 to 255. */
    private static int brightest(int rgb) {
        return Math.max(rgb >> 16 & 0xFF, Math.max(rgb >> 8 & 0xFF, rgb & 0xFF));
    }

    /** How much colour a colour has, from 0 (white or grey) to 1. */
    private static float saturation(int rgb) {
        int max = brightest(rgb);
        int min = Math.min(rgb >> 16 & 0xFF, Math.min(rgb >> 8 & 0xFF, rgb & 0xFF));
        return max == 0 ? 0 : (max - min) / (float) max;
    }

    /** A colour's hue, from 0 (red) round the colour wheel to 1. */
    private static float hue(int rgb) {
        float red = (rgb >> 16 & 0xFF) / 255F;
        float green = (rgb >> 8 & 0xFF) / 255F;
        float blue = (rgb & 0xFF) / 255F;
        float max = Math.max(red, Math.max(green, blue));
        float spread = max - Math.min(red, Math.min(green, blue));
        if (spread == 0) {
            return 0;
        }
        float sixths;
        if (max == red) {
            sixths = (green - blue) / spread;
        } else if (max == green) {
            sixths = 2 + (blue - red) / spread;
        } else {
            sixths = 4 + (red - green) / spread;
        }
        return (sixths / 6 + 1) % 1;
    }
}

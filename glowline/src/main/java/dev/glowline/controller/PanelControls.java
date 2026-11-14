package dev.glowline.controller;

import dev.glowline.controller.rules.Mode;
import dev.glowline.controller.rules.PanelTiles;
import dev.glowline.controller.rules.RedstoneSetting;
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
 * struck through (dark) to blazing. A wide panel's halves share the pages between them (see {@link PanelPart}), each
 * with tabs only for its own. Positions are in blocks on the face, from its bottom left corner as the viewer sees it.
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

        /** The runs' own colours, as a computer set them, once this control is touched: as they were. */
        default RunPixels pixelsAfter(RunPixels pixels) {
            return pixels;
        }

        /**
         * Whether redstone drives what it sets, so touching it does nothing but a locked click: the suns while a dimmer
         * sets the brightness, every colour, sun and mode while scenes choose them.
         */
        default boolean locked(LightSetting setting) {
            return false;
        }

        /** What touching it saves on the controller beyond its setting: nothing, but for a scene's tile. */
        default void saveScene(PanelBlockEntity panel) {
        }

        /**
         * Whether it is what the controller is set to now, as its face marks it: what it sets is set, and the page it
         * turns to is shown; for a scene's tile, whether scenes pick it by the signal heard.
         */
        default boolean isSet(LightSetting setting, Page page, int signal) {
            return changed(setting).equals(setting) && pageAfter(page) == page;
        }
    }

    /**
     * The click a locked control gives, low and dull, as a lever that will not move; made when given, since the game's
     * sounds exist only once it has started, which the unit tests reading the face's layout never do.
     */
    public static Note lockedClick() {
        return new Note(SoundEvents.STONE_BUTTON_CLICK_OFF, LOCKED_PITCH);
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
        public boolean locked(LightSetting setting) {
            return setting.redstone() == RedstoneSetting.SCENES;
        }

        /** A colour chosen replaces the colours a computer set, as the player at the panel always wins. */
        @Override
        public RunPixels pixelsAfter(RunPixels pixels) {
            return RunPixels.NONE;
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
        public boolean locked(LightSetting setting) {
            return setting.redstone() == RedstoneSetting.DIMMER || setting.redstone() == RedstoneSetting.SCENES;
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

    /**
     * A mode's tile, a little strip doing what the mode does: the runs move so. Each mode has a short sound of its own,
     * a whoosh, a twinkle or a beat.
     */
    public record ModeTile(Mode mode) implements Control {
        @Override
        public LightSetting changed(LightSetting setting) {
            return setting.withMode(mode);
        }

        @Override
        public boolean locked(LightSetting setting) {
            return setting.redstone() == RedstoneSetting.SCENES;
        }

        @Override
        public Note note() {
            return ModeNotes.NOTES.get(mode);
        }
    }

    /** A redstone setting's tile, a picture of what it does: the runs answer redstone so. It clicks as a lever does. */
    public record RedstoneTile(RedstoneSetting redstone) implements Control {
        @Override
        public LightSetting changed(LightSetting setting) {
            return setting.withRedstone(redstone);
        }

        @Override
        public Note note() {
            return new Note(SoundEvents.LEVER_CLICK, REDSTONE_PITCH + REDSTONE_STEP * redstone.ordinal());
        }
    }

    /**
     * A scene's tile, its number shown in bars: touching it saves the controller's colour, glow and mode now as that
     * scene, for scenes to pick by the signal; it chimes higher for each later scene.
     */
    public record SceneTile(int scene) implements Control {
        @Override
        public LightSetting changed(LightSetting setting) {
            return setting;
        }

        @Override
        public Note note() {
            return new Note(SoundEvents.NOTE_BLOCK_BELL.value(), LOWEST_PITCH + SUN_STEP * scene);
        }

        @Override
        public void saveScene(PanelBlockEntity panel) {
            panel.saveScene(scene);
        }

        @Override
        public boolean isSet(LightSetting setting, Page page, int signal) {
            return setting.redstone() == RedstoneSetting.SCENES && RedstoneSetting.sceneOf(signal) == scene;
        }
    }

    /**
     * The alarm's tile, a zombie's head with a bell: touching it arms the alarm, or disarms it, which turns the runs
     * orange-red and pulses them while a monster comes near (see {@link PanelBlockEntity#alarmed}). It rings.
     */
    public record AlarmTile() implements Control {
        @Override
        public LightSetting changed(LightSetting setting) {
            return setting.withAlarm(!setting.alarm());
        }

        @Override
        public Note note() {
            return new Note(SoundEvents.BELL_BLOCK, ALARM_PITCH);
        }

        @Override
        public boolean isSet(LightSetting setting, Page page, int signal) {
            return setting.alarm();
        }
    }

    /** The pages a controller's face shows, one at a time, in the order of their tabs. */
    public enum Page {
        COLOURS,
        LIGHT,
        REDSTONE
    }

    /** How loud the controls are; how high the lowest note is, as a pitch; and how far the swatches' notes rise. */
    private static final float VOLUME = 0.6F;
    private static final float LOWEST_PITCH = 0.7F;
    private static final int SWATCH_RANGE = 24;
    /**
     * How high the redstone tiles click, the first, and each next higher; and how low a locked control clicks, as
     * pitches.
     */
    private static final float REDSTONE_PITCH = 0.6F;
    private static final float REDSTONE_STEP = 0.08F;
    private static final float LOCKED_PITCH = 0.5F;
    /** How high the alarm's tile rings, as a pitch. */
    private static final float ALARM_PITCH = 1.5F;
    /** How much higher each lit sun rings than the one below it, and how high the dark one powers down. */
    private static final float SUN_STEP = 0.35F;
    private static final float DARK_PITCH = 1.4F;
    /** How far in from its tile each control is drawn: half the gap between two, so a touch in the gap picks one. */
    public static final double INSET = 0.012;
    /**
     * Where the tabs lie, side by side along the bottom, the lamp at that row's end (no control: it shows, but does
     * nothing), and where a page's controls lie, above them.
     */
    private static final PanelTiles.Tile TABS = new PanelTiles.Tile(0.06, 0.04, 0.78, 0.17);
    public static final PanelTiles.Tile LAMP = new PanelTiles.Tile(0.81, 0.04, 0.94, 0.17);
    private static final PanelTiles.Tile PAGE = new PanelTiles.Tile(0.06, 0.22, 0.94, 0.94);
    /** On the sun's page, where the suns lie, along its top, and where the modes lie, in a grid under them. */
    private static final PanelTiles.Tile SUNS = new PanelTiles.Tile(0.06, 0.72, 0.94, 0.94);
    private static final PanelTiles.Tile MODES = new PanelTiles.Tile(0.06, 0.22, 0.94, 0.68);
    private static final int MODE_COLUMNS = 3;
    /** On the redstone page, where its settings lie, in rows across its top, and where the scenes lie, under them. */
    private static final PanelTiles.Tile REDSTONES = new PanelTiles.Tile(0.06, 0.52, 0.94, 0.94);
    private static final PanelTiles.Tile SCENES = new PanelTiles.Tile(0.06, 0.22, 0.94, 0.46);
    private static final int REDSTONE_COLUMNS = 4;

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

    /** Each part's pages' controls, then its tabs, in the order of their tiles; and the tiles. */
    private static final Map<PanelPart, Map<Page, List<Control>>> CONTROLS = new EnumMap<>(PanelPart.class);
    private static final Map<PanelPart, Map<Page, PanelTiles.Layout>> LAYOUTS = new EnumMap<>(PanelPart.class);

    static {
        Map<Page, List<Section>> pages = new EnumMap<>(Page.class);
        pages.put(Page.COLOURS, List.of(new Section(SWATCHES.stream().<Control>map(Swatch::new).toList(),
            SWATCH_COLUMNS, PAGE)));
        List<Control> suns = Arrays.stream(Glow.values()).<Control>map(Sun::new).toList();
        List<Control> modes = Arrays.stream(Mode.values()).<Control>map(ModeTile::new).toList();
        pages.put(Page.LIGHT, List.of(new Section(suns, suns.size(), SUNS), new Section(modes, MODE_COLUMNS, MODES)));
        List<Control> redstones = Arrays.stream(RedstoneSetting.values()).<Control>map(RedstoneTile::new).toList();
        List<Control> scenes = new ArrayList<>(java.util.stream.IntStream.range(0, RedstoneSetting.SCENES_KEPT)
            .<Control>mapToObj(SceneTile::new).toList());
        scenes.add(new AlarmTile());
        pages.put(Page.REDSTONE, List.of(new Section(redstones, REDSTONE_COLUMNS, REDSTONES),
            new Section(scenes, scenes.size(), SCENES)));
        for (PanelPart part : PanelPart.values()) {
            part.pages().forEach(page -> lay(part, page, pages.get(page)));
        }
    }

    /** Some of a page's controls, in rows of so many over an area of it. */
    private record Section(List<Control> controls, int columns, PanelTiles.Tile area) {
    }

    private PanelControls() {
    }

    /**
     * The controls of a page on the face of a part of a panel, then its tabs, in the order of their tiles; of the page
     * it shows in its place, for a page it cannot show.
     */
    public static List<Control> controls(Page page, PanelPart part) {
        return CONTROLS.get(part).get(part.shown(page));
    }

    /** The tiles of a page on the face of a part of a panel: its controls', in rows from the top, then its tabs'. */
    public static PanelTiles.Layout layout(Page page, PanelPart part) {
        return LAYOUTS.get(part).get(part.shown(page));
    }

    /** The control at a point on the face of a part of a panel showing a page; nothing off every tile. */
    @Nullable
    public static Control at(Page page, PanelPart part, double across, double up) {
        int tile = layout(page, part).at(across, up);
        return tile < 0 ? null : controls(page, part).get(tile);
    }

    /**
     * Lays out a page on the face of a part of a panel: each section's controls in rows over its area, then a tab for
     * each page the part shows along the bottom; where it shows only the one, the page reaches down over that row.
     */
    private static void lay(PanelPart part, Page page, List<Section> sections) {
        List<Control> controls = new ArrayList<>();
        List<PanelTiles.Tile> tiles = new ArrayList<>();
        for (Section section : sections) {
            controls.addAll(section.controls());
            PanelTiles.Tile area = part.tabbed() ? section.area() : overTabs(section.area());
            tiles.addAll(PanelTiles.Layout.grid(section.controls().size(), section.columns(), area.inset(-INSET))
                .tiles());
        }
        if (part.tabbed()) {
            part.pages().stream().map(Tab::new).forEach(controls::add);
            tiles.addAll(PanelTiles.Layout.row(part.pages().size(), TABS.inset(-INSET)).tiles());
        }
        CONTROLS.computeIfAbsent(part, any -> new EnumMap<>(Page.class)).put(page, List.copyOf(controls));
        LAYOUTS.computeIfAbsent(part, any -> new EnumMap<>(Page.class)).put(page, new PanelTiles.Layout(tiles));
    }

    /** An area of a page stretched upright so the page, from the tabs' row to its top, fills the face above none. */
    private static PanelTiles.Tile overTabs(PanelTiles.Tile area) {
        double scale = (PAGE.top() - TABS.bottom()) / PAGE.height();
        return new PanelTiles.Tile(area.left(), TABS.bottom() + (area.bottom() - PAGE.bottom()) * scale, area.right(),
            TABS.bottom() + (area.top() - PAGE.bottom()) * scale);
    }

    /**
     * The colour a two-colour mode takes turns with: on the colour wheel, the one across from it, so the two stand
     * apart and red never meets green, which red-green colour-blind players cannot tell apart; for the whites and
     * greys, the other white; for the run's own colours, warm white.
     */
    public static StripColour partner(@Nullable StripColour colour) {
        List<StripColour> wheel = SWATCHES.stream().filter(each -> each != null && onWheel(each)).toList();
        int at = wheel.indexOf(colour);
        if (at >= 0) {
            return wheel.get((at + wheel.size() / 2) % wheel.size());
        }
        return colour == StripColours.WARM_WHITE ? StripColours.named("white") : StripColours.WARM_WHITE;
    }

    /**
     * Each mode's sound, as its tile is touched, made the first time one is: the game's sounds exist only once it has
     * started, which the unit tests reading the face's layout never do.
     */
    private static final class ModeNotes {
        private static final Map<Mode, Note> NOTES = modeNotes();
    }

    /** Each mode's sound: still a soft pling; breathing a slow whoosh; chasing bits; the rainbow a high chime. */
    private static Map<Mode, Note> modeNotes() {
        Map<Mode, Note> notes = new EnumMap<>(Mode.class);
        notes.put(Mode.STILL, new Note(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F));
        notes.put(Mode.BREATHE, new Note(SoundEvents.PHANTOM_FLAP, 0.7F));
        notes.put(Mode.CHASE, new Note(SoundEvents.NOTE_BLOCK_BIT.value(), 1.5F));
        notes.put(Mode.RAINBOW, new Note(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.8F));
        notes.put(Mode.SPARKLE, new Note(SoundEvents.AMETHYST_CLUSTER_PLACE, 1.6F));
        notes.put(Mode.CLUB, new Note(SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1));
        notes.put(Mode.FLICKER, new Note(SoundEvents.FIRECHARGE_USE, 1.6F));
        notes.put(Mode.FILL, new Note(SoundEvents.BOTTLE_FILL, 1.2F));
        notes.put(Mode.ALTERNATE, new Note(SoundEvents.NOTE_BLOCK_COW_BELL.value(), 1.2F));
        return notes;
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

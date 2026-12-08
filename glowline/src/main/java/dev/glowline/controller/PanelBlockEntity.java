package dev.glowline.controller;

import dev.glowline.Platform;
import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.strip.StripColor;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.Glow;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A controller, the same on every Minecraft version (docs/plan.md 4.1 to 5): what it sets its runs to, the page its
 * face shows, when it was placed, and its redstone side ({@link PanelRedstone}). On the server it lights the runs of
 * the strips it touches, each strip once, no strip a controller placed before it lights, as many strips a run as the
 * server allows, in what its setting shows now as redstone has it; it walks its runs again whenever strips near them
 * change, and sets the glow of at most so many strips a tick, so relighting a long run is spread over ticks. The light
 * its runs give off follows redstone at once after a quiet spell, then at most once every two seconds, so a lever
 * answers at once but a fast clock never relights the area each tick; a touch on its face changes it at once. Where its
 * server has controllers take energy ({@link PowerSwitch}), it pays for its strips' light once a second, and its runs
 * go dark while it cannot ({@link PanelPower}), that change of light following as redstone's do. Gone, it
 * hands its strips back to their own colors, glowing full. Each version's {@link LedPanelBlockEntity} only saves and
 * loads it in that version's terms, every part a string under its key ({@link #saved}). Clients are sent it with the
 * chunk and whenever it changes, and draw anew.
 */
public abstract class PanelBlockEntity extends BlockEntity {
    /** The keys its parts are saved under, its color's in its first, British spelling; saved worlds hold them. */
    private static final String COLOR = "colour";
    private static final String GLOW = "glow";
    private static final String MODE = "mode";
    private static final String REDSTONE = "redstone";
    private static final String PAGE = "page";
    private static final String SECOND_PAGE = "second_page";
    private static final String PLACED = "placed";
    private static final String STATUS = "status";
    private static final String CALM = "calm";
    private static final String RUN_LENGTH = "run_length";
    private static final String ALARM = "alarm";
    private static final String ALARMED = "alarmed";
    private static final String TOUCHES = "touches";
    private static final String PIXELS = "pixels";
    private static final String DISPLAYED = "displayed";
    private static final String GAUGE_BY_DISPLAY = "gauge_by_display";
    private static final String LINKS = "links";
    /** What a copy of it takes (decision 13): its setting, its runs' own colors and its scenes, by their keys. */
    private static final List<String> COPIED = List.of(COLOR, GLOW, MODE, REDSTONE, ALARM, PIXELS,
        PanelRedstone.SCENE + 0, PanelRedstone.SCENE + 1, PanelRedstone.SCENE + 2, PanelRedstone.SCENE + 3);
    /** How a link is saved: a strip's x, y and z between commas, one link from the next between semicolons. */
    private static final String LINK_PARTS = ",";
    private static final String LINK_LIST = ";";
    /** The most runs linked to it from afar, and how far off a strip of one may lie when linked, in blocks. */
    private static final int MOST_LINKS = 8;
    private static final double LINK_REACH = 32;
    /** How often what clients are told of a display link's gauge may change, in ticks: four times a second at most. */
    private static final long DISPLAY_TELL_TICKS = 5;
    /** The most strips whose glow it sets in a tick. */
    private static final int GLOWS_PER_TICK = 64;
    /**
     * The least time between two changes redstone makes to the light its runs give off, in ticks; the first change
     * after a quiet spell comes at once.
     */
    private static final long GLOW_GAP_TICKS = 40;
    /**
     * The alarm: how often it looks for monsters, in ticks; how near a run one must come, sideways and up or down, in
     * blocks; how seldom its bell rings again while monsters stay, in ticks; and how loud it is, heard about 16 blocks
     * off.
     */
    private static final long ALARM_LOOK_TICKS = 20;
    private static final int ALARM_SIDEWAYS = 6;
    private static final int ALARM_UP_DOWN = 3;
    private static final long BELL_TICKS = 100;
    private static final float BELL_VOLUME = 1;
    /**
     * The box round what a client draws for it: how long it is kept before its runs are walked for it again, in ticks;
     * and how far past its blocks and its strips' it reaches, in blocks, as a halo reaches three pixels out from a
     * bar's side (see the client's {@code Halos}) and a bar's light a hair past the bar.
     */
    private static final long DRAWN_TICKS = 20;
    private static final double DRAWN_MARGIN = 0.25;
    /** What hears of controllers ticking in a client's level, seen or not: what casts their runs' light there. */
    private static final List<Consumer<PanelBlockEntity>> TICKING_CLIENT = new CopyOnWriteArrayList<>();
    /** What hears of controllers leaving a client's level, broken or unloaded: what casts their runs' light there. */
    private static final List<Consumer<PanelBlockEntity>> LEAVING_CLIENT = new CopyOnWriteArrayList<>();

    private LightSetting setting = LightSetting.PLACED;
    /** Its runs' own colors as a computer set them, shown where its setting shows the runs' own. */
    private RunPixels pixels = RunPixels.NONE;
    private PanelControls.Page page = PanelControls.Page.COLORS;
    /** The page a wide panel's right half shows: its suns at first, so its colors and its suns are both at hand. */
    private PanelControls.Page secondPage = PanelControls.Page.LIGHT;
    /** When it was placed, by the game's time: of two touching a run, the first placed lights it. */
    private long placed = Long.MAX_VALUE;
    /** Whether its runs are to be walked again, as they are once it loads. */
    private boolean walk = true;
    /** The strips it lights whose glow is still to set. */
    private final Deque<BlockPos> unglowed = new ArrayDeque<>();
    /** Whether it lights a run, and if not, why not, as its lamp shows. */
    private PanelStatus status = PanelStatus.LIT;
    /** Whether its server makes every run move calmly, as a client hears from it. */
    private boolean calmWorld;
    /** The most strips its server lights in one run, as a client hears from it, so it walks them as far. */
    private int runLength = GlowlineConfig.get().runLength();
    private final PanelRedstone redstone = new PanelRedstone();
    private final PanelPower power = new PanelPower(this::setChanged);
    private final PanelRemote<Asked> remote = new PanelRemote<>();
    /** How many times its face has been touched, or a dye taken, so a client sends a wave along the run for each. */
    private int touches;
    /** A strip of each run linked to it from afar, which it lights as it lights those beside it (decision 13). */
    private final List<BlockPos> links = new ArrayList<>();
    /**
     * On the server: the color and glow its strips were last given, the glow redstone asks for and since when, and
     * whether a touch or a change asked from afar wants its light at once.
     */
    @Nullable
    private StripColor shownColor;
    private Glow litGlow = Glow.FULL;
    /** When the light its runs give off last changed, by the game's time; long ago at first. */
    private long glowChangedAt = Long.MIN_VALUE / 2;
    private boolean lightAtOnce = true;
    /** What a comparator reading it gave last, so it is told only of a change. */
    private int comparing;
    /**
     * Whether a monster is near its runs with its alarm armed, as clients are told; and when it last looked and rang.
     */
    private boolean alarmed;
    private long lookedAt = Long.MIN_VALUE / 2;
    private long rangAt = Long.MIN_VALUE / 2;
    /**
     * How full a display link last said its gauge is, 0 to 1, as clients were told, or not a number before one did;
     * whether that, rather than redstone, came last, and so sets the gauge; what the link said since, still to tell;
     * and when clients were told.
     */
    private double displayed = Double.NaN;
    private boolean gaugeByDisplay;
    private double displayAsked = Double.NaN;
    private long displayToldAt = Long.MIN_VALUE / 2;
    /** On a client: the box round everything drawn for it, as last worked out, and when, by the game's time. */
    @Nullable
    private AABB drawn;
    private long drawnAt;

    /** What a controller shows, as asked of it whole: its setting, and its runs' own colors as a computer set them. */
    private record Asked(LightSetting setting, RunPixels pixels) {
    }

    protected PanelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public LightSetting setting() {
        return setting;
    }

    /** The page its own face shows: a wide panel's left half always the colors, whatever page it was given. */
    public PanelControls.Page page() {
        return getBlockState().getValue(PanelBlock.PART).shown(page);
    }

    /** The page a wide panel's right half shows. */
    public PanelControls.Page secondPage() {
        return PanelPart.RIGHT.shown(secondPage);
    }

    /**
     * What its runs show now: its setting as redstone has it (see {@link PanelRedstone#shown}), dark while it cannot
     * pay for their light.
     */
    public LightSetting shown() {
        return poweredOrDark(redstone.shown(setting));
    }

    /** What a setting would show now, as redstone and power have it, as a look before touching previews it. */
    public LightSetting shownWith(LightSetting another) {
        return poweredOrDark(redstone.shown(another));
    }

    /** What its runs show of a setting: the setting, or dark, as the dark sun makes them, while it is unpowered. */
    private LightSetting poweredOrDark(LightSetting shown) {
        return status == PanelStatus.UNPOWERED ? shown.withGlow(Glow.DARK) : shown;
    }

    /**
     * How long after what a controller's runs show changes the light its strips give off has surely followed, in
     * ticks, for so many strips: the least time between two changes redstone makes to it, and the ticks it takes to
     * set that many strips' glow, so many a tick. A client draws the runs over their strips until then.
     */
    public static long glowFollowsTicks(int strips) {
        return GLOW_GAP_TICKS + (strips + GLOWS_PER_TICK - 1) / GLOWS_PER_TICK;
    }

    /**
     * Its energy store, which other mods' cables and generators fill, while its server has controllers take energy;
     * else none.
     */
    @Nullable
    public Platform.EnergyStore energy() {
        return PowerSwitch.required() ? power : null;
    }

    /** The signal redstone gives it, as clients were last told, 0 to 15. */
    public int signal() {
        return redstone.signal();
    }

    /** How many pulses redstone has sent it, for clients to send one along the run for each new one. */
    public int pulses() {
        return redstone.pulses();
    }

    /** A scene saved on it, or nothing. */
    @Nullable
    public LightSetting scene(int index) {
        return redstone.scene(index);
    }

    /**
     * Whether its alarm is armed and a monster is near its runs: they show the alarm, and its lamp a monster's face.
     */
    public boolean alarmed() {
        return alarmed;
    }

    /** Whether it lights a run, and if not, why not. */
    public PanelStatus status() {
        return status;
    }

    /** Whether its server makes every run move calmly (see {@code CalmLights}). */
    public boolean calmWorld() {
        return calmWorld;
    }

    /** The most strips its server lights in one run. */
    public int runLength() {
        return runLength;
    }

    /**
     * Where its runs are found from: beside either half of it, and each strip a run was linked to it by from afar. A
     * run found from any of them it lights, unless a controller placed before it lights that run's strips.
     */
    public List<BlockPos> runStarts() {
        List<BlockPos> starts = new ArrayList<>(links);
        PanelBlock.blocksOf(getBlockState(), worldPosition)
            .forEach(block -> Arrays.stream(Direction.values()).map(block::relative).forEach(starts::add));
        return starts;
    }

    /**
     * The strips it lights, each by its fewest joints from it, as a client finds them: its runs walked as far as its
     * server walks them, keeping those strips its server told it lights.
     */
    public Map<BlockPos, Integer> lit(Level level) {
        return lit(level, true);
    }

    /**
     * The strips it lights, as {@link #lit(Level)} finds them where whose strips they are is told; and where it is not,
     * every strip its runs reach: in a copy of the world a renderer makes, such as a moving Create contraption's, whose
     * blocks keep their places in the contraption, while each strip names what lights it by its place in the world.
     */
    public Map<BlockPos, Integer> lit(Level level, boolean ownersTold) {
        Map<BlockPos, Integer> lit = new HashMap<>();
        runStarts().forEach(start -> addRun(level, start, runLength, lit));
        if (ownersTold) {
            lit.keySet().removeIf(strip -> !worldPosition.equals(StripLights.litBy(level, strip)));
        }
        return lit;
    }

    /**
     * The box round everything a client draws for it: both halves of a wide panel and every strip it lights, with room
     * for their halos, worked out again about once a second, so a strip laid or broken moves it. The game culls its
     * renderer by this box and measures how far off it is to it, so its runs' moving light shows wherever any of them
     * may be seen, though the panel itself is behind the player.
     */
    public AABB drawnBounds() {
        long now = level == null ? 0 : level.getGameTime();
        if (drawn == null || now - drawnAt > DRAWN_TICKS || now < drawnAt) {
            drawn = drawnNow();
            drawnAt = now;
        }
        return drawn;
    }

    /** The box round its blocks and every strip it lights now, each as its whole block, with room for their halos. */
    private AABB drawnNow() {
        List<BlockPos> blocks = new ArrayList<>(PanelBlock.blocksOf(getBlockState(), worldPosition));
        if (level != null) {
            blocks.addAll(lit(level).keySet());
        }
        return blocks.stream().map(AABB::new).reduce(AABB::minmax).orElseThrow().inflate(DRAWN_MARGIN);
    }

    /** When it was placed, by the game's time; never, for one placed before Glowline kept it. */
    public long placedTime() {
        return placed;
    }

    /**
     * What a comparator reading it gives: 15 while its alarm sees a monster, the signal a gauge shows, else how
     * brightly its runs glow, 0 to 15.
     */
    public int comparatorSignal() {
        if (alarmed) {
            return RedstoneSetting.STRONGEST;
        }
        if (setting.redstone() == RedstoneSetting.GAUGE) {
            return (int) Math.round(gaugeShare() * RedstoneSetting.STRONGEST);
        }
        return Math.round(litGlow.light() * (float) RedstoneSetting.STRONGEST / Glow.FULL.light());
    }

    /** Marks it placed now, after every controller before it. */
    void placedAt(long time) {
        placed = time;
        setChanged();
    }

    /**
     * A control on its face touched, or a dye taken as its swatch: its setting and its page as the control has them,
     * whatever was asked from afar dropped, as the player at the panel takes over, and a wave sent along the run.
     */
    void touched(PanelControls.Control control) {
        touched(control, false);
    }

    /** A control touched on a wide panel's second page, its right half's, or (not) on its first, as above. */
    void touched(PanelControls.Control control, boolean onSecond) {
        remote.drop();
        touches++;
        if (onSecond) {
            secondPage = control.pageAfter(secondPage);
        } else {
            page = control.pageAfter(page);
        }
        give(new Asked(control.changed(setting), control.pixelsAfter(pixels)));
        control.saveScene(this);
    }

    /**
     * Takes a setting, from a touch or asked from afar: sent to clients and saved, the runs' light and the alarm's look
     * following at once.
     */
    private void give(Asked next) {
        setting = next.setting();
        pixels = next.pixels();
        lightAtOnce = true;
        lookedAt = Long.MIN_VALUE / 2;
        changed();
        walk = true;
    }

    /** What it was last asked to show, by a touch or from afar, though what was asked from afar may yet be to come. */
    public LightSetting asked() {
        return remote.asked(shows()).setting();
    }

    /** The runs' own colors it was last asked to show, as {@link #asked()}. */
    public RunPixels askedPixels() {
        return remote.asked(shows()).pixels();
    }

    /** Its runs' own colors as a computer set them, as clients were told. */
    public RunPixels pixels() {
        return pixels;
    }

    /** What it shows now, whole. */
    private Asked shows() {
        return new Asked(setting, pixels);
    }

    /**
     * Asks it from afar, as a computer does, for what a control would make of what it was last asked: given within a
     * second, the latest ask winning ({@link PanelRemote}), with no chime and no wave; refused where redstone sets what
     * the control would, as a touch on the face is. Whether it was taken.
     */
    public boolean ask(PanelControls.Control control) {
        Asked last = remote.asked(shows());
        if (control.locked(last.setting())) {
            return false;
        }
        remote.ask(new Asked(control.changed(last.setting()), control.pixelsAfter(last.pixels())));
        return true;
    }

    /**
     * Asks it from afar for its runs' own colors, shown in place of the colors the strips were laid in, its setting
     * turned to the runs' own colors too, so they show; paced and refused as {@link #ask} is.
     */
    public boolean askPixels(RunPixels wanted) {
        Asked last = remote.asked(shows());
        PanelControls.Control own = new PanelControls.Swatch(null);
        if (own.locked(last.setting())) {
            return false;
        }
        remote.ask(new Asked(own.changed(last.setting()), wanted));
        return true;
    }

    /** Saves what it was last asked to show as a scene, as a scene's tile does. */
    public void saveScene(int index) {
        redstone.save(index, asked());
    }

    /**
     * How full a display link says its gauge is, 0 to 1 ({@link dev.glowline.controller.rules.GaugeText}): it sets the
     * gauge from now on, as redstone does when its signal changes, the latest of the two winning; clients are told at
     * most four times a second.
     */
    public void display(double share) {
        displayAsked = Math.max(0, Math.min(1, share));
    }

    /** How full its gauge reads, 0 to 1: as a display link last said, if it spoke after redstone, else the signal. */
    public double gaugeShare() {
        return gaugeByDisplay ? displayed : redstone.signal() / (double) RedstoneSetting.STRONGEST;
    }

    /** What linking a run to it from afar did. */
    public enum Linked {
        /** The run is linked now, and lit as its own. */
        LINKED,
        /** It was linked already, and is handed back now. */
        UNLINKED,
        /** It lies farther off than a link reaches. */
        TOO_FAR,
        /** It has as many runs linked as it may. */
        TOO_MANY,
        /** A controller placed before it lights that run already, which keeps it. */
        TAKEN
    }

    /**
     * Links the run of the strip in a block to it, lit as the runs beside it are, a wave sent along it; or, linked
     * already, hands it back. A strip farther off than 32 blocks, a ninth run, or a run a controller placed before it
     * lights already, is refused. What it did.
     */
    public Linked link(BlockPos strip) {
        Optional<BlockPos> linked = links.stream().filter(link -> runHas(link, strip)).findFirst();
        if (linked.isPresent()) {
            links.remove(linked.get());
        } else if (strip.distSqr(worldPosition) > LINK_REACH * LINK_REACH) {
            return Linked.TOO_FAR;
        } else if (links.size() >= MOST_LINKS) {
            return Linked.TOO_MANY;
        } else if (level != null && litByEarlier(level, PanelRuns.of(level), strip)) {
            return Linked.TAKEN;
        } else {
            links.add(strip.immutable());
            touches++;
        }
        changed();
        walk = true;
        return linked.isPresent() ? Linked.UNLINKED : Linked.LINKED;
    }

    /** The strip of each run linked to it from afar, as clients were told. */
    public List<BlockPos> links() {
        return List.copyOf(links);
    }

    /** Whether the run a link reaches holds a strip. */
    private boolean runHas(BlockPos link, BlockPos strip) {
        return level != null && StripLights.runOf(level, link, GlowlineConfig.get().runLength()).strips()
            .contains(strip);
    }

    /** What a copy of it takes, as an item keeps it (decision 13): its setting, its runs' own colors, its scenes. */
    public Map<String, String> copied() {
        Map<String, String> saved = saved();
        Map<String, String> copied = new LinkedHashMap<>();
        COPIED.forEach(key -> copied.put(key, saved.getOrDefault(key, "")));
        return copied;
    }

    /** Takes what a copy of another kept, as an item it was placed from keeps it, the rest of it left as it is. */
    public void copyFrom(Map<String, String> copy) {
        Map<String, String> merged = saved();
        COPIED.stream().filter(copy::containsKey).forEach(key -> merged.put(key, copy.get(key)));
        load(key -> merged.getOrDefault(key, ""));
        lightAtOnce = true;
        changed();
        walk = true;
    }

    /** How many strips it lights now, on the server. */
    public int stripsLit() {
        return level == null ? 0 : PanelRuns.of(level).litBy(worldPosition).size();
    }

    /** How many times its face has been touched, or a dye taken, as clients were told. */
    public int touches() {
        return touches;
    }

    /** Has it walk its runs again on its next tick, as strips near them changed. */
    void walkAgain() {
        walk = true;
    }

    /**
     * Its tick on the server: redstone heard; a change asked from afar given, once due; what its runs show followed,
     * the light they give off once redstone's ask has held; its runs walked again where they may have changed; their
     * light paid for once a second, where its server takes energy; and some strips' glow set. Its block's ticker ticks
     * it; the GameTests, which play in a single tick, tick it themselves.
     */
    public void serverTick(ServerLevel level) {
        int signal = redstone.signal();
        if (redstone.hear(heard(level), setting.redstone(), level.getGameTime())) {
            gaugeByDisplay &= redstone.signal() == signal;
            changed();
        }
        tellDisplayed(level.getGameTime());
        remote.due(level.getGameTime()).ifPresent(this::give);
        follow(level.getGameTime());
        watchForMonsters(level, level.getGameTime());
        if (walk) {
            walk = false;
            walk(level);
        }
        if (PowerSwitch.required() && power.due()) {
            payForLight(level);
        }
        for (int glowed = 0; glowed < GLOWS_PER_TICK && !unglowed.isEmpty(); glowed++) {
            StripLights.glow(level, unglowed.removeFirst(), litGlow);
        }
        int now = comparatorSignal();
        if (now != comparing) {
            comparing = now;
            PanelBlock.blocksOf(getBlockState(), worldPosition)
                .forEach(block -> level.updateNeighbourForOutputSignal(block, getBlockState().getBlock()));
        }
    }

    /**
     * Takes what a display link said, once a quarter second has passed since clients were told, telling them where it
     * is news: a new reading, or one after redstone's signal changed.
     */
    private void tellDisplayed(long time) {
        if (Double.isNaN(displayAsked) || time - displayToldAt < DISPLAY_TELL_TICKS) {
            return;
        }
        boolean news = displayAsked != displayed || !gaugeByDisplay;
        displayed = displayAsked;
        displayAsked = Double.NaN;
        if (news) {
            gaugeByDisplay = true;
            displayToldAt = time;
            changed();
        }
    }

    /**
     * Follows what its runs show: a new color at once (redstone's changes come four times a second at most), a new
     * glow at once after a quiet spell or a touch, else once two seconds have passed since the last, the latest asked
     * winning; either has the runs walked again and lit anew.
     */
    private void follow(long time) {
        LightSetting shown = shown();
        Glow asked = shown.glow().capped(GlowlineConfig.get().brightestGlow());
        boolean glowDue = asked != litGlow && (lightAtOnce || time - glowChangedAt >= GLOW_GAP_TICKS);
        if (glowDue) {
            litGlow = asked;
            glowChangedAt = time;
        }
        if (glowDue || !Objects.equals(shown.color(), shownColor)) {
            shownColor = shown.color();
            walk = true;
        }
        lightAtOnce = false;
    }

    /**
     * Pays a second of its strips' light, at what the strips it lights cost glowing as redstone would have them: where
     * it is powered no longer, or again, its lamp says so and its runs follow, as they follow redstone.
     */
    private void payForLight(ServerLevel level) {
        Glow asked = redstone.shown(setting).glow().capped(GlowlineConfig.get().brightestGlow());
        if (power.pay(PanelRuns.of(level).litBy(worldPosition).size(), asked)) {
            status = status.powered(power.powered());
            changed();
        }
    }

    /**
     * Looks for monsters near its runs once a second while its alarm is armed: one within so many blocks of a strip,
     * sideways and up or down, sets it off, telling clients and ringing its bell, again every five seconds while one
     * stays; none left, it stops.
     */
    private void watchForMonsters(ServerLevel level, long time) {
        if (time - lookedAt < ALARM_LOOK_TICKS) {
            return;
        }
        lookedAt = time;
        boolean now = setting.alarm() && monsterNear(level);
        if (now && time - rangAt >= BELL_TICKS) {
            rangAt = time;
            level.playSound(null, worldPosition, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, BELL_VOLUME, 1);
        }
        if (now != alarmed) {
            alarmed = now;
            changed();
        }
    }

    /** Whether a monster is within reach of any strip it lights. */
    private boolean monsterNear(ServerLevel level) {
        Set<BlockPos> strips = PanelRuns.of(level).litBy(worldPosition);
        if (strips.isEmpty()) {
            return false;
        }
        AABB around = strips.stream().map(AABB::new).reduce(AABB::minmax).orElseThrow()
            .inflate(ALARM_SIDEWAYS, ALARM_UP_DOWN, ALARM_SIDEWAYS);
        return level.getEntitiesOfClass(Mob.class, around, Enemy.class::isInstance).stream()
            .anyMatch(mob -> strips.stream().anyMatch(strip -> near(mob.blockPosition(), strip)));
    }

    /** Whether a block is within the alarm's reach of a strip, sideways and up or down. */
    private static boolean near(BlockPos at, BlockPos strip) {
        return Math.abs(at.getX() - strip.getX()) <= ALARM_SIDEWAYS
            && Math.abs(at.getZ() - strip.getZ()) <= ALARM_SIDEWAYS
            && Math.abs(at.getY() - strip.getY()) <= ALARM_UP_DOWN;
    }

    /** Gone from the world: hands its strips back to their own colors, and tells controllers left to look again. */
    void gone(Level level) {
        Set<BlockPos> strips = PanelRuns.of(level).forget(worldPosition);
        strips.forEach(strip -> handBack(level, strip));
        walkAllAgain(level);
    }

    /** Tells something, from now on, of every tick of each controller in a client's level, seen or not. */
    public static void whenTickingClient(Consumer<PanelBlockEntity> heard) {
        TICKING_CLIENT.add(heard);
    }

    /**
     * Its tick on a client, whether or not it is in view: told to what casts its runs' light there, which therefore
     * goes on falling on what is in view though the panel and its runs are not. Its block's ticker ticks it.
     */
    void clientTick() {
        TICKING_CLIENT.forEach(heard -> heard.accept(this));
    }

    /** Tells something, from now on, of every controller leaving a client's level, broken or unloaded. */
    public static void whenLeavingClient(Consumer<PanelBlockEntity> heard) {
        LEAVING_CLIENT.add(heard);
    }

    /**
     * Unloaded with its chunk, or gone: on the server, forgotten among its level's controllers, its strips left as they
     * are; on a client, told to what casts its runs' light there.
     */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level == null) {
            return;
        }
        if (level.isClientSide()) {
            LEAVING_CLIENT.forEach(heard -> heard.accept(this));
        } else {
            PanelRuns.of(level).forget(worldPosition);
        }
    }

    /**
     * Finds the strips it lights: the runs of the strips beside it, each as long as the server allows, less those a
     * controller placed before it lights, each by its fewest joints from it, as clients count them; shows its color on
     * each, or a computer's for its place, queues each to glow, and hands back those it lit before and lights no
     * longer.
     */
    private void walk(ServerLevel level) {
        PanelRuns runs = PanelRuns.of(level);
        Map<BlockPos, Integer> mine = new HashMap<>();
        if (links.removeIf(link -> level.isLoaded(link) && !StripLights.isStrip(level, link))) {
            changed();
        }
        int bound = GlowlineConfig.get().runLength();
        runStarts().forEach(start -> addRun(level, start, bound, mine));
        boolean touching = !mine.isEmpty();
        mine.keySet().removeIf(strip -> litByEarlier(level, runs, strip));
        PanelStatus now = PanelStatus.of(touching, !mine.isEmpty()).powered(power.powered());
        if (now != status) {
            status = now;
            changed();
        }
        Set<BlockPos> lost = runs.light(worldPosition, mine.keySet());
        lost.forEach(strip -> handBack(level, strip));
        if (!lost.isEmpty()) {
            walkAllAgain(level);
        }
        unglowed.clear();
        mine.forEach((strip, step) -> StripLights.show(level, strip, shownColor != null ? shownColor
            : pixels.color(step), worldPosition));
        unglowed.addAll(mine.keySet());
    }

    /**
     * Adds the run of a strip, walked to at most so many strips, to those found, each strip by its fewest joints from
     * where it is found.
     */
    private static void addRun(Level level, BlockPos from, int bound, Map<BlockPos, Integer> found) {
        StripLights.runOf(level, from, bound).steps().forEach((strip, step) -> found.merge(strip, step, Math::min));
    }

    /**
     * Whether a strip is lit by a controller placed before this one, which keeps it; one placed after this one is told
     * to walk its runs again, without it.
     */
    private boolean litByEarlier(Level level, PanelRuns runs, BlockPos strip) {
        BlockPos owner = runs.ownerOf(strip);
        if (owner == null || owner.equals(worldPosition)
            || !(level.getBlockEntity(owner) instanceof PanelBlockEntity other)) {
            return false;
        }
        if (other.placed <= placed) {
            return true;
        }
        other.walkAgain();
        return false;
    }

    /** Has every controller in its level walk its runs again, as strips one held may be theirs now. */
    static void walkAllAgain(Level level) {
        walkAgain(level, PanelRuns.of(level).controllers());
    }

    /** The strongest signal redstone gives it, beside either half of a wide panel. */
    private int heard(ServerLevel level) {
        return PanelBlock.blocksOf(getBlockState(), worldPosition).stream().mapToInt(level::getBestNeighborSignal).max()
            .orElse(0);
    }

    /** Has the controller of each panel at the blocks given, either half of a wide one, walk its runs again. */
    static void walkAgain(Level level, Set<BlockPos> panels) {
        panels.stream().map(at -> PanelBlock.controllerAt(level, at)).filter(Objects::nonNull)
            .forEach(PanelBlockEntity::walkAgain);
    }

    /** Hands a strip back to its own color, glowing full, as one no controller lights does. */
    private static void handBack(Level level, BlockPos strip) {
        StripLights.show(level, strip, null, null);
        StripLights.glow(level, strip, Glow.FULL);
    }

    /** Saved, and sent to clients, which draw anew. */
    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Every part of it as it is saved and sent, each a string under its key, which saved worlds hold. */
    protected Map<String, String> saved() {
        Map<String, String> saved = new LinkedHashMap<>();
        saved.put(COLOR, setting.colorName());
        saved.put(GLOW, setting.glow().getSerializedName());
        saved.put(MODE, setting.modeName());
        saved.put(REDSTONE, setting.redstoneName());
        saved.put(PAGE, page.name().toLowerCase(Locale.ROOT));
        saved.put(SECOND_PAGE, secondPage.name().toLowerCase(Locale.ROOT));
        saved.put(PLACED, Long.toString(placed));
        saved.put(STATUS, status.name().toLowerCase(Locale.ROOT));
        saved.put(CALM, Boolean.toString(GlowlineConfig.get().calmWorld()));
        saved.put(RUN_LENGTH, Integer.toString(GlowlineConfig.get().runLength()));
        saved.put(ALARM, Boolean.toString(setting.alarm()));
        saved.put(ALARMED, Boolean.toString(alarmed));
        saved.put(TOUCHES, Integer.toString(touches));
        saved.put(PIXELS, pixels.saved());
        saved.put(DISPLAYED, Double.isNaN(displayed) ? "" : Double.toString(displayed));
        saved.put(GAUGE_BY_DISPLAY, Boolean.toString(gaugeByDisplay));
        saved.put(LINKS, String.join(LINK_LIST, links.stream().map(link -> link.getX() + LINK_PARTS + link.getY()
            + LINK_PARTS + link.getZ()).toList()));
        redstone.saveTo(saved);
        power.saveTo(saved);
        return saved;
    }

    /**
     * Every part of it from its saved strings, as a save or an update from the server has them; a part missing or not
     * understood falls back to as it is when placed.
     */
    protected void load(Function<String, String> saved) {
        setting = LightSetting.read(saved.apply(COLOR), saved.apply(GLOW), saved.apply(MODE), saved.apply(REDSTONE),
            Boolean.parseBoolean(saved.apply(ALARM)));
        alarmed = Boolean.parseBoolean(saved.apply(ALARMED));
        touches = count(saved.apply(TOUCHES));
        pixels = RunPixels.read(saved.apply(PIXELS));
        displayed = share(saved.apply(DISPLAYED));
        gaugeByDisplay = Boolean.parseBoolean(saved.apply(GAUGE_BY_DISPLAY)) && !Double.isNaN(displayed);
        links.clear();
        Arrays.stream(saved.apply(LINKS).split(LINK_LIST)).map(PanelBlockEntity::link).filter(Objects::nonNull)
            .limit(MOST_LINKS).forEach(links::add);
        page = page(saved.apply(PAGE), PanelControls.Page.COLORS);
        secondPage = page(saved.apply(SECOND_PAGE), PanelControls.Page.LIGHT);
        placed = placedTime(saved.apply(PLACED));
        status = PanelStatus.named(saved.apply(STATUS));
        power.loadFrom(saved, status != PanelStatus.UNPOWERED);
        calmWorld = Boolean.parseBoolean(saved.apply(CALM));
        int told = count(saved.apply(RUN_LENGTH));
        runLength = told > 0 ? told : GlowlineConfig.get().runLength();
        redstone.loadFrom(saved);
        drawn = null;
    }

    /** A page as saved, or the one given where not understood. */
    private static PanelControls.Page page(String saved, PanelControls.Page otherwise) {
        return Arrays.stream(PanelControls.Page.values()).filter(each -> each.name().equalsIgnoreCase(saved))
            .findFirst().orElse(otherwise);
    }

    /** A link as saved, its strip's x, y and z, or nothing where not understood. */
    @Nullable
    private static BlockPos link(String saved) {
        String[] parts = saved.split(LINK_PARTS);
        try {
            return parts.length == 3 ? new BlockPos(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                Integer.parseInt(parts[2])) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** A share as saved, 0 to 1, or not a number where missing or not understood. */
    private static double share(String saved) {
        try {
            return saved.isEmpty() ? Double.NaN : Math.max(0, Math.min(1, Double.parseDouble(saved)));
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** A count as saved, or none where missing or not understood. */
    private static int count(String saved) {
        try {
            return saved.isEmpty() ? 0 : Integer.parseInt(saved);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static long placedTime(String saved) {
        try {
            return saved.isEmpty() ? Long.MAX_VALUE : Long.parseLong(saved);
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

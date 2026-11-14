package dev.glowline.controller;

import dev.glowline.config.GlowlineConfig;
import dev.glowline.strip.StripLights;
import dev.glowline.strip.rules.Glow;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A controller, the same on every Minecraft version (docs/plan.md 4.1 to 4.3): what it sets its runs to, the page its
 * face shows, and when it was placed. On the server it lights the runs of the strips it touches, each strip once, no
 * strip a controller placed before it lights, as many strips a run as the server allows; it walks its runs again
 * whenever strips near them change, and sets the glow of at most so many strips a tick, so relighting a long run is
 * spread over ticks. Gone, it hands its strips back to their own colours, glowing full. Each version's
 * {@link LedPanelBlockEntity} only saves and loads it in that version's terms, by names (see {@link LightSetting}).
 * Clients are sent it with the chunk and whenever it changes, and draw its face anew.
 */
public abstract class PanelBlockEntity extends BlockEntity {
    /** The keys its setting, its page and when it was placed are saved under; saved worlds hold them. */
    protected static final String COLOUR = "colour";
    protected static final String GLOW = "glow";
    protected static final String MODE = "mode";
    protected static final String PAGE = "page";
    protected static final String PLACED = "placed";
    protected static final String STATUS = "status";
    protected static final String CALM = "calm";
    /** The most strips whose glow it sets in a tick. */
    private static final int GLOWS_PER_TICK = 64;

    private LightSetting setting = LightSetting.PLACED;
    private PanelControls.Page page = PanelControls.Page.COLOURS;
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

    protected PanelBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public LightSetting setting() {
        return setting;
    }

    public PanelControls.Page page() {
        return page;
    }

    /** Whether it lights a run, and if not, why not. */
    public PanelStatus status() {
        return status;
    }

    /** Whether its server makes every run move calmly (see {@code CalmLights}). */
    public boolean calmWorld() {
        return calmWorld;
    }

    /** Whether its server makes every run move calmly, for clients to hear: the server's setting. */
    protected boolean calmWorldToSend() {
        return GlowlineConfig.get().calmWorld();
    }

    /** When it was placed, by the game's time; never, for one placed before Glowline kept it. */
    public long placedTime() {
        return placed;
    }

    /** Marks it placed now, after every controller before it. */
    void placedAt(long time) {
        placed = time;
        setChanged();
    }

    /** A control on its face touched: its setting and its page as the control has them, sent to clients and saved. */
    void touched(PanelControls.Control control) {
        setting = control.changed(setting);
        page = control.pageAfter(page);
        changed();
        walk = true;
    }

    /** Has it walk its runs again on its next tick, as strips near them changed. */
    void walkAgain() {
        walk = true;
    }

    /**
     * Its tick on the server: its runs walked again where they may have changed, and some strips' glow set. Its block's
     * ticker ticks it; the GameTests, which play in a single tick, tick it themselves.
     */
    public void serverTick(ServerLevel level) {
        if (walk) {
            walk = false;
            walk(level);
        }
        for (int glowed = 0; glowed < GLOWS_PER_TICK && !unglowed.isEmpty(); glowed++) {
            StripLights.glow(level, unglowed.removeFirst(), glow());
        }
    }

    /** Gone from the world: hands its strips back to their own colours, and tells controllers left to look again. */
    void gone(Level level) {
        Set<BlockPos> strips = PanelRuns.of(level).forget(worldPosition);
        strips.forEach(strip -> handBack(level, strip));
        walkAllAgain(level);
    }

    /** Unloaded with its chunk, or gone: forgotten among its level's controllers, its strips left as they are. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide()) {
            PanelRuns.of(level).forget(worldPosition);
        }
    }

    /**
     * Finds the strips it lights: the runs of the strips beside it, each as long as the server allows, less those a
     * controller placed before it lights; shows its colour on each, queues each to glow, and hands back those it lit
     * before and lights no longer.
     */
    private void walk(ServerLevel level) {
        PanelRuns runs = PanelRuns.of(level);
        Set<BlockPos> mine = new HashSet<>();
        for (Direction side : Direction.values()) {
            BlockPos beside = worldPosition.relative(side);
            if (!mine.contains(beside) && StripLights.isStrip(level, beside)) {
                mine.addAll(StripLights.runOf(level, beside, GlowlineConfig.get().runLength()).strips());
            }
        }
        boolean touching = !mine.isEmpty();
        mine.removeIf(strip -> litByEarlier(level, runs, strip));
        PanelStatus now = PanelStatus.of(touching, !mine.isEmpty());
        if (now != status) {
            status = now;
            changed();
        }
        Set<BlockPos> lost = runs.light(worldPosition, mine);
        lost.forEach(strip -> handBack(level, strip));
        if (!lost.isEmpty()) {
            walkAllAgain(level);
        }
        unglowed.clear();
        mine.forEach(strip -> StripLights.show(level, strip, setting.colour()));
        unglowed.addAll(mine);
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

    /** The glow its strips take: its setting's, no brighter than the server allows. */
    private Glow glow() {
        return setting.glow().capped(GlowlineConfig.get().brightestGlow());
    }

    /** Has every controller in its level walk its runs again, as strips one held may be theirs now. */
    static void walkAllAgain(Level level) {
        walkAgain(level, PanelRuns.of(level).controllers());
    }

    /** Has each controller of those at the blocks given walk its runs again. */
    static void walkAgain(Level level, Set<BlockPos> controllers) {
        controllers.stream().map(level::getBlockEntity).filter(PanelBlockEntity.class::isInstance)
            .map(PanelBlockEntity.class::cast).forEach(PanelBlockEntity::walkAgain);
    }

    /** Hands a strip back to its own colour, glowing full, as one no controller lights does. */
    private static void handBack(Level level, BlockPos strip) {
        StripLights.show(level, strip, null);
        StripLights.glow(level, strip, Glow.FULL);
    }

    /** Saved, and sent to clients, which draw its face anew. */
    private void changed() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Its setting, page and placing time, from their saved names, as a save or an update from the server has them. */
    protected void load(String colour, String glow, String mode, String pageName, long placedTime,
        String statusName, boolean calm) {
        calmWorld = calm;
        setting = LightSetting.read(colour, glow, mode);
        status = PanelStatus.named(statusName);
        page = Arrays.stream(PanelControls.Page.values()).filter(each -> each.name().equals(pageName)).findFirst()
            .orElse(PanelControls.Page.COLOURS);
        placed = placedTime;
    }

    /** The name its page is saved under. */
    protected String pageName() {
        return page.name();
    }

    /** The name its status is saved and sent under. */
    protected String statusName() {
        return status.name().toLowerCase(java.util.Locale.ROOT);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}

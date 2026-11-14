package dev.glowline.compat.jade.client;

import dev.glowline.config.GlowlineConfig;
import dev.glowline.controller.LightSetting;
import dev.glowline.controller.PanelBlock;
import dev.glowline.controller.PanelBlockEntity;
import dev.glowline.controller.rules.Alarm;
import dev.glowline.controller.rules.RedstoneSetting;
import dev.glowline.mc.Mc;
import dev.glowline.strip.StripBlockEntity;
import dev.glowline.strip.StripLights;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;
//? if >=1.21.11 {
/*import snownee.jade.api.ui.JadeUI;
*///?} else {
import snownee.jade.api.ui.IElementHelper;
//?}

/**
 * What Jade's tooltip says of a strip or an LED Panel, worked out on the client from the blocks it already has, so a
 * server without Jade serves it as well: how many strips the run has (all a panel lights, for a panel), beside a
 * strip; and where a panel lights them, the colour shown as a swatch with the mode's name, beside the panel; what
 * redstone does to them, beside redstone dust; and the alarm, armed or ringing, beside a bell. The run is walked again
 * at most once a second, for the block looked at.
 */
public enum LightsTooltip implements IBlockComponentProvider {
    /** A strip: its own run, and the panel lighting it, if one does. */
    STRIP("strip") {
        @Override
        Lit look(Level level, BlockPos pos) {
            Set<BlockPos> run = StripLights.runOf(level, pos, GlowlineConfig.get().runLength()).strips();
            Optional<BlockPos> panel = run.stream().flatMap(LightsTooltip::beside).map(at -> controllerAt(level, at))
                .filter(Objects::nonNull).findFirst();
            return new Lit(run.size(), panel.orElse(null), StripBlockEntity.shownOf(level.getBlockEntity(pos)).rgb());
        }
    },
    /** A panel, either half of a wide one: every strip of the runs it lights, from each side, and its setting. */
    PANEL("panel") {
        @Override
        Lit look(Level level, BlockPos pos) {
            BlockPos controller = controllerAt(level, pos);
            if (controller == null) {
                return new Lit(0, null, OWN_COLOURS);
            }
            Set<BlockPos> lit = new HashSet<>();
            PanelBlock.blocksOf(level.getBlockState(controller), controller).stream().flatMap(LightsTooltip::beside)
                .forEach(side -> lit.addAll(StripLights.runOf(level, side, GlowlineConfig.get().runLength()).strips()));
            return new Lit(lit.size(), controller, OWN_COLOURS);
        }
    };

    /**
     * What a look found: how many strips the run has, where the panel lighting them is or nothing, and the colour a
     * strip looked at shows, as red, green and blue, or {@link #OWN_COLOURS} for a panel.
     */
    record Lit(int strips, @Nullable BlockPos panel, int shown) {
    }

    /** A look, kept for the block looked at until it is walked again. */
    private record Seen(LightsTooltip by, BlockPos pos, long at, Lit lit) {
    }

    /** The last look in each level, kept no longer than the level, which it holds no part of. */
    private static final Map<Level, Seen> SEEN = new WeakHashMap<>();

    /** How long a look is kept, in ticks, before the run is walked again. */
    private static final long LOOK_TICKS = 20;
    /** The colour drawn for a run in its own colours, where no one colour is shown: none, a run's colours then. */
    private static final int OWN_COLOURS = -1;
    /** The swatch a colour is shown by, a filled square, and those a run's own colours are: red, green and blue. */
    private static final String SWATCH = "\u25A0";
    private static final int[] OWN_SWATCHES = {0xFF3030, 0x40E040, 0x4060FF};

    private final String path;

    LightsTooltip(String path) {
        this.path = path;
    }

    /** What lights the block at a position, and how many strips with it. */
    abstract Lit look(Level level, BlockPos pos);

    @Override
    public ResourceLocation getUid() {
        return Mc.id(path);
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        Level level = accessor.getLevel();
        Lit lit = lookedAt(level, accessor.getPosition());
        line(tooltip, "glowline:led_strip", Component.translatable("glowline.jade.strips", lit.strips()));
        if (lit.panel() == null || !(level.getBlockEntity(lit.panel()) instanceof PanelBlockEntity panel)) {
            return;
        }
        LightSetting shown = panel.shown();
        int colour = shown.colour() != null ? shown.colour().rgb() : lit.shown();
        line(tooltip, "glowline:led_panel", Component.empty().append(swatch(colour)).append(" ")
            .append(Component.translatable("glowline.mode." + shown.mode().name().toLowerCase(Locale.ROOT))));
        if (shown.redstone() != RedstoneSetting.OFF) {
            line(tooltip, "minecraft:redstone", Component.translatable("glowline.redstone."
                + shown.redstone().name().toLowerCase(Locale.ROOT)));
        }
        if (shown.alarm()) {
            line(tooltip, "minecraft:bell", panel.alarmed() ? ringing()
                : Component.translatable("glowline.jade.alarm_armed"));
        }
    }

    /** The alarm ringing, in its own orange-red. */
    private static Component ringing() {
        return Component.translatable("glowline.jade.alarm_ringing").withStyle(style -> style.withColor(Alarm.COLOUR));
    }

    /** The look at a block, as kept where it is the same block looked at by the same tooltip less than a second ago. */
    private Lit lookedAt(Level level, BlockPos pos) {
        Seen was = SEEN.get(level);
        long now = level.getGameTime();
        boolean fresh = was != null && now >= was.at() && now - was.at() < LOOK_TICKS;
        if (fresh && was.by() == this && was.pos().equals(pos)) {
            return was.lit();
        }
        Lit lit = look(level, pos);
        SEEN.put(level, new Seen(this, pos.immutable(), now, lit));
        return lit;
    }

    /** The six blocks beside one. */
    private static Stream<BlockPos> beside(BlockPos pos) {
        return Arrays.stream(Direction.values()).map(pos::relative);
    }

    /** Where the controller of a panel at a block is, either half of a wide panel's; nothing where no panel is. */
    @Nullable
    private static BlockPos controllerAt(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        PanelBlockEntity panel = state.getBlock() instanceof PanelBlock ? PanelBlock.controllerOf(level, pos, state)
            : null;
        return panel == null ? null : panel.getBlockPos();
    }

    /** A swatch of a colour, or of a run's own colours. */
    private static MutableComponent swatch(int rgb) {
        if (rgb != OWN_COLOURS) {
            return Component.literal(SWATCH).withStyle(style -> style.withColor(rgb));
        }
        MutableComponent swatches = Component.empty();
        Arrays.stream(OWN_SWATCHES).forEach(own -> swatches.append(Component.literal(SWATCH)
            .withStyle(style -> style.withColor(own))));
        return swatches;
    }

    /** A line of the tooltip: a small picture of an item, and words beside it. */
    private static void line(ITooltip tooltip, String item, Component words) {
        ItemStack picture = new ItemStack(Mc.item(item));
        //? if >=1.21.11 {
        /*tooltip.add(JadeUI.smallItem(picture));
        *///?} else {
        tooltip.add(IElementHelper.get().smallItem(picture));
        //?}
        tooltip.append(words);
    }
}

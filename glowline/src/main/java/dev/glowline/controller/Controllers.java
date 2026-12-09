package dev.glowline.controller;

import dev.glowline.Platform;
import dev.glowline.strip.StripColor;
import dev.glowline.strip.StripLights;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The controller feature (docs/plan.md 4): the LED panel, its block entity and its item, registered through the
 * loader's platform and listed beside the strips; its watch on the strips, so a change to strips has the controllers
 * whose runs it may touch walk them again, and a dye used on a strip a controller lights sets its color; and its
 * energy store, offered to the loader's energy API for where panels take energy (docs/plan.md 8, Energy).
 */
public final class Controllers {
    /** How long a panel takes to break by hand, as a block's strength. */
    private static final float STRENGTH = 0.5F;

    private static Supplier<LedPanelBlock> block;
    private static Supplier<BlockEntityType<LedPanelBlockEntity>> blockEntityType;
    /** The panel's items: a single panel's and a wide one's. */
    private static List<Supplier<Item>> items;

    private Controllers() {
    }

    /**
     * Registers the panel's block, block entity and item, lists the item, watches the strips, and finds out whether
     * panels take energy here, offering their energy stores to the loader's energy API.
     */
    public static void register(Platform platform) {
        block = platform.block("led_panel", LedPanelBlock::new, Controllers::properties);
        blockEntityType = platform.blockEntity("led_panel", LedPanelBlockEntity::new, List.of(block));
        PowerSwitch.resolve(platform);
        platform.offerEnergy(new Platform.EnergyOffer<>(blockEntityType, PanelBlockEntity::energy));
        Supplier<Item> item = platform.item("led_panel", properties -> new PanelItem(block.get(), properties));
        platform.list(item);
        Supplier<Item> wide = platform.item("led_panel_wide", properties -> new WidePanelItem(block.get(), properties));
        platform.list(wide);
        items = List.of(item, wide);
        StripLights.watch(Controllers::stripsChanged);
        StripLights.takeDyes(Controllers::dyed);
    }

    /**
     * A dye used on a strip a controller lights sets that controller's color, as its swatch would, or is refused where
     * its swatch is locked, as redstone's scenes set the color.
     */
    private static StripLights.DyeTaken dyed(ServerLevel level, BlockPos strip, StripColor color) {
        BlockPos owner = PanelRuns.of(level).ownerOf(strip);
        if (owner == null || !(level.getBlockEntity(owner) instanceof PanelBlockEntity panel)) {
            return StripLights.DyeTaken.LEFT;
        }
        PanelControls.Control swatch = new PanelControls.Swatch(color);
        if (swatch.locked(panel.setting())) {
            return StripLights.DyeTaken.REFUSED;
        }
        panel.touched(swatch);
        return StripLights.DyeTaken.TAKEN;
    }

    /** The LED panel block. */
    public static LedPanelBlock block() {
        return block.get();
    }

    /** The panel's block entity type. */
    public static BlockEntityType<LedPanelBlockEntity> blockEntityType() {
        return blockEntityType.get();
    }

    /** The panel's items, a single panel's and a wide one's, as each is registered. */
    public static List<Supplier<Item>> items() {
        return items;
    }

    /**
     * Strips changed at a block: the controllers lighting strips beside it, and any beside it, walk their runs again.
     */
    private static void stripsChanged(ServerLevel level, BlockPos pos) {
        Set<BlockPos> near = new HashSet<>(PanelRuns.of(level).near(pos));
        for (Direction side : Direction.values()) {
            near.add(pos.relative(side));
        }
        PanelBlockEntity.walkAgain(level, near);
    }

    /** A panel's properties: quick to break, glass to the ear, and letting light through round its edges. */
    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(STRENGTH).sound(SoundType.GLASS).noOcclusion();
    }
}

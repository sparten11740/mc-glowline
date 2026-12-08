package dev.glowline.strip;

import dev.glowline.Platform;
import dev.glowline.mc.Mc;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

/**
 * The strip feature's blocks and items: the LED strip block, the corner strip block, the junction block, the block
 * entity keeping each's color, and an item for each of their colors (see {@link StripColors}), laying a strip or a
 * corner strip, registered through the loader's platform and listed with the game's colored blocks.
 */
public final class Strips {
    /** How long a strip takes to break by hand, as a block's strength. */
    private static final float STRENGTH = 0.3F;
    /** Blocks that hold a strip on any face though no face of theirs is sturdy, for pack makers to fill. */
    public static final TagKey<Block> HOLDS_STRIPS = TagKey.create(Registries.BLOCK, Mc.id("holds_strips"));

    private static Supplier<LedStripBlock> block;
    private static Supplier<CornerStripBlock> cornerBlock;
    private static Supplier<JunctionStripBlock> junctionBlock;
    private static Supplier<BlockEntityType<LedStripBlockEntity>> blockEntityType;
    /** The item a strip of each color is laid from, by its color. */
    private static final Map<StripColor, Supplier<Item>> ITEMS = new LinkedHashMap<>();

    private Strips() {
    }

    /**
     * Registers the strip's block, the corner strip's and the junction's, the block entity each keeps, and the strip's
     * items, which lay a strip or a corner strip, and lists the items in the creative menu in the table's order. The
     * undyed item is registered last, so it is the one the game takes for the strip's block itself; the corner strip's
     * block and the junction's have no item of their own.
     */
    public static void register(Platform platform) {
        block = platform.block("led_strip", LedStripBlock::new, Strips::properties);
        cornerBlock = platform.block("corner_led_strip", CornerStripBlock::new, Strips::properties);
        junctionBlock = platform.block("led_strip_junction", JunctionStripBlock::new, Strips::properties);
        blockEntityType = platform.blockEntity("led_strip", LedStripBlockEntity::new,
            List.of(block, cornerBlock, junctionBlock));
        List<StripColor> dyedFirst = new ArrayList<>(StripColors.ALL.subList(1, StripColors.ALL.size()));
        dyedFirst.add(StripColors.WARM_WHITE);
        dyedFirst.forEach(color -> ITEMS.put(color, platform.item(color.item(),
            properties -> new LedStripItem(block.get(), properties))));
        ColorWheel.inOrder().forEach(color -> platform.list(ITEMS.get(color)));
        platform.usedOnBlock(StripBehavior::usedSneaking);
    }

    /** The LED strip block. */
    public static LedStripBlock block() {
        return block.get();
    }

    /** The corner strip block, tucked into an edge where two faces meet. */
    public static CornerStripBlock cornerBlock() {
        return cornerBlock.get();
    }

    /** The junction block, a T or a cross flat on one face. */
    public static JunctionStripBlock junctionBlock() {
        return junctionBlock.get();
    }

    /** The block entity type of strips of every kind. */
    public static BlockEntityType<LedStripBlockEntity> blockEntityType() {
        return blockEntityType.get();
    }

    /** The item an undyed strip is laid from. */
    public static Item item() {
        return item(StripColors.WARM_WHITE);
    }

    /** The item a strip of a color is laid from. */
    public static Item item(StripColor color) {
        return ITEMS.get(color).get();
    }

    /** Whether an item lays a strip, of whatever color. */
    public static boolean lays(Item item) {
        return ITEMS.values().stream().anyMatch(laid -> laid.get() == item);
    }

    /** The color of strip an item lays; warm white for any other item. */
    public static StripColor colorOf(Item item) {
        return ITEMS.entrySet().stream().filter(entry -> entry.getValue().get() == item).map(Map.Entry::getKey)
            .findFirst().orElse(StripColors.WARM_WHITE);
    }

    /**
     * A strip's properties, of either kind: quick to break, giving off the light its glow says, walked over and through
     * as rails are, and pushed off by a piston rather than blocking it.
     */
    private static BlockBehaviour.Properties properties() {
        return BlockBehaviour.Properties.of().strength(STRENGTH).sound(SoundType.CANDLE).noOcclusion().noCollission()
            .pushReaction(PushReaction.DESTROY).lightLevel(state -> state.getValue(StripStates.GLOW).light());
    }
}

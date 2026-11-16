package dev.glowline.compat.create;

import com.simibubi.create.api.behaviour.display.DisplayTarget;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.contraption.transformable.MovedBlockTransformerRegistries;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import com.simibubi.create.content.contraptions.StructureTransform;
import dev.glowline.Platform;
import dev.glowline.controller.PanelBlock;
import dev.glowline.controller.PanelFace;
import dev.glowline.strip.StripBlock;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Glowline with Create (6.0 and on): a strip of either kind is attached to each face it lies against, so a contraption
 * that moves the block under it carries the strip along with it, as it does a torch on a wall, rather than leaving it
 * behind to drop. Its colour goes along in its block entity, as every block entity's data does on a contraption. That a
 * strip is placed after what holds it, where a contraption sets its blocks down again, comes from the
 * {@code #create:brittle} tag the generator writes, with no code. A contraption that turned a strip or a panel sets it
 * down turned with it: round a wheel's level axis as much as round a turntable's upright one, the only axis Create's
 * own turning knows them round. An LED Panel is a Display Link's target ({@link PanelDisplayTarget}).
 */
public final class CreateCompat implements Consumer<Platform> {
    @Override
    public void accept(Platform platform) {
        BlockMovementChecks.registerAttachedCheck((state, level, pos, direction) -> attached(state, direction));
        MovedBlockTransformerRegistries.BLOCK_TRANSFORMERS.registerProvider(CreateCompat::turning);
        Supplier<DisplayTarget> panel = platform.register(CreateBuiltInRegistries.DISPLAY_TARGET, "led_panel",
            PanelDisplayTarget::new);
        DisplayTarget.BY_BLOCK.registerProvider(block -> block instanceof PanelBlock ? panel.get() : null);
    }

    /**
     * Whether a strip of either kind is attached toward a side: where it lies against that face; and nothing to say of
     * other blocks.
     */
    private static BlockMovementChecks.CheckResult attached(BlockState state, Direction direction) {
        return state.getBlock() instanceof StripBlock strip
            ? BlockMovementChecks.CheckResult.of(strip.laid(state).faces().contains(direction))
            : BlockMovementChecks.CheckResult.PASS;
    }

    /**
     * How a contraption turns a block of Glowline's as it sets it down: a strip's path and a panel's face each turned
     * as the contraption turned the block; nothing to say of other blocks.
     */
    @Nullable
    private static MovedBlockTransformerRegistries.BlockTransformer turning(Block block) {
        if (block instanceof StripBlock strip) {
            return (state, transform) -> strip.turned(state, sides(transform));
        }
        return block instanceof PanelBlock ? (state, transform) -> PanelFace.turned(state, sides(transform)) : null;
    }

    /** Where a contraption's move takes each side of a block: mirrored first, then turned round its axis. */
    private static UnaryOperator<Direction> sides(StructureTransform transform) {
        return side -> transform.rotateFacing(transform.mirrorFacing(side));
    }
}

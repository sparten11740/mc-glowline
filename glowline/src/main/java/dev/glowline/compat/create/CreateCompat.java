package dev.glowline.compat.create;

import com.simibubi.create.api.behaviour.display.DisplayTarget;
import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.registry.CreateBuiltInRegistries;
import dev.glowline.Platform;
import dev.glowline.controller.PanelBlock;
import dev.glowline.strip.StripBlock;
import dev.glowline.strip.StripStates;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Glowline with Create (6.0 and on): a strip is attached to each face it lies on, so a contraption that moves the block
 * under it carries the strip along with it, as it does a torch on a wall, rather than leaving it behind to drop. Its
 * colour goes along in its block entity, as every block entity's data does on a contraption. That a strip is placed
 * after what holds it, where a contraption sets its blocks down again, comes from the {@code #create:brittle} tag the
 * generator writes, with no code. An LED Panel is a Display Link's target ({@link PanelDisplayTarget}).
 */
public final class CreateCompat implements Consumer<Platform> {
    @Override
    public void accept(Platform platform) {
        BlockMovementChecks.registerAttachedCheck((state, level, pos, direction) -> attached(state, direction));
        Supplier<DisplayTarget> panel = platform.register(CreateBuiltInRegistries.DISPLAY_TARGET, "led_panel",
            PanelDisplayTarget::new);
        DisplayTarget.BY_BLOCK.registerProvider(block -> block instanceof PanelBlock ? panel.get() : null);
    }

    /** Whether a strip is attached toward a side: where it lies on that face; and nothing to say of other blocks. */
    private static BlockMovementChecks.CheckResult attached(BlockState state, Direction direction) {
        return state.getBlock() instanceof StripBlock
            ? BlockMovementChecks.CheckResult.of(StripStates.path(state).faces().contains(direction))
            : BlockMovementChecks.CheckResult.PASS;
    }
}

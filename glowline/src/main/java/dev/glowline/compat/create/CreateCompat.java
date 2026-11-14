package dev.glowline.compat.create;

import com.simibubi.create.api.contraption.BlockMovementChecks;
import dev.glowline.strip.StripBlock;
import dev.glowline.strip.StripStates;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Glowline with Create (6.0 and on): a strip is attached to each face it lies on, so a contraption that moves the block
 * under it carries the strip along with it, as it does a torch on a wall, rather than leaving it behind to drop. Its
 * colour goes along in its block entity, as every block entity's data does on a contraption. That a strip is placed
 * after what holds it, where a contraption sets its blocks down again, comes from the {@code #create:brittle} tag the
 * generator writes, with no code.
 */
public final class CreateCompat implements Runnable {
    @Override
    public void run() {
        BlockMovementChecks.registerAttachedCheck((state, level, pos, direction) -> attached(state, direction));
    }

    /** Whether a strip is attached toward a side: where it lies on that face; and nothing to say of other blocks. */
    private static BlockMovementChecks.CheckResult attached(BlockState state, Direction direction) {
        return state.getBlock() instanceof StripBlock
            ? BlockMovementChecks.CheckResult.of(StripStates.path(state).faces().contains(direction))
            : BlockMovementChecks.CheckResult.PASS;
    }
}

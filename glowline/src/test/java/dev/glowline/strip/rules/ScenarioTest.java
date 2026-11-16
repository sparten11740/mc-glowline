package dev.glowline.strip.rules;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.gametest.Scenario;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Plays every scenario through the laying rules alone, in a make-believe world of whole blocks, each holding a strip
 * on any face: what the GameTests then play through the game itself on every node. A lay lays what the rules say a
 * click lays ({@link HandLaying}), where a strip's item places it.
 */
class ScenarioTest {
    /** Half a block: from a block's corner to the middle of a face, as the game moves a click past a corner strip. */
    private static final double FACE_MIDDLE = 0.5;

    @TestFactory
    Stream<DynamicTest> everyScenarioHolds() {
        return Scenario.all().stream().map(scenario -> DynamicTest.dynamicTest(scenario.name(), () -> play(scenario)));
    }

    /** Plays a scenario's steps and checks each of its expectations, saying every one that failed. */
    private static void play(Scenario scenario) {
        MakeBelieveWorld world = new MakeBelieveWorld();
        scenario.steps().forEach(world::take);
        List<String> failed = scenario.expectations().stream()
            .map(expected -> expected.missed(world.strips.get(expected.at()))).filter(Objects::nonNull).toList();
        assertTrue(failed.isEmpty(), scenario.about() + "\n" + String.join("\n", failed));
    }

    /**
     * Whole blocks and strips, as the game would leave them: a strip goes when a face it lies on is no longer held, and
     * the strips round one that goes look again at the corners they fill.
     */
    private static final class MakeBelieveWorld implements StripWorld, Scenario.StepPlayer {
        /** The blocks it knows besides air, each whole and holding a strip on every face. */
        private static final Set<String> WHOLE_BLOCKS = Set.of("minecraft:stone");
        private final Set<BlockPos> blocks = new HashSet<>();
        private final Map<BlockPos, Laid> strips = new HashMap<>();

        @Nullable
        @Override
        public Laid laidAt(BlockPos pos) {
            return strips.get(pos);
        }

        @Override
        public boolean holds(BlockPos pos, Direction face) {
            return blocks.contains(pos.relative(face));
        }

        void take(Scenario.Step step) {
            step.playOn(this);
            settle();
        }

        @Override
        public void fill(Scenario.Fill fill) {
            BlockPos.betweenClosed(fill.from(), fill.to()).forEach(at -> set(at.immutable(), fill.block()));
        }

        @Override
        public void breakBlock(Scenario.Break broken) {
            blocks.remove(broken.at());
            removeStrip(broken.at());
        }

        @Override
        public void shear(Scenario.Shear shear) {
            strips.putAll(StripShears.shear(this, shear.at(), shear.hit()[0], shear.hit()[1], shear.hit()[2]));
        }

        /** Sets a block: air, or a whole block it knows; a block it cannot judge fails the scenario. */
        private void set(BlockPos at, String block) {
            removeStrip(at);
            if (block.equals("minecraft:air")) {
                blocks.remove(at);
            } else if (WHOLE_BLOCKS.contains(block)) {
                blocks.add(at);
            } else {
                throw new IllegalArgumentException("the make-believe world cannot judge " + block
                    + " as the game does");
            }
        }

        @Override
        public void lay(Scenario.Lay lay) {
            HandLaying.Click click = clickOf(lay);
            if (click == null || blocks.contains(click.pos()) || strips.containsKey(click.pos())) {
                return;
            }
            Map<BlockPos, ? extends Laid> changed = HandLaying.lay(this, click);
            if (changed != null) {
                strips.putAll(changed);
            }
        }

        /**
         * The click a lay makes, as a strip's item places it: past the free end of a corner strip it lands on, not
         * sneaking, at the middle of the far face of the block there, as the game moves a click; else beside the whole
         * block clicked; nothing where it lands on neither.
         */
        @Nullable
        private HandLaying.Click clickOf(Scenario.Lay lay) {
            double[] hit = lay.hit();
            CornerPath.End free = lay.sneak() ? null : CornerLaying.freeEndNear(this, lay.click(), hit[0], hit[1],
                hit[2]);
            if (free == null) {
                return blocks.contains(lay.click()) ? lay.asClick() : null;
            }
            Direction toward = free.toward();
            return new HandLaying.Click(lay.click().relative(toward), toward.getOpposite(),
                FACE_MIDDLE + toward.getStepX() * FACE_MIDDLE, FACE_MIDDLE + toward.getStepY() * FACE_MIDDLE,
                FACE_MIDDLE + toward.getStepZ() * FACE_MIDDLE, lay.facing(), lay.pitch(), false);
        }

        /** Takes away the strip in a block, if one lies there, and has those round it look again at their corners. */
        private void removeStrip(BlockPos at) {
            if (strips.remove(at) != null) {
                strips.putAll(StripLaying.cornersAround(this, at));
            }
        }

        /** Takes away every strip no longer held, as often as one going leaves another unheld. */
        private void settle() {
            List<BlockPos> unheld = unheld();
            while (!unheld.isEmpty()) {
                unheld.forEach(this::removeStrip);
                unheld = unheld();
            }
        }

        private List<BlockPos> unheld() {
            return strips.entrySet().stream()
                .filter(strip -> !strip.getValue().survives(this, strip.getKey()))
                .map(Map.Entry::getKey).toList();
        }
    }
}

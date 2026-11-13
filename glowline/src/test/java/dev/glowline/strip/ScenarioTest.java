package dev.glowline.strip;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.glowline.gametest.Scenario;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Plays every scenario through the laying rules alone, in a make-believe world of whole blocks, each holding a strip
 * on any face: what the GameTests then play through the game itself on every node.
 */
class ScenarioTest {
    @TestFactory
    Stream<DynamicTest> everyScenarioHolds() {
        return Scenario.all().stream().map(scenario -> DynamicTest.dynamicTest(scenario.name(), () -> play(scenario)));
    }

    /** Plays a scenario's steps and checks each of its expectations, saying every one that failed. */
    private static void play(Scenario scenario) {
        MakeBelieveWorld world = new MakeBelieveWorld();
        scenario.steps().forEach(world::take);
        List<String> failed = new ArrayList<>();
        for (Scenario.Expectation expected : scenario.expectations()) {
            Strip strip = world.strips.get(expected.at());
            if (!meets(strip, expected)) {
                String found = strip == null ? "no strip" : strip.path() + ", corners at " + strip.wraps();
                failed.add(expected + ", but " + found);
            }
        }
        assertTrue(failed.isEmpty(), scenario.about() + "\n" + String.join("\n", failed));
    }

    /** Whether a strip, or none, is what an expectation asks for. */
    private static boolean meets(@Nullable Strip strip, Scenario.Expectation expected) {
        if (strip == null || expected.path() == null) {
            return strip == null && expected.path() == null;
        }
        boolean wraps = expected.wraps() == null || Set.copyOf(expected.wraps()).equals(Set.copyOf(strip.wraps()));
        return strip.path().equals(expected.path()) && wraps;
    }

    /**
     * Whole blocks and strips, as the game would leave them: a strip goes when a face it lies on is no longer held, and
     * the strips round one that goes look again at the corners they fill.
     */
    private static final class MakeBelieveWorld implements StripWorld {
        private final Set<BlockPos> blocks = new HashSet<>();
        private final Map<BlockPos, Strip> strips = new HashMap<>();

        @Nullable
        @Override
        public StripPath stripAt(BlockPos pos) {
            Strip strip = strips.get(pos);
            return strip == null ? null : strip.path();
        }

        @Override
        public boolean holds(BlockPos pos, Direction face) {
            return blocks.contains(pos.relative(face));
        }

        void take(Scenario.Step step) {
            if (step instanceof Scenario.Fill fill) {
                BlockPos.betweenClosed(fill.from(), fill.to()).forEach(at -> set(at.immutable(), fill.block()));
            } else if (step instanceof Scenario.Break broken) {
                blocks.remove(broken.at());
                removeStrip(broken.at());
            } else if (step instanceof Scenario.Lay lay) {
                lay(lay);
            }
            settle();
        }

        private void set(BlockPos at, String block) {
            removeStrip(at);
            if (block.equals("minecraft:air")) {
                blocks.remove(at);
            } else {
                blocks.add(at);
            }
        }

        private void lay(Scenario.Lay lay) {
            BlockPos at = lay.strip();
            if (blocks.contains(at) || strips.containsKey(at) || !blocks.contains(lay.click())) {
                return;
            }
            Map<BlockPos, Strip> changed =
                StripLaying.lay(this, at, lay.against(), lay.facing(), lay.pitch(), lay.sneak());
            if (changed != null) {
                strips.putAll(changed);
            }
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
                .filter(strip -> !StripLaying.survives(this, strip.getKey(), strip.getValue().path()))
                .map(Map.Entry::getKey).toList();
        }
    }
}

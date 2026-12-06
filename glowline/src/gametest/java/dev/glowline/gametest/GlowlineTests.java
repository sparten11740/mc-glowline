package dev.glowline.gametest;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import dev.glowline.Glowline;
import dev.glowline.mc.Mc;
import dev.glowline.strip.StripBlock;
import dev.glowline.strip.StripColour;
import dev.glowline.strip.StripColours;
import dev.glowline.strip.Strips;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Glowline's GameTests, the same on every node. Each loader's glue ({@code GlowlineGameTests} in
 * {@code dev.glowline.platform.<loader>}, in this source set too) hands the game one GameTest, {@link #all}, the way
 * its Minecraft version runs GameTests; it plays every test of {@link #TESTS}, and then any of the loader's own its
 * glue hands it, each on a freshly cleared site, and fails saying each that failed. A test added there runs on every
 * node with no glue changed. They run on a headless GameTest server, so they also show that nothing of the client's
 * loads on a dedicated server. This source set never reaches the jar.
 */
public final class GlowlineTests {
    /** The empty site the GameTest stands in, in Glowline's namespace: tools/generate_resources.mjs writes it. */
    public static final String SITE = "empty";
    /**
     * The site's far corner, from its near one, in blocks, from the size tools/resources/gametest.mjs makes it (room
     * for the save fixtures, see {@link SaveFixtures}), which it writes beside it.
     */
    private static final BlockPos SITE_FAR_CORNER = siteFarCorner();
    /** How long the GameTest may run before it fails, in ticks. */
    public static final int MAX_TICKS = 100;
    /** The system property naming the file at which the tests leave word that they played. */
    private static final String PLAYED = "glowline.played";
    /**
     * The most characters of a failure the GameTest says, which the game writes on a book's page by the test, with a
     * little of its own: a page holds 1024, and a longer one fails saving the book instead of the test. Every failure
     * is logged in full.
     */
    private static final int SAID_AT_MOST = 900;
    /** Every test, by name, each played on a cleared site and failing by throwing, as the helper's checks do. */
    private static final Map<String, Consumer<GameTestHelper>> TESTS = tests();

    private GlowlineTests() {
    }

    private static BlockPos siteFarCorner() {
        String file = "/" + Glowline.MOD_ID + "/gametest_site.json";
        try (InputStream site = GlowlineTests.class.getResourceAsStream(file)) {
            if (site == null) {
                throw new IllegalStateException("the GameTests' resources have no " + file);
            }
            JsonArray size = JsonParser.parseReader(new InputStreamReader(site, StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonArray("size");
            return new BlockPos(size.get(0).getAsInt() - 1, size.get(1).getAsInt() - 1, size.get(2).getAsInt() - 1);
        } catch (IOException e) {
            throw new UncheckedIOException("could not read " + file, e);
        }
    }

    private static Map<String, Consumer<GameTestHelper>> tests() {
        Map<String, Consumer<GameTestHelper>> tests = new LinkedHashMap<>();
        tests.put("loads", GlowlineTests::loads);
        tests.put("scenarios", ScenarioGameTest::playAll);
        tests.put("strip_walked_through", StripGameTests::walkedThrough);
        tests.put("strip_refused_where_nothing_holds", StripGameTests::refusedWhereNothingHolds);
        tests.put("strip_goes_with_its_holder", StripGameTests::goesWithItsHolder);
        tests.put("strip_lies_under_water", StripGameTests::liesUnderWater);
        tests.put("strip_keeps_its_colour", StripGameTests::keepsItsColour);
        tests.put("strip_drops_its_colour", StripGameTests::dropsItsColour);
        tests.put("strip_keeps_its_ends_when_turned", StripGameTests::keepsItsEndsWhenTurned);
        tests.put("strip_glows_as_its_state_says", StripGameTests::glowsAsItsStateSays);
        tests.put("strip_indicator_follows_its_holder", StripGameTests::indicatorFollowsItsHolder);
        tests.put("corner_strip_states_counted", CornerGameTests::statesCounted);
        tests.put("corner_strip_laid_by_a_click_near_an_edge", CornerGameTests::laidByAClickNearAnEdge);
        tests.put("corner_strip_lit_by_a_panel", CornerGameTests::litByAPanel);
        tests.put("corner_strip_goes_when_unheld", CornerGameTests::goesWhenUnheld);
        tests.put("corner_strip_broken_alone", CornerGameTests::brokenAlone);
        tests.put("corner_strip_keeps_its_ends_when_turned", CornerGameTests::keepsItsEndsWhenTurned);
        tests.put("junction_states_counted", JunctionGameTests::statesCounted);
        tests.put("junction_made_by_laying_beside_a_run", JunctionGameTests::madeByLayingBesideARun);
        tests.put("junction_a_strip_again_when_its_arm_goes", JunctionGameTests::aStripAgainWhenItsArmGoes);
        tests.put("junction_lit_by_a_panel", JunctionGameTests::litByAPanel);
        tests.put("junction_keeps_its_arms_when_turned", JunctionGameTests::keepsItsArmsWhenTurned);
        tests.put("controller_lights_its_run", ControllerGameTests::lightsItsRun);
        tests.put("controller_first_keeps_its_run", ControllerGameTests::firstKeepsItsRun);
        tests.put("controller_says_when_it_touches_no_run", ControllerGameTests::saysWhenItTouchesNoRun);
        tests.put("controller_taken_strips_stay_taken", ControllerGameTests::takenStripsStayTaken);
        tests.put("controller_lights_a_strip_set_by_a_command", ControllerGameTests::lightsAStripSetByACommand);
        tests.put("strip_dyes_colour_runs", ControllerGameTests::dyesColourRuns);
        tests.put("controller_takes_a_change_asked_from_afar", ControllerGameTests::takesAChangeAskedFromAfar);
        tests.put("controller_pixels_colour_the_run", ControllerGameTests::pixelsColourTheRun);
        tests.put("controller_links_a_run_from_afar", ControllerGameTests::linksARunFromAfar);
        tests.put("controller_link_refused_where_another_lights", ControllerGameTests::linkRefusedWhereAnotherLights);
        tests.put("controller_item_copies_a_panel", ControllerGameTests::itemCopiesAPanel);
        tests.put("controller_wide_panel_shares_its_pages", ControllerGameTests::widePanelSharesItsPages);
        tests.put("controller_wide_panel_finds_a_strip_laid_later", ControllerGameTests::widePanelFindsAStripLaidLater);
        tests.put("controller_wide_panel_goes_whole", ControllerGameTests::widePanelGoesWhole);
        tests.put("controller_panels_hang_on_walls_and_ceilings", ControllerGameTests::panelsHangOnWallsAndCeilings);
        tests.put("controller_panel_turns_round_any_axis", ControllerGameTests::panelTurnsRoundAnyAxis);
        tests.put("controller_panel_drops_itself", ControllerGameTests::panelDropsItself);
        tests.put("controller_panel_lies_under_water", ControllerGameTests::panelLiesUnderWater);
        tests.put("controller_panel_under_water_flows_on", ControllerGameTests::panelUnderWaterFlowsOn);
        tests.put("redstone_switch_follows_the_signal", RedstoneGameTests::switchFollowsTheSignal);
        tests.put("redstone_scenes_pick_by_signal", RedstoneGameTests::scenesPickBySignal);
        tests.put("redstone_comparator_reads_the_gauge", RedstoneGameTests::comparatorReadsTheGauge);
        tests.put("redstone_gauge_reads_a_display_link", RedstoneGameTests::gaugeReadsADisplayLink);
        tests.put("alarm_sees_monsters", RedstoneGameTests::alarmSeesMonsters);
        tests.put("reel_lays_and_picks_up", ReelGameTests::laysAndPicksUp);
        tests.put("reel_marks_every_eighth_strip", ReelGameTests::marksEveryEighthStrip);
        tests.put("reel_wears_no_tool", ReelGameTests::wearsNoTool);
        tests.put("reel_lays_the_way_walked", ReelGameTests::laysTheWayWalked);
        tests.put("reel_lays_floor_strips_past_a_corner_run", ReelGameTests::laysFloorStripsPastACornerRun);
        tests.put("power_dark_without_energy", PowerGameTests.withPower(PowerGameTests::darkWithoutEnergy));
        tests.put("power_lights_again_given_energy", PowerGameTests.withPower(PowerGameTests::lightsAgainGivenEnergy));
        tests.put("power_dark_run_waits_for_energy", PowerGameTests.withPower(PowerGameTests::darkRunWaitsForEnergy));
        tests.put("power_off_changes_nothing", PowerGameTests.withoutPower(PowerGameTests::offChangesNothing));
        tests.put("save_fixture_recorded", SaveFixtures::record);
        tests.put("saved_strips_load", SaveFixtures::loadAll);
        return tests;
    }

    /**
     * Plays every test, leaving word for the build that they played, and fails saying each that failed and why; else
     * succeeds. The loader's glue hands it the loader's own make-believe server players, which a test playing as a
     * player on the server takes one of (see {@link GameTestKit#serverPlayer}).
     */
    public static void all(GameTestHelper helper, Function<ServerLevel, ServerPlayer> serverPlayers) {
        all(helper, serverPlayers, Map.of());
    }

    /**
     * Plays every test and then the loader's own, by name, as each loader's glue hands them (its energy API's, say),
     * as {@link #all(GameTestHelper, Function)} plays every test.
     */
    public static void all(GameTestHelper helper, Function<ServerLevel, ServerPlayer> serverPlayers,
        Map<String, Consumer<GameTestHelper>> loaderTests) {
        GameTestKit.serverPlayers = serverPlayers;
        List<String> failed = new ArrayList<>();
        TESTS.forEach((name, test) -> play(helper, name, test, failed));
        loaderTests.forEach((name, test) -> play(helper, name, test, failed));
        clearSite(helper);
        markPlayed(TESTS.size() + loaderTests.size());
        if (failed.isEmpty()) {
            helper.succeed();
            return;
        }
        failed.forEach(failure -> Glowline.LOG.error("GameTest failed: {}", failure));
        String said = String.join("\n", failed);
        GameTestKit.fail(helper, said.length() > SAID_AT_MOST ? said.substring(0, SAID_AT_MOST) + "..." : said);
    }

    /**
     * Leaves word for the build that so many tests played, at the file it names, as a run whose game never started or
     * stopped as its mods loaded leaves none.
     */
    private static void markPlayed(int tests) {
        String marker = System.getProperty(PLAYED);
        if (marker == null) {
            throw new IllegalStateException("the build sets no " + PLAYED + " for the GameTests");
        }
        try {
            Path file = Path.of(marker);
            Files.createDirectories(file.getParent());
            Files.writeString(file, Integer.toString(tests));
        } catch (IOException e) {
            throw new UncheckedIOException("could not leave word at " + marker, e);
        }
    }

    private static void play(GameTestHelper helper, String name, Consumer<GameTestHelper> test, List<String> failed) {
        clearSite(helper);
        try {
            test.accept(helper);
        } catch (RuntimeException e) {
            failed.add(name + ": " + (e.getMessage() != null ? e.getMessage() : e));
        }
    }

    /**
     * Clears the site: its strips first, so none drops as what holds it goes, then every other block, then the items
     * lying on it, such as strips a test before dropped.
     */
    static void clearSite(GameTestHelper helper) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.betweenClosed(BlockPos.ZERO, SITE_FAR_CORNER).forEach(at -> clearStrip(helper, at.immutable()));
        BlockPos.betweenClosed(BlockPos.ZERO, SITE_FAR_CORNER).forEach(at -> helper.setBlock(at.immutable(), air));
        AABB site = new AABB(Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO)),
            Vec3.atLowerCornerOf(helper.absolutePos(SITE_FAR_CORNER.offset(1, 1, 1))));
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, site).forEach(Entity::discard);
    }

    private static void clearStrip(GameTestHelper helper, BlockPos at) {
        if (helper.getBlockState(at).getBlock() instanceof StripBlock) {
            helper.setBlock(at, Blocks.AIR.defaultBlockState());
        }
    }

    /**
     * Glowline loads on a server and its GameTests run there: its strip block, its corner strip block and its junction
     * block are registered under their ids, and so is an item for every colour, under the name its table gives it.
     */
    private static void loads(GameTestHelper helper) {
        if (Mc.block(Glowline.MOD_ID + ":led_strip") != Strips.block()) {
            throw new IllegalStateException("glowline:led_strip names no strip block");
        }
        if (Mc.block(Glowline.MOD_ID + ":corner_led_strip") != Strips.cornerBlock()) {
            throw new IllegalStateException("glowline:corner_led_strip names no corner strip block");
        }
        if (Mc.block(Glowline.MOD_ID + ":led_strip_junction") != Strips.junctionBlock()) {
            throw new IllegalStateException("glowline:led_strip_junction names no junction block");
        }
        List<String> unnamed = StripColours.ALL.stream()
            .filter(colour -> !BuiltInRegistries.ITEM.getKey(Strips.item(colour)).toString()
                .equals(Glowline.MOD_ID + ":" + colour.item()))
            .map(StripColour::item).toList();
        if (!unnamed.isEmpty()) {
            throw new IllegalStateException("strip items not registered under their names: " + unnamed);
        }
    }
}

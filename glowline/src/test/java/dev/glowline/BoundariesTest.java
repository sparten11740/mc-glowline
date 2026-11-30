package dev.glowline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The boundaries the code keeps: each feature's rules know no level, loader or version tree; loaders are reached only
 * from their own halves; nothing shared or server-side loads a client class; an integration is entered only by name,
 * so its mod stays optional; and Glowline sends no packet of its own. Each test names every file and import that
 * crosses its boundary, and each boundary is seen catching a crossing planted on purpose.
 */
class BoundariesTest {
    /** What a feature's rules may not import: the level, the server, the client, a version tree's names or a loader. */
    private static final Pattern LEVEL_LOADER_OR_VERSION =
        Pattern.compile("import (static )?(net\\.minecraft\\.(world|server|client)|dev\\.glowline\\.(mc|platform))\\.");
    private static final Pattern LOADER =
        Pattern.compile("import (static )?(net\\.neoforged|net\\.minecraftforge|net\\.fabricmc)\\.");
    private static final Pattern CLIENT = Pattern.compile("import (static )?net\\.minecraft\\.client\\.");
    /** An integration's class, its mod's folder under compat in the second group. */
    private static final Pattern INTEGRATION =
        Pattern.compile("import (static )?dev\\.glowline\\.compat\\.([a-z0-9]+)\\.");
    /** The game's and the loaders' ways of sending a packet of a mod's own. */
    private static final Pattern PACKET = Pattern.compile("import (static )?[\\w.]+\\.(CustomPacketPayload"
        + "|PayloadRegistrar|PayloadTypeRegistry|RegisterPayloadHandlersEvent|ServerPlayNetworking|ClientPlayNetworking"
        + "|PacketDistributor|SimpleChannel|NetworkRegistry|ChannelBuilder)\\b");
    /**
     * The integrations with a mod made for one loader alone, which name that loader's API as the mod does, by their
     * folders under compat: Team Reborn Energy, built on Fabric API's transactions.
     */
    private static final Set<String> ONE_LOADER_INTEGRATIONS = Set.of("rebornenergy");

    /** The rules are the same on every version and unit-tested without a game, so they touch only their own world. */
    private static final Boundary RULES = new Boundary("A feature's rules import the level, a loader or a version tree",
        LEVEL_LOADER_OR_VERSION, (file, imported) -> inFolder(file, "rules"));
    /**
     * Shared code compiles on every loader's nodes, each knowing only its own loader and that loader's platform; an
     * integration with a mod made for one loader alone, which only that loader's nodes compile, names its API too.
     */
    private static final Boundary LOADERS = new Boundary("A loader is imported outside platform", LOADER,
        (file, imported) -> !inFolder(file, "platform") && !inOneLoaderIntegration(file));
    /** A dedicated server has no client classes, so loading one from shared or server code crashes it. */
    private static final Boundary CLIENT_CLASSES = new Boundary("A client class is imported outside a client folder",
        CLIENT, (file, imported) -> !inFolder(file, "client"));
    /**
     * An integration's mod may be missing, so compat/Compat enters it by its class's name once its mod is loaded, or
     * the mod finds it; imported from anywhere else, it would load the missing mod's classes and crash the game.
     */
    private static final Boundary INTEGRATIONS = new Boundary("An integration is imported from outside its own folder",
        INTEGRATION, (file, imported) -> !inFolder(file, imported.group(2)));
    /**
     * The world learns of changes through block entities' update packets and nothing else (docs/plan.md 2.3), so a
     * client of any build joins any server's, and Glowline needs no protocol version.
     */
    private static final Boundary PACKETS = new Boundary("A packet of Glowline's own is sent", PACKET,
        (file, imported) -> true);

    /** A boundary: its crossing's name, the imports that may cross it, and whether one does from a file under src. */
    private record Boundary(String crossing, Pattern imports, BiPredicate<Path, Matcher> crosses) {
        /** Every import in these sources, by their paths under src, that crosses this boundary, with its file. */
        List<String> crossings(Map<Path, List<String>> sources) {
            List<String> found = new ArrayList<>();
            sources.forEach((file, lines) -> found.addAll(crossingsIn(file, lines)));
            return found;
        }

        /** Every import in one file that crosses this boundary. */
        private List<String> crossingsIn(Path file, List<String> lines) {
            List<String> found = new ArrayList<>();
            for (String line : lines) {
                Matcher imported = imports.matcher(line.strip());
                if (imported.lookingAt() && crosses.test(file, imported)) {
                    found.add(file + ": " + line.strip());
                }
            }
            return found;
        }
    }

    @Test
    void rulesKnowNoLevelLoaderOrVersionTree() throws IOException {
        assertNoneCross(RULES, Sources.codeTrees());
    }

    @Test
    void onlyPlatformImportsALoader() throws IOException {
        assertNoneCross(LOADERS, Sources.trees());
    }

    @Test
    void nothingSharedLoadsAClientClass() throws IOException {
        assertNoneCross(CLIENT_CLASSES, Sources.trees());
    }

    @Test
    void integrationsAreEnteredByName() throws IOException {
        assertNoneCross(INTEGRATIONS, Sources.trees());
    }

    @Test
    void noPacketsOfItsOwn() throws IOException {
        assertNoneCross(PACKETS, Sources.trees());
    }

    /** The level imported into a rule is caught; into the block beside the rules, it is not. */
    @Test
    void aRuleImportingTheLevelIsCaught() {
        String level = "import net.minecraft.world.level.Level;";
        assertCaught(RULES, level, "main/java/dev/glowline/strip/rules/Laid.java");
        assertLetBy(RULES, level, "main/java/dev/glowline/strip/StripShapes.java");
    }

    /** A loader imported into shared code or another integration is caught; into its platform half or Reborn's, not. */
    @Test
    void aLoaderImportedOutsidePlatformIsCaught() {
        String neoForge = "import net.neoforged.neoforge.common.NeoForge;";
        String transactions = "import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;";
        assertCaught(LOADERS, neoForge, "main/java/dev/glowline/strip/Strips.java");
        assertCaught(LOADERS, transactions, "main/java/dev/glowline/compat/create/CreateCompat.java");
        assertLetBy(LOADERS, neoForge, "main/java/dev/glowline/platform/neoforge/NeoForgeEntrypoint.java");
        assertLetBy(LOADERS, transactions, "main/java/dev/glowline/compat/rebornenergy/RebornEnergy.java");
    }

    /** The client imported into a block entity is caught; into a client folder, it is not. */
    @Test
    void aClientClassImportedIntoSharedCodeIsCaught() {
        String minecraft = "import net.minecraft.client.Minecraft;";
        assertCaught(CLIENT_CLASSES, minecraft, "main/java/dev/glowline/controller/PanelBlockEntity.java");
        assertLetBy(CLIENT_CLASSES, minecraft, "main/java/dev/glowline/controller/client/RunLights.java");
    }

    /** Luminel's sink imported into the controller is caught; within its own folder, and compat/Compat, are not. */
    @Test
    void anIntegrationImportedFromOutsideIsCaught() {
        String sink = "import dev.glowline.compat.luminel.client.LuminelSink;";
        assertCaught(INTEGRATIONS, sink, "main/java/dev/glowline/controller/client/GlowLights.java");
        assertCaught(INTEGRATIONS, sink, "main/java/dev/glowline/compat/jade/client/LightsTooltip.java");
        assertLetBy(INTEGRATIONS, sink, "test/java/dev/glowline/compat/luminel/client/LuminelSinkTest.java");
        assertLetBy(INTEGRATIONS, "import dev.glowline.compat.Compat;", "main/java/dev/glowline/Glowline.java");
    }

    /** A payload registered on either loader is caught; the block entity update packet is not. */
    @Test
    void aPacketOfItsOwnIsCaught() {
        String platform = "main/java/dev/glowline/platform/neoforge/NeoForgeEntrypoint.java";
        assertCaught(PACKETS, "import net.neoforged.neoforge.network.registration.PayloadRegistrar;", platform);
        assertCaught(PACKETS, "import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;",
            "main/java/dev/glowline/platform/fabric/FabricEntrypoint.java");
        assertLetBy(PACKETS, "import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;",
            "main/java/dev/glowline/controller/PanelBlockEntity.java");
    }

    /** Fails naming every import in the Java files of these trees that crosses the boundary. */
    private static void assertNoneCross(Boundary boundary, List<Path> trees) throws IOException {
        List<String> found = boundary.crossings(Sources.javaSources(trees));
        assertTrue(found.isEmpty(), boundary.crossing() + ":\n" + String.join("\n", found));
    }

    /** Fails unless the boundary catches the import in a file at this path under src. */
    private static void assertCaught(Boundary boundary, String line, String file) {
        List<String> found = boundary.crossings(Map.of(Path.of(file), List.of(line)));
        assertEquals(1, found.size(), "missed: " + line + " in " + file);
    }

    /** Fails where the boundary catches the import in a file at this path under src. */
    private static void assertLetBy(Boundary boundary, String line, String file) {
        assertEquals(List.of(), boundary.crossings(Map.of(Path.of(file), List.of(line))), "caught: " + line);
    }

    /** Whether a file is in an integration with a mod made for one loader alone. */
    private static boolean inOneLoaderIntegration(Path file) {
        return ONE_LOADER_INTEGRATIONS.stream().anyMatch(mod -> inFolder(file, mod));
    }

    /** Whether a file lies in a folder of that name, anywhere along its path. */
    private static boolean inFolder(Path file, String folder) {
        for (Path name : file.getParent()) {
            if (name.toString().equals(folder)) {
                return true;
            }
        }
        return false;
    }
}

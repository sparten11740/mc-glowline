package dev.glowline;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The layers the code keeps (AGENTS.md): each feature's rules know no level, loader or version tree; loaders are
 * reached only from their own halves; and nothing shared or server-side loads a client class. Each test names every
 * file and import that crosses its layer.
 */
class BoundariesTest {
    /** What a feature's rules may not import: the level, the server, the client, a version tree's names or a loader. */
    private static final Pattern LEVEL_LOADER_OR_VERSION =
        Pattern.compile("import (static )?(net\\.minecraft\\.(world|server|client)|dev\\.glowline\\.(mc|platform))\\.");
    private static final Pattern LOADER =
        Pattern.compile("import (static )?(net\\.neoforged|net\\.minecraftforge|net\\.fabricmc)\\.");
    private static final Pattern CLIENT = Pattern.compile("import (static )?net\\.minecraft\\.client\\.");
    /**
     * The integrations with a mod made for one loader alone, which name that loader's API as the mod does, by their
     * folders under compat: Team Reborn Energy, built on Fabric API's transactions.
     */
    private static final Set<String> ONE_LOADER_INTEGRATIONS = Set.of("rebornenergy");

    /** The rules are the same on every version and unit-tested without a game, so they touch only their own world. */
    @Test
    void rulesKnowNoLevelLoaderOrVersionTree() throws IOException {
        assertImportsNone("A feature's rules import the level, a loader or a version tree", Sources.codeTrees(),
            file -> inFolder(file, "rules"), LEVEL_LOADER_OR_VERSION);
    }

    /**
     * Shared code compiles on every loader's nodes, each knowing only its own loader and that loader's platform; an
     * integration with a mod made for one loader alone, which only that loader's nodes compile, names its API too.
     */
    @Test
    void onlyPlatformImportsALoader() throws IOException {
        assertImportsNone("A loader is imported outside platform", Sources.trees(),
            file -> !inFolder(file, "platform") && !inOneLoaderIntegration(file), LOADER);
    }

    /** Whether a file is in an integration with a mod made for one loader alone. */
    private static boolean inOneLoaderIntegration(Path file) {
        return ONE_LOADER_INTEGRATIONS.stream().anyMatch(mod -> inFolder(file, mod));
    }

    /** A dedicated server has no client classes, so loading one from shared or server code crashes it. */
    @Test
    void nothingSharedLoadsAClientClass() throws IOException {
        assertImportsNone("A client class is imported outside a client folder", Sources.trees(),
            file -> !inFolder(file, "client"), CLIENT);
    }

    /** Fails naming every import of the pattern in the Java files of these trees that the files picked take in. */
    private static void assertImportsNone(String crossing, List<Path> trees, Predicate<Path> picked, Pattern imports)
        throws IOException {
        Path src = Sources.project().resolve("src");
        List<String> found = new ArrayList<>();
        for (Path file : Sources.javaFiles(trees)) {
            Path path = src.relativize(file);
            if (picked.test(path)) {
                Files.readAllLines(file).stream().map(String::strip).filter(line -> imports.matcher(line).lookingAt())
                    .forEach(line -> found.add(path + ": " + line));
            }
        }
        assertTrue(found.isEmpty(), crossing + ":\n" + String.join("\n", found));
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

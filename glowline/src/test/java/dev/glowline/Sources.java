package dev.glowline;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The sources as checked in, for the tests about the code itself. A node's tests run from that node's own directory,
 * far below the sources, so the test task names where they are.
 */
final class Sources {
    private Sources() {
    }

    /** The glowline directory: stonecutter.gradle.kts, each node's versions and the source trees under src. */
    static Path project() {
        return Path.of(System.getProperty("glowline.project"));
    }

    /** Every tree under src: main, the version trees, the unit tests, the GameTests and what the generator writes. */
    static List<Path> trees() throws IOException {
        try (Stream<Path> trees = Files.list(project().resolve("src"))) {
            return trees.filter(Files::isDirectory).sorted().toList();
        }
    }

    /** The trees whose code goes into the jars: all but the unit tests and the GameTests. */
    static List<Path> codeTrees() throws IOException {
        return trees().stream().filter(tree -> !tree.endsWith("test") && !tree.endsWith("gametest")).toList();
    }

    /** The lines of the Java files of these trees, by each file's path under src, in order. */
    static Map<Path, List<String>> javaSources(List<Path> trees) throws IOException {
        Path src = project().resolve("src");
        Map<Path, List<String>> sources = new LinkedHashMap<>();
        for (Path file : javaFiles(trees)) {
            sources.put(src.relativize(file), Files.readAllLines(file));
        }
        return sources;
    }

    /** The Java files of these trees. */
    static List<Path> javaFiles(List<Path> trees) throws IOException {
        List<Path> found = new ArrayList<>();
        for (Path tree : trees) {
            try (Stream<Path> files = Files.walk(tree)) {
                files.filter(path -> path.toString().endsWith(".java")).sorted().forEach(found::add);
            }
        }
        return found;
    }
}

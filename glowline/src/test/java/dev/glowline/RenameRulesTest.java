package dev.glowline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * The rename rules in stonecutter.gradle.kts are plain text, which nothing else checks until a node fails to compile.
 * Blockpilot's test, kept to the one form of rule Glowline writes: renames upward from the checked-in node.
 */
class RenameRulesTest {
    /** A Kotlin string, its text in the group. */
    private static final String TEXT = "\"((?:[^\"\\\\]|\\\\.)*)\"";
    private static final Pattern RULE =
        Pattern.compile("rename\\(\\s*" + TEXT + ",\\s*" + TEXT + ",\\s*" + TEXT + "\\s*\\)");
    /** Every rule's call, read by the pattern above or not. */
    private static final Pattern CALL = Pattern.compile("^\\s*rename\\(", Pattern.MULTILINE);
    private static final Pattern ACTIVE_NODE = Pattern.compile("^stonecutter active \"([^\"]+)\"", Pattern.MULTILINE);
    private static final Pattern CHECKED_IN_NODE = Pattern.compile("vcsVersion = \"([^\"]+)\"");
    private static final Pattern VERSION = Pattern.compile("\\d+(\\.\\d+)+");

    /** A rule: from the release named on, the old text is swapped for the new. */
    private record Rule(String since, String from, String to) {
        @Override
        public String toString() {
            return "rename(\"" + since + "\", \"" + from + "\", \"" + to + "\")";
        }
    }

    /** Switching the active node rewrites src/main, and these tests say what holds of it as checked in. */
    @BeforeEach
    void sourcesAreAsCheckedIn() throws IOException {
        assumeTrue(found(ACTIVE_NODE, Sources.project().resolve("stonecutter.gradle.kts")).equals(checkedInNode()));
    }

    /** The node the sources are checked in for, as settings.gradle.kts names it: 1.21.1-neoforge. */
    private static String checkedInNode() throws IOException {
        return found(CHECKED_IN_NODE, Sources.project().getParent().resolve("settings.gradle.kts"));
    }

    /** The first group of the pattern's first match in the file, which must have one. */
    private static String found(Pattern pattern, Path file) throws IOException {
        Matcher match = pattern.matcher(Files.readString(file));
        assertTrue(match.find(), pattern + " in " + file);
        return match.group(1);
    }

    /** Every rule in stonecutter.gradle.kts, in its order there. */
    private static List<Rule> rules() throws IOException {
        String script = Files.readString(Sources.project().resolve("stonecutter.gradle.kts"));
        List<Rule> rules = new ArrayList<>();
        Matcher rule = RULE.matcher(script);
        while (rule.find()) {
            rules.add(new Rule(rule.group(1), unescaped(rule.group(2)), unescaped(rule.group(3))));
        }
        // A rule written in a form the pattern misses would otherwise go unchecked, and the test would still pass.
        assertEquals(CALL.matcher(script).results().count(), rules.size(), "rules this test could not read");
        return rules;
    }

    /** The text a Kotlin string stands for, each escaped character as itself. */
    private static String unescaped(String kotlin) {
        return kotlin.replaceAll("\\\\(.)", "$1");
    }

    /** All the Java of these trees, as one text to look for a rule's old or new text in. */
    private static String sources(List<Path> trees) throws IOException {
        StringBuilder all = new StringBuilder();
        for (Path file : Sources.javaFiles(trees)) {
            all.append(Files.readString(file));
        }
        return all.toString();
    }

    @Test
    void everyRuleHasAUse() throws IOException {
        String all = sources(Sources.trees());
        assertEquals(List.of(), rules().stream().filter(rule -> !all.contains(rule.from())).toList(),
            "rules whose old text is in no source");
    }

    /**
     * The checked-in node and those below it keep the names the sources are written with; what differs below it goes
     * in src/1.20.1 instead (docs/plan.md 2.2).
     */
    @Test
    void everyRuleRenamesForNewerVersionsThanTheCheckedInNode() throws IOException {
        String node = checkedInNode();
        String checkedIn = node.substring(0, node.indexOf('-'));
        assertEquals(List.of(), rules().stream().filter(rule -> !newer(rule.since(), checkedIn)).toList(),
            "rules for the checked-in node " + node + " or older");
    }

    /** Switching the active node runs the rules backwards over the code it writes back, which would rename that too. */
    @Test
    void noRulesNewTextIsInCodeTheVersionsShare() throws IOException {
        String shared = sources(treesTheVersionsShare());
        assertEquals(List.of(), rules().stream().filter(rule -> shared.contains(rule.to())).toList(),
            "rules whose new text is in code the versions share");
    }

    /** The trees every node compiles, whose text is the checked-in node's, and that node's own version tree. */
    private static List<Path> treesTheVersionsShare() throws IOException {
        Properties versions = new Properties();
        try (Reader file = Files.newBufferedReader(
            Sources.project().resolve("versions").resolve(checkedInNode()).resolve("gradle.properties"))) {
            versions.load(file);
        }
        String checkedInTree = versions.getProperty("version_sources");
        return Sources.trees().stream().filter(tree -> !isVersionTree(tree) || tree.endsWith(checkedInTree)).toList();
    }

    /** Whether a tree under src is a version tree, named after the first Minecraft version it serves, as 1.21.11. */
    private static boolean isVersionTree(Path tree) {
        return VERSION.matcher(tree.getFileName().toString()).matches();
    }

    /** Whether a Minecraft version comes after another, number by number: 1.21.11 after 1.21.1, 26.1 after both. */
    private static boolean newer(String version, String than) {
        String[] numbers = version.split("\\.");
        String[] others = than.split("\\.");
        for (int place = 0; place < Math.max(numbers.length, others.length); place++) {
            int difference = number(numbers, place) - number(others, place);
            if (difference != 0) {
                return difference > 0;
            }
        }
        return false;
    }

    /** A version's number at a place, nought where it has none, as 26.1 is 26.1.0. */
    private static int number(String[] numbers, int place) {
        return place < numbers.length ? Integer.parseInt(numbers[place]) : 0;
    }
}

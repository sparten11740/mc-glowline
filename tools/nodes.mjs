// The Stonecutter tree as the tools see it: its nodes, each named <minecraft>-<loader> by its folder in
// glowline/versions, with its versions in the gradle.properties there, beside the tree's own (the mod's id, name and
// version) in glowline/gradle.properties; and the strip's frozen path table. Shared by the tools so each reads them the
// one way.
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

/** The repository's root, and the tree's folder in it. */
export const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
export const TREE = join(ROOT, "glowline");

// The line Glowline logs as it loads (Glowline.init), followed by its loader's name, and what each loader is called
// there: the boots and the play tests know the mod loaded by it.
export const LOADED_ON = "Glowline loaded on";
export const LOADER_NAMES = { neoforge: "NeoForge", fabric: "Fabric", forge: "Forge" };

/** Every node, by name, in order: each folder in glowline/versions with its gradle.properties, not a leftover. */
export function nodes() {
  return readdirSync(join(TREE, "versions")).filter((node) => existsSync(join(nodeDir(node), "gradle.properties")))
    .sort();
}

/** A node's folder, where its build, runs and recordings are. */
export function nodeDir(node) {
  return join(TREE, "versions", node);
}

/** The node the sources are checked in for, as stonecutter.gradle.kts names it active. */
export function checkedIn() {
  return readFileSync(join(TREE, "stonecutter.gradle.kts"), "utf8").match(/^stonecutter active "([^"]+)"/m)[1];
}

/** A node's loader: the part of its name after the last dash. */
export function loaderOf(node) {
  return node.slice(node.lastIndexOf("-") + 1);
}

/** A node's gradle.properties, as a map. */
export function nodeProperties(node) {
  return readProperties(join(nodeDir(node), "gradle.properties"));
}

/** Each game version this jar supports, with its matching server dependencies, oldest first. */
export function supportedReleases(properties) {
  const releases = [properties];
  for (const [key, version] of Object.entries(properties)) {
    const match = /^(fabric_api_version|neo_version)\.(\d+\.\d+(?:\.\d+)?)$/.exec(key);
    if (match) {
      releases.push({ ...properties, minecraft_version: match[2], [match[1]]: version });
    }
  }
  return releases.sort((a, b) => a.minecraft_version.localeCompare(b.minecraft_version, "en", { numeric: true }));
}

/** The tree's gradle.properties, as a map: the mod's id, name and version. */
export function treeProperties() {
  return readProperties(join(TREE, "gradle.properties"));
}

/** The jar a node's build leaves in build/libs, for the mod's version now. */
export function jarOf(node) {
  return join(ROOT, "build", "libs", `glowline-${treeProperties().mod_version}+${node}.jar`);
}

/** The undyed strip's id, its block's and its item's alike: every strip lies as this block, whatever its color. */
export const STRIP = `${treeProperties().mod_id}:led_strip`;

/** The corner strip's block's id: a strip's items lay it near an inside edge, and it drops the strip's. */
export const CORNER = `${treeProperties().mod_id}:corner_led_strip`;

/** The junction's block's id: a strip laid by hand against a run's side makes the strip there one (docs/plan.md 3). */
export const JUNCTION = `${treeProperties().mod_id}:led_strip_junction`;

/** The strip's paths by their numbers, each its two ends as strip_paths.json writes them ("down:north down:south"). */
export function stripPaths() {
  return JSON.parse(readFileSync(join(TREE, "src", "test", "resources", "strip_paths.json"), "utf8")).paths;
}

/**
 * The corner strip's paths by their numbers, each its two ends as corner_paths.json writes them
 * ("up-north:west up-north:east").
 */
export function cornerPaths() {
  return JSON.parse(readFileSync(join(TREE, "src", "test", "resources", "corner_paths.json"), "utf8")).paths;
}

/**
 * The junction's shapes by their numbers, each its arms' ends as junction_shapes.json writes them
 * ("down:north down:south down:west").
 */
export function junctionShapes() {
  return JSON.parse(readFileSync(join(TREE, "src", "test", "resources", "junction_shapes.json"), "utf8")).shapes;
}

/**
 * The strip's colors, as the mod reads them (StripColors): each one's name, item, light as six hex digits and its
 * item's English name, the undyed warm white first.
 */
export function stripColors() {
  return JSON.parse(readFileSync(join(TREE, "src", "main", "resources", "glowline", "strip_colors.json"), "utf8"))
    .colors;
}

/** A gradle.properties file as a map, comments left out. */
function readProperties(file) {
  const lines = readFileSync(file, "utf8").split("\n").filter((line) => line.includes("=") && !line.startsWith("#"));
  const pairs = lines.map((line) => [line.slice(0, line.indexOf("=")), line.slice(line.indexOf("=") + 1)]);
  return Object.fromEntries(pairs.map(([key, value]) => [key.trim(), value.trim()]));
}

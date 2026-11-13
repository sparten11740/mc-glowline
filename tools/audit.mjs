#!/usr/bin/env node
// Audits the jars a build made, before anyone plays them (docs/plan.md 10): every node has its jar, and each jar holds
// only what its own loader and game version should load. It carries its loader's metadata and no other's, that
// metadata pins the node's Minecraft versions, and it holds none of the other loaders' classes, no GameTests and
// nothing of Blockpilot's.
//
//   node tools/audit.mjs
//
// Reads build/libs as ./gradlew assemble leaves it. The exit code is 0 when every jar holds up and 1 when one does not.
import { spawnSync } from "node:child_process";
import { existsSync, readdirSync, readFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
const TREE = join(ROOT, "glowline");
const LIBS = join(ROOT, "build", "libs");

// Each loader's metadata file, and how it names the Minecraft versions the jar accepts.
const METADATA = {
  fabric: { file: "fabric.mod.json", pins: (text, range) => JSON.parse(text).depends?.minecraft === range },
  neoforge: { file: "META-INF/neoforge.mods.toml", pins: (text, range) => minecraftRange(text) === range },
  forge: { file: "META-INF/mods.toml", pins: (text, range) => minecraftRange(text) === range },
};

// What no jar may hold: the GameTests, which stay in development, and Blockpilot, which only plays them.
const NEVER = [/^dev\/glowline\/gametest\//, /GlowlineGameTests/, /\/structures?\/empty\.nbt$/, /blockpilot/i];

const failures = [];

/** Records a jar's fault. */
function fault(jar, what) {
  failures.push(`${jar}: ${what}`);
}

/** A gradle.properties file as a map, comments left out. */
function readProperties(file) {
  const lines = readFileSync(file, "utf8").split("\n").filter((line) => line.includes("=") && !line.startsWith("#"));
  const pairs = lines.map((line) => [line.slice(0, line.indexOf("=")), line.slice(line.indexOf("=") + 1)]);
  return Object.fromEntries(pairs.map(([key, value]) => [key.trim(), value.trim()]));
}

/** The versionRange of the minecraft dependency in a mods.toml or neoforge.mods.toml. */
function minecraftRange(toml) {
  const block = toml.split("[[dependencies.").find((part) => /modId\s*=\s*"minecraft"/.test(part)) ?? "";
  return block.match(/versionRange\s*=\s*"([^"]*)"/)?.[1];
}

/** The paths of the entries in a jar. */
function entries(jar) {
  const listing = spawnSync("unzip", ["-Z1", jar], { encoding: "utf8", maxBuffer: 1 << 26 });
  return listing.stdout.split("\n").filter(Boolean);
}

/** One entry of a jar, as text. */
function entryText(jar, path) {
  return spawnSync("unzip", ["-p", jar, path], { encoding: "utf8", maxBuffer: 1 << 26 }).stdout;
}

/** Audits one node's jar against its node's loader and Minecraft versions. */
function audit(node, modVersion) {
  const name = `glowline-${modVersion}+${node}.jar`;
  const jar = join(LIBS, name);
  if (!existsSync(jar)) {
    fault(name, "missing");
    return;
  }
  const loader = node.slice(node.lastIndexOf("-") + 1);
  const range = readProperties(join(TREE, "versions", node, "gradle.properties")).minecraft_version_range;
  const paths = entries(jar);
  const own = METADATA[loader];
  if (!paths.includes(own.file)) {
    fault(name, `no ${own.file}`);
  } else if (!own.pins(entryText(jar, own.file), range)) {
    fault(name, `${own.file} does not pin Minecraft ${range}`);
  }
  const othersMetadata = Object.entries(METADATA).filter(([other]) => other !== loader).map(([, meta]) => meta.file);
  const otherLoaders = Object.keys(METADATA).filter((other) => other !== loader);
  const strays = paths.filter((path) => othersMetadata.includes(path)
    || otherLoaders.some((other) => path.startsWith(`dev/glowline/platform/${other}/`))
    || NEVER.some((pattern) => pattern.test(path)));
  strays.forEach((path) => fault(name, `holds ${path}`));
}

function main() {
  const modVersion = readProperties(join(TREE, "gradle.properties")).mod_version;
  const nodes = readdirSync(join(TREE, "versions")).sort();
  nodes.forEach((node) => audit(node, modVersion));
  const expected = new Set(nodes.map((node) => `glowline-${modVersion}+${node}.jar`));
  const built = existsSync(LIBS) ? readdirSync(LIBS) : [];
  const ofThisVersion = built.filter((name) => name.startsWith(`glowline-${modVersion}+`));
  ofThisVersion.filter((name) => !expected.has(name)).forEach((name) => fault(name, "belongs to no node"));
  console.log(failures.length === 0
    ? `Every jar holds up: ${nodes.length} nodes.`
    : `${failures.length} faults:\n  ${failures.join("\n  ")}`);
  return failures.length === 0 ? 0 : 1;
}

process.exit(main());

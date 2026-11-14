#!/usr/bin/env node
// Audits the jars a build made, before anyone plays them (docs/plan.md 10): every node has its jar, and each jar holds
// only what its own loader and game version should load. It carries its loader's metadata and no other's, that
// metadata pins the node's Minecraft versions, and it holds none of the other loaders' classes, no GameTests, nothing
// of Blockpilot's and none of Luminel's API, which Glowline compiles against and never bundles.
//
//   node tools/audit.mjs
//
// Reads build/libs as ./gradlew assemble leaves it. The exit code is 0 when every jar holds up and 1 when one does not.
import { spawnSync } from "node:child_process";
import { existsSync, readdirSync } from "node:fs";
import { basename, join } from "node:path";
import { jarOf, loaderOf, nodeProperties, nodes, ROOT, treeProperties } from "./nodes.mjs";

const LIBS = join(ROOT, "build", "libs");

// Each loader's metadata file, how it names the Minecraft versions the jar accepts, and the halves of
// dev/glowline/platform its jar must not hold: the other loaders', and forgelike/ outside NeoForge and Forge.
const METADATA = {
  fabric: {
    file: "fabric.mod.json", pins: (text, range) => JSON.parse(text).depends?.minecraft === range,
    foreign: ["neoforge", "forge", "forgelike"],
  },
  neoforge: {
    file: "META-INF/neoforge.mods.toml", pins: (text, range) => minecraftRange(text) === range,
    foreign: ["fabric", "forge"],
  },
  forge: {
    file: "META-INF/mods.toml", pins: (text, range) => minecraftRange(text) === range,
    foreign: ["fabric", "neoforge"],
  },
};
// The most output an unzip may give, in bytes: far more than a jar's listing or any one entry of it.
const UNZIP_OUTPUT = 1 << 26;

// What no jar may hold: the GameTests, which stay in development, Blockpilot, which only plays them, and Luminel's
// classes, which Luminel's own jar brings.
const NEVER = [/^dev\/glowline\/gametest\//, /GlowlineGameTests/, /\/structures?\/empty\.nbt$/, /blockpilot/i,
  /^dev\/luminel\//];

const failures = [];

/** Records a jar's fault. */
function fault(jar, what) {
  failures.push(`${jar}: ${what}`);
}

/** The versionRange of the minecraft dependency in a mods.toml or neoforge.mods.toml. */
function minecraftRange(toml) {
  const block = toml.split("[[dependencies.").find((part) => /modId\s*=\s*"minecraft"/.test(part)) ?? "";
  return block.match(/versionRange\s*=\s*"([^"]*)"/)?.[1];
}

/** The paths of the entries in a jar. */
function entries(jar) {
  const listing = spawnSync("unzip", ["-Z1", jar], { encoding: "utf8", maxBuffer: UNZIP_OUTPUT });
  return listing.stdout.split("\n").filter(Boolean);
}

/** One entry of a jar, as text. */
function entryText(jar, path) {
  return spawnSync("unzip", ["-p", jar, path], { encoding: "utf8", maxBuffer: UNZIP_OUTPUT }).stdout;
}

/** Audits one node's jar against its node's loader and Minecraft versions. */
function audit(node) {
  const jar = jarOf(node);
  const name = basename(jar);
  if (!existsSync(jar)) {
    fault(name, "missing");
    return;
  }
  const loader = loaderOf(node);
  const range = nodeProperties(node).minecraft_version_range;
  const paths = entries(jar);
  const own = METADATA[loader];
  if (!paths.includes(own.file)) {
    fault(name, `no ${own.file}`);
  } else if (!own.pins(entryText(jar, own.file), range)) {
    fault(name, `${own.file} does not pin Minecraft ${range}`);
  }
  const othersMetadata = Object.entries(METADATA).filter(([other]) => other !== loader).map(([, meta]) => meta.file);
  const strays = paths.filter((path) => othersMetadata.includes(path)
    || own.foreign.some((half) => path.startsWith(`dev/glowline/platform/${half}/`))
    || NEVER.some((pattern) => pattern.test(path)));
  strays.forEach((path) => fault(name, `holds ${path}`));
}

function main() {
  const every = nodes();
  every.forEach(audit);
  const expected = new Set(every.map((node) => basename(jarOf(node))));
  const built = existsSync(LIBS) ? readdirSync(LIBS) : [];
  const ofThisVersion = built.filter((name) => name.startsWith(`glowline-${treeProperties().mod_version}+`));
  ofThisVersion.filter((name) => !expected.has(name)).forEach((name) => fault(name, "belongs to no node"));
  console.log(failures.length === 0
    ? `Every jar holds up: ${every.length} nodes.`
    : `${failures.length} faults:\n  ${failures.join("\n  ")}`);
  return failures.length === 0 ? 0 : 1;
}

process.exit(main());

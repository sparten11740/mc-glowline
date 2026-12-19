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
import { jarOf, loaderOf, nodeProperties, nodes, ROOT, supportedReleases, treeProperties } from "./nodes.mjs";

const LIBS = join(ROOT, "build", "libs");

// Each loader's metadata file, how it names the Minecraft versions the jar accepts, and the halves of
// dev/glowline/platform its jar must not hold: the other loaders', and forgelike/ outside NeoForge and Forge.
const METADATA = {
  fabric: {
    file: "fabric.mod.json", pins: (text, range) => JSON.parse(text).depends?.minecraft === range,
    foreign: ["neoforge", "forge", "forgelike"],
  },
  neoforge: {
    file: "META-INF/neoforge.mods.toml", pins: (text, range) => dependencyRange(text, "minecraft") === range,
    foreign: ["fabric", "forge"],
  },
  forge: {
    file: "META-INF/mods.toml", pins: (text, range) => dependencyRange(text, "minecraft") === range,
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

/** Read a loader dependency without matching the jar's own mod declaration. */
function dependencyRange(toml, id) {
  const block = toml.split("[[dependencies.").slice(1).find((part) => part.match(/modId\s*=\s*"([^"]*)"/)?.[1] === id);
  return block?.match(/versionRange\s*=\s*"([^"]*)"/)?.[1];
}

/** A shared jar must admit the oldest tested runtime as well as the version it was built against. */
function auditShared(name, loader, properties, text) {
  const releases = supportedReleases(properties);
  if (releases.length < 2) return;
  const first = releases[0];
  const from = first.minecraft_version;
  const to = releases.at(-1).minecraft_version;
  const fabric = loader === "fabric";
  const range = fabric ? `>=${from} <=${to}` : `[${from},${to}]`;
  if (properties.minecraft_version_range !== range) {
    fault(name, `expected Minecraft ${range} for the advertised versions`);
  }
  const metadata = fabric ? JSON.parse(text) : null;
  const minimum = properties.luminel_min_version;
  if (minimum && (fabric
    ? metadata.suggests?.luminel !== `>=${minimum} <2.0.0-` || !metadata.breaks?.luminel?.includes(`<${minimum}`)
    : dependencyRange(text, "luminel") !== `[${minimum},2-alpha)`)) {
    fault(name, `expected Luminel 1.x from ${minimum} on Minecraft ${from}`);
  }
  const required = fabric ? metadata.depends?.["fabric-api"] : dependencyRange(text, "neoforge");
  const expected = fabric ? `>=${first.fabric_api_version.split("+")[0]}` : `[${first.neo_version},)`;
  if (required !== expected) {
    fault(name, `expected ${fabric ? "Fabric API" : "NeoForge"} ${expected} for Minecraft ${from}, found ${required}`);
  }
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
  const properties = nodeProperties(node);
  const range = properties.minecraft_version_range;
  const paths = entries(jar);
  const own = METADATA[loader];
  if (!paths.includes(own.file)) {
    fault(name, `no ${own.file}`);
  } else {
    const text = entryText(jar, own.file);
    if (!own.pins(text, range)) fault(name, `${own.file} does not pin Minecraft ${range}`);
    auditShared(name, loader, properties, text);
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

#!/usr/bin/env node
// Boots each built jar on a real dedicated server of its loader, as players run it, and says whether it loaded:
// faults of remapping, mixin refmaps and access wideners show only in a jar as it ships (docs/plan.md 9). Each node's
// jar in build/libs boots on the loader version its node names (Fabric on the oldest loader the jar accepts, with
// Fabric API), and the 1.20.1 Forge jar also on NeoForge 47.1. A boot holds when the server logs "Glowline loaded on"
// the jar's loader, finishes starting and stops cleanly when told to.
//
//   node tools/boot.mjs [node...]
//   node tools/boot.mjs --matrix
//
// With no node named, every node boots. --matrix prints the nodes and their Java versions as a GitHub Actions matrix,
// for CI to boot each in a job of its own. Servers are installed under build/boot/<boot>/ and kept for the next run;
// each boot starts with a fresh world and mods folder, and leaves its log in build/boot/<boot>/logs/latest.log. Java
// comes from JAVA_HOME_<version>_* (as GitHub's setup-java sets them), Gradle's toolchains in ~/.gradle/jdks, or
// macOS's java_home. The exit code is 0 when every boot held and 1 when one failed.
import { spawn, spawnSync } from "node:child_process";
import { once } from "node:events";
import {
  closeSync, copyFileSync, existsSync, mkdirSync, openSync, readdirSync, readFileSync, rmSync, writeFileSync,
} from "node:fs";
import { homedir } from "node:os";
import { basename, dirname, join } from "node:path";
import { createInterface } from "node:readline";
import { fileURLToPath } from "node:url";

const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
const TREE = join(ROOT, "glowline");
const BOOTS = join(ROOT, "build", "boot");
// How long a server may take to start, the first time with the game and its libraries to fetch, in seconds.
const BOOT_SECONDS = 600;
// What each loader is called in the line Glowline logs as it loads (Glowline.init).
const LOADER_NAMES = { neoforge: "NeoForge", fabric: "Fabric", forge: "Forge" };
// The Fabric installer whose server launcher Fabric boots start from.
const FABRIC_INSTALLER = "1.1.2";
// The argument file an installed Forge or NeoForge server starts from, by system.
const ARGS_FILE = process.platform === "win32" ? "win_args.txt" : "unix_args.txt";
// The Maven repositories the Forge and NeoForge installers come from.
const NEOFORGED_MAVEN = "https://maven.neoforged.net/releases";
const FORGE_MAVEN = "https://maven.minecraftforge.net";

/** A gradle.properties file as a map, comments left out. */
function readProperties(file) {
  const lines = readFileSync(file, "utf8").split("\n").filter((line) => line.includes("=") && !line.startsWith("#"));
  const pairs = lines.map((line) => [line.slice(0, line.indexOf("=")), line.slice(line.indexOf("=") + 1)]);
  return Object.fromEntries(pairs.map(([key, value]) => [key.trim(), value.trim()]));
}

/**
 * A Forge or NeoForge server: its installer, a Maven artifact at the path and version given, and the argument file
 * the installer writes, which the server starts from.
 */
function installedServer(maven, path, version) {
  const artifact = path.slice(path.lastIndexOf("/") + 1);
  const argsFile = `libraries/${path}/${version}/${ARGS_FILE}`;
  return {
    installer: `${maven}/${path}/${version}/${artifact}-${version}-installer.jar`,
    argsFile,
    launch: () => [`@${argsFile}`, "nogui"],
    extraMods: [],
  };
}

/** A Fabric server on the oldest loader the node's jar accepts, with the node's Fabric API beside Glowline. */
function fabricServer(node) {
  const api = node.fabric_api_version;
  return {
    launcher: `https://meta.fabricmc.net/v2/versions/loader/${node.minecraft_version}/${node.fabric_loader_min_version}`
      + `/${FABRIC_INSTALLER}/server/jar`,
    launch: () => ["-jar", "fabric-server-launch.jar", "nogui"],
    extraMods: [`https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/${api}/fabric-api-${api}.jar`],
  };
}

// The servers a jar boots on, by kind, each made from its node's properties.
const SERVERS = {
  fabric: fabricServer,
  neoforge: (node) => installedServer(NEOFORGED_MAVEN, "net/neoforged/neoforge", node.neo_version),
  forge: (node) => installedServer(FORGE_MAVEN, "net/minecraftforge/forge",
    `${node.minecraft_version}-${node.forge_version}`),
  // NeoForge for 1.20.1, which still called itself Forge.
  "neoforge-1.20.1": (node) => installedServer(NEOFORGED_MAVEN, "net/neoforged/forge",
    `${node.minecraft_version}-${node.boot_neoforge_version}`),
};

/** The boots of one node: its jar on its own loader, and on NeoForge for 1.20.1 where the node names one. */
function bootsOf(name, modVersion) {
  const node = readProperties(join(TREE, "versions", name, "gradle.properties"));
  const loader = name.slice(name.lastIndexOf("-") + 1);
  const jar = join(ROOT, "build", "libs", `glowline-${modVersion}+${name}.jar`);
  const base = { loader, java: node.java_version, jar };
  const boots = [{ ...base, name, server: SERVERS[loader](node) }];
  if (node.boot_neoforge_version) {
    const alsoOn = `${name}-on-neoforge-${node.boot_neoforge_version}`;
    boots.push({ ...base, name: alsoOn, server: SERVERS["neoforge-1.20.1"](node) });
  }
  return boots;
}

// --- Java ------------------------------------------------------------------------------------------------------------

/** The java binaries under a folder, a few levels down, as JDKs lay them out (bin/java, Contents/Home/bin/java). */
function javasUnder(folder, depth = 4) {
  const binary = join(folder, "bin", "java");
  if (existsSync(binary)) {
    return [binary];
  }
  if (depth === 0 || !existsSync(folder)) {
    return [];
  }
  return readdirSync(folder, { withFileTypes: true }).filter((entry) => entry.isDirectory())
    .flatMap((entry) => javasUnder(join(folder, entry.name), depth - 1));
}

/** The major version a java binary runs, read from its own report. */
function majorVersion(java) {
  const report = spawnSync(java, ["-XshowSettings:properties", "-version"], { encoding: "utf8" }).stderr ?? "";
  return report.match(/java\.specification\.version = (\d+)/)?.[1];
}

/** A java binary of the major version given, or nothing. */
function javaFor(version) {
  const fromCi = Object.entries(process.env).filter(([key]) => key.startsWith(`JAVA_HOME_${version}_`))
    .map(([, home]) => home);
  const fromMac = process.platform === "darwin"
    ? [spawnSync("/usr/libexec/java_home", ["-v", version], { encoding: "utf8" }).stdout.trim()]
    : [];
  const homes = [...fromCi, join(homedir(), ".gradle", "jdks"), ...fromMac, process.env.JAVA_HOME].filter(Boolean);
  return homes.flatMap((home) => javasUnder(home)).find((java) => majorVersion(java) === version);
}

// --- Installing ------------------------------------------------------------------------------------------------------

/** Downloads a file, once: kept under build/boot/downloads, named by its whole address, for the next run. */
async function download(url) {
  const file = join(BOOTS, "downloads", new URL(url).pathname.slice(1).replace(/[^\w.+-]/g, "_"));
  if (existsSync(file)) {
    return file;
  }
  const response = await fetch(url);
  if (!response.ok) {
    throw new Error(`could not download ${url}: ${response.status}`);
  }
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, Buffer.from(await response.arrayBuffer()));
  return file;
}

/** Installs a boot's server into its folder, unless it is there from an earlier run. */
async function install(boot, folder, java) {
  mkdirSync(folder, { recursive: true });
  if (boot.server.launcher) {
    copyFileSync(await download(boot.server.launcher), join(folder, "fabric-server-launch.jar"));
    return;
  }
  // Written once the installer has finished, so a server cut off part-way through installing is installed afresh.
  const installed = join(folder, "installed.ok");
  if (existsSync(installed)) {
    return;
  }
  const installer = await download(boot.server.installer);
  // The installer reports every file it patches, far more than a pipe's buffer holds, so it reports to a file.
  const log = join(folder, "installer.log");
  const output = openSync(log, "w");
  const done = spawnSync(java, ["-jar", installer, "--installServer", folder],
    { cwd: folder, stdio: ["ignore", output, output] });
  closeSync(output);
  if (done.status !== 0 || !existsSync(join(folder, boot.server.argsFile))) {
    throw new Error(`the installer failed, exit ${done.status}: see ${log}`);
  }
  writeFileSync(installed, `${boot.server.installer}\n`);
}

/** A fresh world and mods folder for a boot: Glowline's jar and what the server needs beside it. */
async function prepare(boot, folder) {
  for (const stale of ["mods", "world", "logs"]) {
    rmSync(join(folder, stale), { recursive: true, force: true });
  }
  mkdirSync(join(folder, "mods"));
  copyFileSync(boot.jar, join(folder, "mods", basename(boot.jar)));
  for (const url of boot.server.extraMods) {
    copyFileSync(await download(url), join(folder, "mods", basename(new URL(url).pathname)));
  }
  writeFileSync(join(folder, "eula.txt"), "eula=true\n");
  // A small flat world on any free port, so boots start quickly and beside a running game.
  writeFileSync(join(folder, "server.properties"), ["online-mode=false", "server-port=0", "level-type=minecraft\\:flat",
    "generate-structures=false", "spawn-protection=0", "view-distance=4", "simulation-distance=4", ""].join("\n"));
}

// --- Booting ---------------------------------------------------------------------------------------------------------

/** Notes what a server's log line says: Glowline's line, or the server up, which is told to stop then. */
function note(line, seen, server) {
  seen.loadedOn ??= line.match(/Glowline loaded on (\w+)/)?.[1];
  if (!seen.up && /Done \(\d/.test(line)) {
    seen.up = true;
    server.stdin.write("stop\n");
  }
}

/** Starts a boot's server, stops it once it is up, and says what it saw: Glowline's line, the server up, its exit. */
async function run(boot, folder, java) {
  const seen = { loadedOn: undefined, up: false };
  const server = spawn(java, boot.server.launch(), { cwd: folder, stdio: ["pipe", "pipe", "pipe"] });
  const timer = setTimeout(() => server.kill("SIGKILL"), BOOT_SECONDS * 1000);
  createInterface({ input: server.stdout }).on("line", (line) => note(line, seen, server));
  createInterface({ input: server.stderr }).on("line", (line) => note(line, seen, server));
  const [exit] = await once(server, "exit");
  clearTimeout(timer);
  return { ...seen, exit };
}

/** Boots one jar on one server; whether it held. */
async function boot(item) {
  const folder = join(BOOTS, item.name);
  const java = javaFor(item.java);
  if (!java) {
    console.log(`  FAIL ${item.name}: no Java ${item.java} found`);
    return false;
  }
  if (!existsSync(item.jar)) {
    console.log(`  FAIL ${item.name}: no jar at ${item.jar}; run ./gradlew assemble`);
    return false;
  }
  await install(item, folder, java);
  await prepare(item, folder);
  const seen = await run(item, folder, java);
  const expected = LOADER_NAMES[item.loader];
  const held = seen.loadedOn === expected && seen.up && seen.exit === 0;
  const what = `loaded on ${seen.loadedOn ?? "nothing"}, ${seen.up ? "up" : "never up"}, exit ${seen.exit ?? "none"}`;
  console.log(`  ${held ? "ok  " : "FAIL"} ${item.name}: ${what}`);
  return held;
}

/** The nodes and the Java each runs on, as a GitHub Actions matrix. */
function matrix(nodes) {
  const javaOf = (node) => readProperties(join(TREE, "versions", node, "gradle.properties")).java_version;
  const include = nodes.map((node) => ({ node, java: javaOf(node) }));
  return JSON.stringify({ include });
}

async function main() {
  const modVersion = readProperties(join(TREE, "gradle.properties")).mod_version;
  const named = process.argv.slice(2).filter((arg) => !arg.startsWith("--"));
  const nodes = named.length ? named : readdirSync(join(TREE, "versions")).sort();
  if (process.argv.includes("--matrix")) {
    console.log(matrix(nodes));
    return 0;
  }
  const failed = [];
  for (const item of nodes.flatMap((node) => bootsOf(node, modVersion))) {
    try {
      if (!(await boot(item))) {
        failed.push(item.name);
      }
    } catch (error) {
      console.log(`  FAIL ${item.name}: ${error.message}`);
      failed.push(item.name);
    }
  }
  console.log(failed.length === 0
    ? "\nEvery jar booted."
    : `\n${failed.length} failed (logs in build/boot/<boot>/logs):\n  ${failed.join("\n  ")}`);
  return failed.length === 0 ? 0 : 1;
}

process.exit(await main());

#!/usr/bin/env node
// Writes Glowline's generated resources for each data format the nodes read (docs/plan.md 2.4): each node's build adds
// glowline/src/generated/<its data_format>/ to its resources, and glowline/src/gametest/generated/<format>/ to its
// GameTests', which never reach the jar. Each feature writes its own (tools/resources/<feature>.mjs) through the
// format's output, and the lang of all of them is written last. Change these scripts, never what they write. Files
// under those folders no longer written are deleted, so rerunning the generator leaves `git status` clean.
//
//   node tools/generate_resources.mjs
import { existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join, relative } from "node:path";
import { ROOT, TREE, treeProperties } from "./nodes.mjs";
import { gameTestResources } from "./resources/gametest.mjs";
import { panelResources } from "./resources/panel.mjs";
import { stripResources } from "./resources/strip.mjs";

const MOD_ID = treeProperties().mod_id;

// Each data format, the versions it serves, and what its packs call differently: the data version a structure file is
// written at (newer versions upgrade it as they load it), the folders structures, loot tables and block tags sit in,
// whether items need a definition beside their model, and what a model element says to glow at full brightness
// whatever the light round it (Forge's and NeoForge's own data before 1.21.4, which Fabric does not read; vanilla's
// from 1.21.4).
const FORMATS = {
  // 1.20.1: plural folders.
  "1.20.1": {
    dataVersion: 3465, structures: "structures", lootTables: "loot_tables", blockTags: "tags/blocks",
    itemDefinitions: false, glow: { forge_data: { block_light: 15, sky_light: 15 } },
  },
  // 1.21.1: singular folders.
  "1.21.1": {
    dataVersion: 3955, structures: "structure", lootTables: "loot_table", blockTags: "tags/block",
    itemDefinitions: false, glow: { neoforge_data: { block_light: 15, sky_light: 15 } },
  },
  // 1.21.4 and later (1.21.11 and 26.x): item model definitions in assets/<id>/items.
  "1.21.4": {
    dataVersion: 4189, structures: "structure", lootTables: "loot_table", blockTags: "tags/block",
    itemDefinitions: true, glow: { light_emission: 15 },
  },
};

// Every feature's resources, each written for every format.
const FEATURES = [gameTestResources, stripResources, panelResources];

// Where each kind of output goes, by format below it: the mod's own resources, and those only its GameTests read.
const OUTPUTS = {
  main: join(TREE, "src", "generated"),
  gametest: join(TREE, "src", "gametest", "generated"),
};

const written = new Set();

// How wide a line of the JSON written may be, in characters, as the repository's code is.
const WIDTH = 120;

/**
 * JSON as people read it: an array or object on one line where it fits in the width, else one entry a line, indented
 * two spaces a level. A line starts so far in, with its key, when it has one.
 */
function pretty(value, lead = 0, indent = "") {
  const inline = oneLine(value);
  if (typeof value !== "object" || value === null || lead + inline.length <= WIDTH) {
    return inline;
  }
  const inner = `${indent}  `;
  const [open, close, entries] = Array.isArray(value)
    ? ["[", "]", value.map((entry) => [inner, entry])]
    : ["{", "}", Object.entries(value).map(([key, entry]) => [`${inner}${JSON.stringify(key)}: `, entry])];
  const lines = entries.map(([start, entry]) => `${start}${pretty(entry, start.length, inner)}`);
  return `${open}\n${lines.join(",\n")}\n${indent}${close}`;
}

/** JSON on one line, a space after each comma and colon. */
function oneLine(value) {
  if (typeof value !== "object" || value === null) {
    return JSON.stringify(value);
  }
  if (Array.isArray(value)) {
    return `[${value.map(oneLine).join(", ")}]`;
  }
  return `{${Object.entries(value).map(([key, entry]) => `${JSON.stringify(key)}: ${oneLine(entry)}`).join(", ")}}`;
}

/** Writes a file under an output, if its content changed; every file written this run is kept, the rest deleted. */
function write(output, formatName, path, content) {
  const file = join(OUTPUTS[output], formatName, path);
  written.add(file);
  const bytes = typeof content === "string" ? Buffer.from(content) : content;
  if (existsSync(file) && readFileSync(file).equals(bytes)) {
    return;
  }
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, bytes);
}

/** Deletes the files under a folder this run did not write, and the folders left empty; whether it is empty now. */
function removeStale(folder) {
  for (const entry of readdirSync(folder, { withFileTypes: true })) {
    const path = join(folder, entry.name);
    if (entry.isDirectory() ? removeStale(path) : !written.has(path)) {
      rmSync(path, { recursive: true });
      console.log(`removed ${relative(ROOT, path)}`);
    }
  }
  return readdirSync(folder).length === 0;
}

/** What a feature writes through for one format: files, JSON and lang entries, under the mod's id. */
function outputFor(formatName) {
  const lang = {};
  return {
    modId: MOD_ID,
    format: FORMATS[formatName],
    write: (output, path, content) => write(output, formatName, path, content),
    json: (output, path, value) => write(output, formatName, path, `${pretty(value)}\n`),
    lang: (entries) => Object.assign(lang, entries),
    lines: lang,
  };
}

for (const formatName of Object.keys(FORMATS)) {
  const out = outputFor(formatName);
  FEATURES.forEach((feature) => feature(out));
  const sorted = Object.fromEntries(Object.entries(out.lines).sort(([one], [other]) => one.localeCompare(other)));
  out.json("main", `assets/${MOD_ID}/lang/en_us.json`, sorted);
}
for (const folder of Object.values(OUTPUTS)) {
  if (existsSync(folder)) {
    removeStale(folder);
  }
}
console.log(`${written.size} files written`);

#!/usr/bin/env node
// Writes Glowline's generated resources for each data format the nodes read (docs/plan.md 2.4): each node's build adds
// glowline/src/generated/<its data_format>/ to its resources, and glowline/src/gametest/generated/<format>/ to its
// GameTests', which never reach the jar. Each feature writes its own (tools/resources/<feature>.mjs) through the
// format's output. Change these scripts, never what they write. Files under those folders no longer written are
// deleted, so rerunning the generator leaves `git status` clean.
//
//   node tools/generate_resources.mjs
import { existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join, relative } from "node:path";
import { ROOT, TREE, treeProperties } from "./nodes.mjs";
import { gameTestResources } from "./resources/gametest.mjs";

const MOD_ID = treeProperties().mod_id;

// Each data format, the versions it serves, and what its packs call differently: the data version a structure file is
// written at (newer versions upgrade it as they load it) and the folder structures sit in.
const FORMATS = {
  // 1.20.1: plural folders.
  "1.20.1": { dataVersion: 3465, structures: "structures" },
  // 1.21.1: singular folders.
  "1.21.1": { dataVersion: 3955, structures: "structure" },
  // 1.21.4 and later (1.21.11 and 26.x): item model definitions, string ingredients.
  "1.21.4": { dataVersion: 4189, structures: "structure" },
};

// Every feature's resources, each written for every format.
const FEATURES = [gameTestResources];

// Where each kind of output goes, by format below it: the mod's own resources, and those only its GameTests read.
const OUTPUTS = {
  main: join(TREE, "src", "generated"),
  gametest: join(TREE, "src", "gametest", "generated"),
};

const written = new Set();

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

/** What a feature writes through for one format: files and JSON, under the mod's id. */
function outputFor(formatName) {
  return {
    modId: MOD_ID,
    format: FORMATS[formatName],
    write: (output, path, content) => write(output, formatName, path, content),
    json: (output, path, value) => write(output, formatName, path, `${JSON.stringify(value, null, 2)}\n`),
  };
}

for (const formatName of Object.keys(FORMATS)) {
  const out = outputFor(formatName);
  FEATURES.forEach((feature) => feature(out));
}
for (const folder of Object.values(OUTPUTS)) {
  if (existsSync(folder)) {
    removeStale(folder);
  }
}
console.log(`${written.size} files written`);

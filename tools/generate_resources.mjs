#!/usr/bin/env node
// Writes Glowline's generated resources for each data format the nodes read (docs/plan.md 2.4): each node's build adds
// glowline/src/generated/<its data_format>/ to its resources, and glowline/src/gametest/generated/<format>/ to its
// GameTests', which never reach the jar. Change this script, never what it writes. Files under those folders that it
// no longer writes are deleted, so rerunning it leaves `git status` clean.
//
//   node tools/generate_resources.mjs
import { existsSync, mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { dirname, join, relative } from "node:path";
import { fileURLToPath } from "node:url";
import { crc32 } from "node:zlib";

const ROOT = join(dirname(fileURLToPath(import.meta.url)), "..");
const TREE = join(ROOT, "glowline");
const MOD_ID = "glowline";

// Each data format, the versions it serves, and what its data packs call differently: the data version a structure
// file is written at (newer versions upgrade it as they load it) and the folder structures sit in.
const FORMATS = {
  // 1.20.1: plural folders.
  "1.20.1": { dataVersion: 3465, structures: "structures" },
  // 1.21.1: singular folders.
  "1.21.1": { dataVersion: 3955, structures: "structure" },
  // 1.21.4 and later (1.21.11 and 26.x): item model definitions, string ingredients.
  "1.21.4": { dataVersion: 4189, structures: "structure" },
};

// Where each kind of output goes, by format below it: the mod's own resources, and those only its GameTests read.
const OUTPUTS = {
  main: join(TREE, "src", "generated"),
  gametest: join(TREE, "src", "gametest", "generated"),
};

// The empty site each GameTest stands in, in blocks across, up and along: room for a floor, a wall three blocks high
// with a strip over its top, and a ceiling above, with a block spare all round.
const TEST_SITE_SIZE = [8, 6, 8];

const written = new Set();

/** Writes a file under an output, if its content changed; every file written this run is kept, the rest deleted. */
function write(output, format, path, content) {
  const file = join(OUTPUTS[output], format, path);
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

// --- Named binary tags, as Minecraft's structure files hold them -----------------------------------------------------

// The tag types used here, by their ids in the format.
const TAG_END = 0;
const TAG_INT = 3;
const TAG_LIST = 9;
const TAG_COMPOUND = 10;

const nbtInt = (value) => ({ type: TAG_INT, value });
const nbtList = (elementType, items) => ({ type: TAG_LIST, elementType: items.length ? elementType : TAG_END, items });
const nbtCompound = (entries) => ({ type: TAG_COMPOUND, entries });

/** A string as the format writes it: its length in bytes, then its bytes. */
function nbtString(text) {
  const bytes = Buffer.from(text, "utf8");
  const length = Buffer.alloc(2);
  length.writeUInt16BE(bytes.length);
  return Buffer.concat([length, bytes]);
}

/** A tag's payload, without its type or name. */
function payload(tag) {
  if (tag.type === TAG_INT) {
    const bytes = Buffer.alloc(4);
    bytes.writeInt32BE(tag.value);
    return bytes;
  }
  if (tag.type === TAG_LIST) {
    const head = Buffer.alloc(5);
    head.writeUInt8(tag.elementType);
    head.writeInt32BE(tag.items.length, 1);
    return Buffer.concat([head, ...tag.items.map(payload)]);
  }
  const named = Object.entries(tag.entries)
    .map(([name, value]) => Buffer.concat([Buffer.of(value.type), nbtString(name), payload(value)]));
  return Buffer.concat([...named, Buffer.of(TAG_END)]);
}

/**
 * A compound as a gzipped file. The deflate stream is left uncompressed, in stored blocks, so the bytes come out the
 * same from every zlib build, as the reproducibility check needs; Minecraft reads any gzip.
 */
function nbtFile(root) {
  const data = Buffer.concat([Buffer.of(TAG_COMPOUND), nbtString(""), payload(root)]);
  // A gzip header with no time and an unknown system, so nothing in it depends on where it was written.
  const header = Buffer.of(0x1f, 0x8b, 8, 0, 0, 0, 0, 0, 0, 0xff);
  const blocks = [];
  const largestBlock = 0xffff;
  for (let start = 0; start === 0 || start < data.length; start += largestBlock) {
    const chunk = data.subarray(start, start + largestBlock);
    const head = Buffer.alloc(5);
    head.writeUInt8(start + largestBlock >= data.length ? 1 : 0);
    head.writeUInt16LE(chunk.length, 1);
    head.writeUInt16LE(~chunk.length & 0xffff, 3);
    blocks.push(head, chunk);
  }
  const trailer = Buffer.alloc(8);
  trailer.writeUInt32LE(crc32(data));
  trailer.writeUInt32LE(data.length, 4);
  return Buffer.concat([header, ...blocks, trailer]);
}

/** A structure of the size given with no blocks or entities in it. */
function emptyStructure(format, size) {
  return nbtFile(nbtCompound({
    DataVersion: nbtInt(FORMATS[format].dataVersion),
    size: nbtList(TAG_INT, size.map(nbtInt)),
    palette: nbtList(TAG_COMPOUND, []),
    blocks: nbtList(TAG_COMPOUND, []),
    entities: nbtList(TAG_COMPOUND, []),
  }));
}

// --- What each format gets -------------------------------------------------------------------------------------------

/** The GameTests' resources: the empty site they stand in, glowline:empty. */
function gameTestResources(format) {
  const site = emptyStructure(format, TEST_SITE_SIZE);
  write("gametest", format, `data/${MOD_ID}/${FORMATS[format].structures}/empty.nbt`, site);
}

for (const format of Object.keys(FORMATS)) {
  gameTestResources(format);
}
for (const folder of Object.values(OUTPUTS)) {
  if (existsSync(folder)) {
    removeStale(folder);
  }
}
console.log(`${written.size} files written`);

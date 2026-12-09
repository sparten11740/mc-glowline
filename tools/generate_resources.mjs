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
import { createResources } from "./resources/create.mjs";
import { gameTestResources } from "./resources/gametest.mjs";
import { icon as iconOf } from "./resources/icons.mjs";
import { jadeResources } from "./resources/jade.mjs";
import { modResources } from "./resources/mod.mjs";
import { panelResources } from "./resources/panel.mjs";
import { reelResources } from "./resources/reel.mjs";
import { stripResources } from "./resources/strip.mjs";

const MOD_ID = treeProperties().mod_id;

// Each data format, the versions it serves, and what its packs call differently: the data version a structure file is
// written at (newer versions upgrade it as they load it), the folders structures, loot tables, recipes and block and
// item tags sit in, whether items need a definition beside their model, what a model element says to glow at full
// brightness whatever the light round it (Forge's and NeoForge's own data before 1.21.4, which Fabric does not read;
// vanilla's from 1.21.4), what it says to be drawn as bright whichever way its faces turn (shade false up to 26.2; from
// 26.3, which drops that without a word and shades every face, the face whose shade it takes instead: up, shaded
// least), how a recipe names an ingredient, an item or a tag (#), and its result, how a loot table
// says when a pool or entry applies (see lootWhen), and a dye of a
// color as an ingredient, other mods' dyes in the convention tags taken too: Forge's and Fabric's own tags beside
// vanilla's dye on 1.20.1, whose one format both read; the common c:dyes/<color> from 1.21 on every loader, alone
// from 1.21.2, when a list may name only items (both loaders put vanilla's dye in it).
const FORMATS = {
  // 1.20.1: plural folders.
  "1.20.1": {
    dataVersion: 3465, structures: "structures", lootTables: "loot_tables", blockTags: "tags/blocks",
    itemDefinitions: false, glow: { forge_data: { block_light: 15, sky_light: 15 } }, unshaded: { shade: false },
    recipes: "recipes", itemTags: "tags/items", ingredient: ingredientObject,
    result: (id, count) => ({ item: id, count }), when: listedWhen,
    dye: (color) => [`minecraft:${color}_dye`, `#forge:dyes/${color}`, `#c:${color}_dyes`],
  },
  // 1.21.1: singular folders.
  "1.21.1": {
    dataVersion: 3955, structures: "structure", lootTables: "loot_table", blockTags: "tags/block",
    itemDefinitions: false, glow: { neoforge_data: { block_light: 15, sky_light: 15 } }, unshaded: { shade: false },
    recipes: "recipe", itemTags: "tags/item", ingredient: ingredientObject, result: (id, count) => ({ id, count }),
    when: listedWhen, dye: (color) => [`minecraft:${color}_dye`, `#c:dyes/${color}`],
  },
  // 1.21.4 and later (1.21.11 and 26.x): item model definitions in assets/<id>/items; loot conditions and unshaded
  // elements in both the old spelling and 26.3's.
  "1.21.4": {
    dataVersion: 4189, structures: "structure", lootTables: "loot_table", blockTags: "tags/block",
    itemDefinitions: true, glow: { light_emission: 15 }, unshaded: { shade: false, shade_direction_override: "up" },
    recipes: "recipe", itemTags: "tags/item", ingredient: (ref) => ref, result: (id, count) => ({ id, count }),
    when: bothWhens, dye: (color) => `#c:dyes/${color}`,
  },
};

// Each loot condition a feature names, as [kind, ...its values], in the spelling up to 26.2, a list under
// "conditions" each named by "condition", and in 26.3's, one under "condition" named by "type", whose match_block
// took the place of block_state_property. A version reads the spelling it knows and ignores the other: 26.3 drops
// the old list without a word, so a table the old way there loses every condition.
const LISTED_CONDITIONS = {
  survivesExplosion: () => ({ condition: "minecraft:survives_explosion" }),
  blockState: (block, state) => ({ condition: "minecraft:block_state_property", block, properties: state }),
};
const TYPED_CONDITIONS = {
  survivesExplosion: () => ({ type: "minecraft:survives_explosion" }),
  blockState: (block, state) => ({ type: "minecraft:match_block", blocks: block, state }),
};

/** When a loot pool or entry applies, as versions up to 26.2 read it: each condition in a list. */
function listedWhen(conditions) {
  return { conditions: conditions.map(([kind, ...values]) => LISTED_CONDITIONS[kind](...values)) };
}

/**
 * When a loot pool or entry applies, for a format serving both sides of 26.3's change: the list beside 26.3's one
 * condition, which takes only one here.
 */
function bothWhens(conditions) {
  if (conditions.length !== 1) {
    throw new Error(`26.3's spelling is written for one loot condition, not ${conditions.length}`);
  }
  const [kind, ...values] = conditions[0];
  return { ...listedWhen(conditions), condition: TYPED_CONDITIONS[kind](...values) };
}

/**
 * An ingredient as recipes named one up to 1.21.1: an item's id, or a tag's after its #; or, for a list, any of them.
 */
function ingredientObject(ref) {
  if (Array.isArray(ref)) {
    return ref.map(ingredientObject);
  }
  return ref.startsWith("#") ? { tag: ref.slice(1) } : { item: ref };
}

// Every feature's resources, each written for every format.
const FEATURES = [
  modResources, gameTestResources, stripResources, panelResources, reelResources, createResources, jadeResources,
];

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

/**
 * A shaped crafting recipe in a format: its rows of key letters, each letter's ingredient (an item's id or a tag's, as
 * "#glowline:strips", or a list of either, any of which will do), and so many of the item it makes.
 */
function shaped(format, pattern, key, result, count) {
  const keys = Object.fromEntries(Object.entries(key).map(([letter, ref]) => [letter, format.ingredient(ref)]));
  return {
    type: "minecraft:crafting_shaped", category: "misc", pattern, key: keys, result: format.result(result, count),
  };
}

/** A shapeless crafting recipe in a format: its ingredients, each an item's id or a tag's, and what it makes. */
function shapeless(format, ingredients, result, count) {
  return {
    type: "minecraft:crafting_shapeless", category: "misc", ingredients: ingredients.map(format.ingredient),
    result: format.result(result, count),
  };
}

/**
 * A flat item in a format, drawn by its inventory icon (resources/icons.mjs, docs/plan.md 2.4): everywhere;
 * or, given the plain texture its feature draws it too, in the inventory, the hotbar and the creative tab, and by the
 * plain texture in hand, dropped and in a frame. Its model, its icon's model where the two differ, their textures, and
 * its definition where the format has them, choosing between the two by where the item is drawn; before 1.21.4 each
 * loader's client half chooses (ClientPlatform.inventoryIcon).
 */
function writeItem(formatName, name, plain) {
  const icon = iconOf(name);
  writeFlat(formatName, name, plain ?? icon);
  if (plain) {
    writeFlat(formatName, `${name}_icon`, icon);
  }
  if (FORMATS[formatName].itemDefinitions) {
    const own = { type: "minecraft:model", model: `${MOD_ID}:item/${name}` };
    const iconed = { type: "minecraft:model", model: `${MOD_ID}:item/${name}_icon` };
    const chosen = { type: "minecraft:select", property: "minecraft:display_context",
      cases: [{ when: "gui", model: iconed }], fallback: own };
    write("main", formatName, `assets/${MOD_ID}/items/${name}.json`, `${pretty({ model: plain ? chosen : own })}\n`);
  }
}

/** A flat model under item/ drawn from one texture of its name, and that texture's PNG. */
function writeFlat(formatName, name, texture) {
  write("main", formatName, `assets/${MOD_ID}/models/item/${name}.json`,
    `${pretty({ parent: "minecraft:item/generated", textures: { layer0: `${MOD_ID}:item/${name}` } })}\n`);
  write("main", formatName, `assets/${MOD_ID}/textures/item/${name}.png`, texture);
}

/** What a feature writes through for one format: files, JSON, flat items and lang entries, under the mod's id. */
function outputFor(formatName) {
  const lang = {};
  return {
    modId: MOD_ID,
    format: FORMATS[formatName],
    write: (output, path, content) => write(output, formatName, path, content),
    json: (output, path, value) => write(output, formatName, path, `${pretty(value)}\n`),
    shaped: (name, pattern, key, result, count) => write("main", formatName,
      `data/${MOD_ID}/${FORMATS[formatName].recipes}/${name}.json`, `${pretty(shaped(FORMATS[formatName], pattern,
        key, result, count))}\n`),
    shapeless: (name, ingredients, result, count) => write("main", formatName,
      `data/${MOD_ID}/${FORMATS[formatName].recipes}/${name}.json`, `${pretty(shapeless(FORMATS[formatName],
        ingredients, result, count))}\n`),
    item: (name, plain) => writeItem(formatName, name, plain),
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

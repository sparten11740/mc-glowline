// The controller's resources: the LED panel's blockstate and its models on a wall, a floor and a ceiling, the same for
// a single panel and either half of a wide one, its items, a single panel's and a wide one's, their textures, what it
// drops and its names; and the plain white texture its face is drawn over at run time, which tints every tile and
// picture its colour (controller/client).
import { png } from "./encoding.mjs";

// The panel's casing, the dark glass of its face, and the colours of the tiles its item shows, as its face does.
const CASING = [0x15, 0x17, 0x1c, 255];
const GLASS = [0x09, 0x0a, 0x0d, 255];
const ITEM_TILES = [
  [0xff, 0x30, 0x40], [0xff, 0xd8, 0x40], [0x40, 0xd0, 0x60],
  [0x30, 0xe0, 0xd0], [0x40, 0x70, 0xff], [0xff, 0x40, 0xd0],
  [0xff, 0xe2, 0xb0], [0xe6, 0xf0, 0xff], [0x9a, 0xa0, 0xae],
];
const WHITE = [255, 255, 255, 255];

// How thick the panel is, in pixels, out from what it hangs on (as PanelFace.THICKNESS).
const THICKNESS = 1;

// Where the panel lies in its block on a wall (facing north, against the block south of it), on a floor and on a
// ceiling, each turned about the vertical toward the way it faces.
const MOUNTS = {
  wall: { from: [0, 0, 16 - THICKNESS], to: [16, 16, 16] },
  floor: { from: [0, 0, 0], to: [16, THICKNESS, 16] },
  ceiling: { from: [0, 16 - THICKNESS, 0], to: [16, 16, 16] },
};
// How far each facing turns a model about the vertical, as a blockstate's y rotation.
const TURNS = { north: 0, east: 90, south: 180, west: 270 };
// Which part of a panel a block is (PanelPart): a single panel, or a wide panel's left or right half.
const PARTS = ["single", "left", "right"];

/** The block texture: the casing, dark all over, a shade lighter at its rim. */
function blockTexture() {
  return png(16, 16, (x, y) => (x === 0 || y === 0 || x === 15 || y === 15 ? CASING : GLASS));
}

/**
 * The wide panel's item texture: a panel twice as wide as tall seen from in front, its casing round dark glass and two
 * rows of coloured tiles, six across.
 */
function wideItemTexture() {
  return png(16, 16, (x, y) => {
    if (y < 4 || y > 11) {
      return [0, 0, 0, 0];
    }
    if (x === 0 || y === 4 || x === 15 || y === 11) {
      return CASING;
    }
    const [column, row] = [Math.floor((x - 2) / 2), Math.floor((y - 6) / 2)];
    const inTile = x >= 2 && x <= 13 && y >= 6 && y <= 9 && (x - 2) % 2 === 0 && (y - 6) % 2 === 0;
    return inTile ? [...ITEM_TILES[(row * 6 + column) % ITEM_TILES.length], 255] : GLASS;
  });
}

/** The item's texture: the panel seen from in front, its casing round dark glass and three rows of coloured tiles. */
function itemTexture() {
  return png(16, 16, (x, y) => {
    if (x === 0 || y === 0 || x === 15 || y === 15) {
      return CASING;
    }
    const [column, row] = [Math.floor((x - 2) / 4), Math.floor((y - 2) / 4)];
    const inTile = x >= 2 && y >= 2 && x <= 13 && y <= 13 && (x - 2) % 4 < 3 && (y - 2) % 4 < 3;
    return inTile ? [...ITEM_TILES[row * 3 + column], 255] : GLASS;
  });
}

/** A mount's model: one box, the casing on every face. */
function model(modId, { from, to }) {
  const faces = Object.fromEntries(["down", "up", "north", "south", "west", "east"]
    .map((side) => [side, { texture: "#panel" }]));
  const panel = `${modId}:block/led_panel`;
  return { textures: { panel, particle: panel }, elements: [{ from, to, faces }] };
}

/** The blockstate: each mount's model, turned for each way the panel faces, alike for every part. */
function blockstate(modId) {
  const variants = Object.keys(MOUNTS).flatMap((face) => Object.entries(TURNS).flatMap(([facing, y]) => PARTS
    .map((part) => [`face=${face},facing=${facing},part=${part}`,
      { model: `${modId}:block/led_panel_${face}`, ...(y ? { y } : {}) }])));
  return { variants: Object.fromEntries(variants) };
}

/** An item of a panel's model, its definition where the format has them, and its texture. */
function panelItem(out, name, texture) {
  const { modId, format } = out;
  out.json("main", `assets/${modId}/models/item/${name}.json`,
    { parent: "minecraft:item/generated", textures: { layer0: `${modId}:item/${name}` } });
  if (format.itemDefinitions) {
    out.json("main", `assets/${modId}/items/${name}.json`,
      { model: { type: "minecraft:model", model: `${modId}:item/${name}` } });
  }
  out.write("main", `assets/${modId}/textures/item/${name}.png`, texture);
}

/**
 * What a panel drops, unless an explosion took it: a single panel its own item, a wide panel's left half the wide
 * panel's item, its right half nothing, so a wide panel drops once.
 */
function lootTable(modId) {
  const pool = (part, item) => ({
    rolls: 1, conditions: [{ condition: "minecraft:survives_explosion" }],
    entries: [{ type: "minecraft:item", name: `${modId}:${item}`, conditions: [{
      condition: "minecraft:block_state_property", block: `${modId}:led_panel`, properties: { part },
    }] }],
  });
  return { type: "minecraft:block", pools: [pool("single", "led_panel"), pool("left", "led_panel_wide")] };
}

// The English names of the modes (rules/Mode) and redstone settings (rules/RedstoneSetting), by each one's name in
// lower case, for what tells players of a panel in words beside its picture, such as Jade's tooltip.
const MODE_NAMES = {
  still: "Still", breathe: "Breathe", chase: "Chase", rainbow: "Rainbow", sparkle: "Sparkle", club: "Club",
  flicker: "Candle", fill: "Fill", alternate: "Alternate",
};
const REDSTONE_NAMES = {
  switch: "Switch", inverted: "Inverted switch", toggle: "Toggle", dimmer: "Dimmer", scenes: "Scenes",
  gauge: "Gauge", pulse: "Pulse",
};

/** Lang entries under a prefix, from names by their keys. */
function names(prefix, byKey) {
  return Object.fromEntries(Object.entries(byKey).map(([key, name]) => [`${prefix}.${key}`, name]));
}

/** Writes the panel's resources for a data format. */
export function panelResources(out) {
  const { modId, format } = out;
  out.json("main", `assets/${modId}/blockstates/led_panel.json`, blockstate(modId));
  Object.entries(MOUNTS).forEach(([face, box]) => out.json("main",
    `assets/${modId}/models/block/led_panel_${face}.json`, model(modId, box)));
  out.write("main", `assets/${modId}/textures/block/led_panel.png`, blockTexture());
  panelItem(out, "led_panel", itemTexture());
  panelItem(out, "led_panel_wide", wideItemTexture());
  out.write("main", `assets/${modId}/textures/misc/white.png`, png(16, 16, () => WHITE));
  out.json("main", `data/${modId}/${format.lootTables}/blocks/led_panel.json`, lootTable(modId));
  out.lang({ [`block.${modId}.led_panel`]: "LED Panel", [`item.${modId}.led_panel`]: "LED Panel",
    [`item.${modId}.led_panel_wide`]: "Wide LED Panel" });
  out.lang(names(`${modId}.mode`, MODE_NAMES));
  out.lang(names(`${modId}.redstone`, REDSTONE_NAMES));
  // Made of redstone, a comparator, a pane of glass and a copper ingot (docs/plan.md 6).
  out.shapeless("led_panel", ["minecraft:redstone", "minecraft:comparator", "minecraft:glass_pane",
    "minecraft:copper_ingot"], `${modId}:led_panel`, 1);
  // A wide panel is two panels (docs/plan.md 4.3).
  out.shapeless("led_panel_wide", [`${modId}:led_panel`, `${modId}:led_panel`], `${modId}:led_panel_wide`, 1);
}


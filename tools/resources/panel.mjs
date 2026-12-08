// The controller's resources: the LED panel's blockstate and its models on a wall, a floor and a ceiling, the same for
// a single panel and either half of a wide one, its items, a single panel's and a wide one's, their textures, what it
// drops and its names; and the plain white texture its face is drawn over at run time, which tints every tile and
// picture its colour (controller/client).
import { stripColours } from "../nodes.mjs";
import { png } from "./encoding.mjs";
import { CASING, channels } from "./strip.mjs";

// The dark glass of the panel's face, and the colours of the tiles its item shows, as its face does: strip colours, by
// their names in the table, so the item follows it; its casing is the strip's channel's dark plastic (CASING).
const GLASS = [0x09, 0x0a, 0x0d, 255];
const ITEM_TILES = ["red", "yellow", "green", "cyan", "blue", "magenta", "warm_white", "white", "gray"]
  .map((name) => channels(stripColours().find((colour) => colour.name === name).rgb));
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

/**
 * The blockstate: each mount's model, turned for each way the panel faces, alike for every part, for every turn a
 * contraption leaves its face with (PanelBlock.TURN) and under water or not (PanelBlock.WATERLOGGED), which the
 * variants leave unnamed, as the casing looks the same either way.
 */
function blockstate(modId) {
  const variants = Object.keys(MOUNTS).flatMap((face) => Object.entries(TURNS).flatMap(([facing, y]) => PARTS
    .map((part) => [`face=${face},facing=${facing},part=${part}`,
      { model: `${modId}:block/led_panel_${face}`, ...(y ? { y } : {}) }])));
  return { variants: Object.fromEntries(variants) };
}

/**
 * What a panel drops, unless an explosion took it: a single panel its own item, a wide panel's left half the wide
 * panel's item, its right half nothing, so a wide panel drops once.
 */
function lootTable({ modId, format }) {
  const pool = (part, item) => ({
    rolls: 1, ...format.when([["survivesExplosion"]]),
    entries: [{ type: "minecraft:item", name: `${modId}:${item}`,
      ...format.when([["blockState", `${modId}:led_panel`, { part }]]) }],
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
  off: "No redstone", switch: "Switch", inverted: "Inverted switch", toggle: "Toggle", dimmer: "Dimmer",
  scenes: "Scenes", gauge: "Gauge", pulse: "Pulse",
};

// The words for each tile of a panel's face (PanelControls' captions), said over the hotbar while the crosshair rests
// on it, for those who read (docs/plan.md 7): its name and what touching it does. A mode's or a redstone setting's is
// its name above and what it does, joined by "named", so a language may order them its own way.
const CAPTIONS = {
  named: "%s: %s",
  colour: "%s: the whole run in this colour",
  own_colours: "Own colours: each strip in the colour it was laid in",
  "glow.dark": "Off: the run goes dark",
  "glow.low": "Low: the run glows dimly",
  "glow.mid": "Medium: the run glows softly",
  "glow.full": "Full: the run glows brightly",
  "page.colours": "Colours",
  "page.light": "Brightness and moving light",
  "page.redstone": "Redstone",
  "mode.still": "steady light",
  "mode.breathe": "the whole run brightens and dims slowly, as breathing",
  "mode.chase": "comets of light run along the strips",
  "mode.rainbow": "the colours of the rainbow flow along the run",
  "mode.sparkle": "strips twinkle here and there",
  "mode.club": "pulses to a beat, swapping with a second colour",
  "mode.flicker": "each strip flickers like a candle",
  "mode.fill": "the run fills with light from the panel out, then empties",
  "mode.alternate": "every other strip in a second colour, the two swapping now and then",
  "redstone.off": "a redstone signal beside the panel changes nothing",
  "redstone.switch": "the run is lit while the panel is powered",
  "redstone.inverted": "the run is lit while the panel is not powered",
  "redstone.toggle": "each redstone pulse switches the run on or off",
  "redstone.dimmer": "a stronger redstone signal makes the run brighter",
  "redstone.scenes": "the redstone signal's strength picks one of the four scenes",
  "redstone.gauge": "the redstone signal lights a share of the run, like a meter",
  "redstone.pulse": "each redstone pulse sends a bright pulse along the run",
  scene: "Scene %s: touch to keep the panel's look as this scene",
  alarm: "Alarm: a bell rings and the run pulses orange-red while a monster is near",
};

/**
 * Each strip colour's name, by the name it is saved by, for the swatches' words: its strip's name without "LED Strip",
 * but warm white's, which is the plain LED Strip and so names no colour.
 */
function colourNames() {
  return Object.fromEntries(stripColours().map(({ name, label }) =>
    [name, name === "warm_white" ? "Warm White" : label.replace(/ LED Strip$/, "")]));
}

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
  out.item("led_panel", itemTexture());
  out.item("led_panel_wide", wideItemTexture());
  out.write("main", `assets/${modId}/textures/misc/white.png`, png(16, 16, () => WHITE));
  out.json("main", `data/${modId}/${format.lootTables}/blocks/led_panel.json`, lootTable(out));
  out.lang({ [`block.${modId}.led_panel`]: "LED Panel", [`item.${modId}.led_panel`]: "LED Panel",
    [`item.${modId}.led_panel_wide`]: "Wide LED Panel" });
  out.lang(names(`${modId}.mode`, MODE_NAMES));
  out.lang(names(`${modId}.redstone`, REDSTONE_NAMES));
  out.lang(names(`${modId}.caption`, CAPTIONS));
  out.lang(names(`${modId}.colour`, colourNames()));
  // Made of redstone, a comparator, a pane of glass and a copper ingot (docs/plan.md 6).
  out.shapeless("led_panel", ["minecraft:redstone", "minecraft:comparator", "minecraft:glass_pane",
    "minecraft:copper_ingot"], `${modId}:led_panel`, 1);
  // A wide panel is two panels (docs/plan.md 4.3).
  out.shapeless("led_panel_wide", [`${modId}:led_panel`, `${modId}:led_panel`], `${modId}:led_panel_wide`, 1);
}


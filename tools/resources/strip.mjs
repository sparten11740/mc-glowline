// The strip's resources: its blockstate and a model for each way it can lie (each path with each pair of end kinds), an
// item for each of its colours, their textures, what it drops, its tags and its names. Its paths come from
// strip_paths.json, which Java writes and freezes (StripPath), so nothing here works them out again; its bars are drawn
// by the rule StripShapes makes them solid by. Its colours come from strip_colours.json, which the mod reads too
// (StripColours).
import { png } from "./encoding.mjs";
import { stripColours, stripPaths } from "../nodes.mjs";

/** An end by the name strip_paths.json gives it ("down:north"): the face it lies on and the edge it leaves that by. */
function endNamed(name) {
  const [face, edge] = name.split(":");
  return { face, edge };
}

/** Every path, by its number: its two ends. */
const PATHS = stripPaths().map((path) => path.split(" ").map(endNamed));

// How thick a bar is, out from the face it lies on, and how wide, in pixels, as StripShapes outlines it.
const THICKNESS = 1;
const WIDTH = 2;
// How long the cap at a cut end is along the bar, how thick and how wide, in pixels: a little proud of the bar, so it
// reads as the strip's end.
const CAP_LENGTH = 1;
const CAP_THICKNESS = THICKNESS + 0.5;
const CAP_WIDTH = WIDTH + 1;

// The faces of a block, each with its axis (0 x, 1 y, 2 z) and whether it is on the far side along it.
const FACES = {
  down: [1, false], up: [1, true], north: [2, false], south: [2, true], west: [0, false], east: [0, true],
};

/**
 * Where a bar spans along an axis, in pixels: across its thickness against the face it lies on, from the middle out to
 * the edge it runs toward, or across its width (as StripShapes.span).
 */
function span(axis, face, edge) {
  const [faceAxis, faceFar] = FACES[face];
  const [edgeAxis, edgeFar] = FACES[edge];
  if (axis === faceAxis) {
    return faceFar ? [16 - THICKNESS, 16] : [0, THICKNESS];
  }
  if (axis === edgeAxis) {
    return edgeFar ? [8 - WIDTH / 2, 16] : [0, 8 + WIDTH / 2];
  }
  return [8 - WIDTH / 2, 8 + WIDTH / 2];
}

/** Where the bit that fills a corner past a bar's edge spans along an axis: outside its block, beyond the edge. */
function cornerSpan(axis, face, edge) {
  const [edgeAxis, edgeFar] = FACES[edge];
  if (axis === edgeAxis) {
    return edgeFar ? [16, 16 + THICKNESS] : [-THICKNESS, 0];
  }
  return span(axis, face, edge);
}

/** Where the cap at a cut end spans along an axis: against the face, at the very end, a little wider than the bar. */
function capSpan(axis, face, edge) {
  const [faceAxis, faceFar] = FACES[face];
  const [edgeAxis, edgeFar] = FACES[edge];
  if (axis === faceAxis) {
    return faceFar ? [16 - CAP_THICKNESS, 16] : [0, CAP_THICKNESS];
  }
  if (axis === edgeAxis) {
    return edgeFar ? [16 - CAP_LENGTH, 16] : [0, CAP_LENGTH];
  }
  return [8 - CAP_WIDTH / 2, 8 + CAP_WIDTH / 2];
}

/** A box from its spans along each axis. */
function box(spanOf, face, edge) {
  const spans = [0, 1, 2].map((axis) => spanOf(axis, face, edge));
  return { from: spans.map(([low]) => low), to: spans.map(([, high]) => high) };
}

// Where on the texture a bar's faces are drawn from, the diffuser's bright middle, so bars meeting at a block's middle
// or round a corner show as one line of light; and a cap's, the pale channel along the texture's edge.
const STRIP_UV = [8, 7, 9, 9];
const CHANNEL_UV = [0, 0, 2, 1];

/** How a bar looks: the diffuser's middle, tinted for the strip's colour, unshaded, glowing as the format lets it. */
const lit = (glow) => ({ uv: STRIP_UV, tinted: true, element: { shade: false, ...glow } });
/** How a cap looks: the plain channel, untinted and unlit, shaded as any block is. */
const CAPPED = { uv: CHANNEL_UV, tinted: false, element: {} };

/**
 * A box with the strip's texture on every face, as it looks; the face against what holds it, where it lies on one, is
 * left out when that is solid.
 */
function element({ from, to }, face, look) {
  const faces = {};
  for (const side of Object.keys(FACES)) {
    const tint = look.tinted ? { tintindex: 0 } : {};
    faces[side] = { texture: "#strip", uv: look.uv, ...tint, ...(side === face ? { cullface: face } : {}) };
  }
  return { from, to, ...look.element, faces };
}

/** A path's bars: out to each end from the middle of its face, and on two faces to the edge they share as well. */
function arms([first, second]) {
  if (first.face === second.face) {
    return [[first.face, first.edge], [first.face, second.edge]];
  }
  return [[first.face, first.edge], [first.face, second.face], [second.face, first.face], [second.face, second.edge]];
}

// What each kind of end draws past the end of its bar: nothing when plain; when round, the bit filling the corner round
// the outside of a block, lit as the bar is; when cut, the cap.
const PAST_ENDS = {
  plain: () => [],
  round: (face, edge, glow) => [element(box(cornerSpan, face, edge), null, lit(glow))],
  cut: (face, edge) => [element(box(capSpan, face, edge), face, CAPPED)],
};
/** Each pair of kinds a strip's ends can be, its first end's first, as its block state keeps them. */
const KIND_PAIRS = Object.keys(PAST_ENDS).flatMap((first) => Object.keys(PAST_ENDS).map((second) => [first, second]));

/**
 * The blockstate: one model for each path with each pair of end kinds, which every state of it shares whatever else
 * it keeps (under water or not, its glow). A model of its own for each way it lies, rather than parts picked by
 * conditions, since the game bakes a block's parts again for each of its states, conditions and all: for the strip's
 * thousands of states, hundreds of megabytes on 1.21.1.
 */
function blockstate(modId) {
  const variants = PATHS.flatMap((ends, number) => KIND_PAIRS.map(([first, second]) => [
    `path=${number},first_end=${first},second_end=${second}`, { model: stripModelName(modId, number, first, second) },
  ]));
  return { variants: Object.fromEntries(variants) };
}

/** The name of the model of a strip lying along a path, its ends of the kinds given. */
function stripModelName(modId, number, first, second) {
  return `${modId}:block/led_strip/${number}_${first}_${second}`;
}

/** The model of a strip lying along a path: its bars, and past each end what the end's kind draws there. */
function stripModel(modId, ends, kinds, glow) {
  const bars = arms(ends).map(([face, edge]) => element(box(span, face, edge), face, lit(glow)));
  const past = ends.flatMap(({ face, edge }, which) => PAST_ENDS[kinds[which]](face, edge, glow));
  const strip = `${modId}:block/led_strip`;
  return { ambientocclusion: false, textures: { strip, particle: strip }, elements: [...bars, ...past] };
}

// The block texture's pale channel along its edges, and how bright its milky diffuser is at its edges and how much
// brighter at its middle, as Skyliners' LED strip has them.
const CHANNEL = [0xc8, 0xcc, 0xd2, 255];
const DIFFUSER_EDGE = 0xd8;
const DIFFUSER_RISE = 0x27;
// How bright the diffuser is between two LEDs, against over one.
const BETWEEN_LEDS = 0.94;

/**
 * The block texture, Skyliners' LED strip's: a milky diffuser over a row of LEDs, white so that the strip's tint gives
 * it its colour, a little brighter over each LED, in a pale channel along its edges. Its models show the bright middle.
 */
function blockTexture() {
  return png(16, 16, (x, y) => {
    if (y === 0 || y === 15) {
      return CHANNEL;
    }
    const middle = 1 - Math.abs(y - 7.5) / 8;
    const led = x % 2 === 0 ? 1 : BETWEEN_LEDS;
    const value = Math.round(DIFFUSER_EDGE + DIFFUSER_RISE * middle * led);
    return [value, value, value, 255];
  });
}

// The item texture's dark casing, and how bright every other light is against those in its colour.
const ITEM_CASING = [0x15, 0x17, 0x1c, 255];
const DIMMER_LIGHT = 0.75;
const CLEAR = [0, 0, 0, 0];

/**
 * An item's texture, as Skyliners draws its strip's: a bar of little lights in its colour (six hex digits) across the
 * middle, in a dark casing.
 */
function itemTexture(hex) {
  const colour = [0, 2, 4].map((at) => parseInt(hex.slice(at, at + 2), 16));
  return png(16, 16, (x, y) => {
    if (y < 6 || y > 9) {
      return CLEAR;
    }
    if (y === 6 || y === 9) {
      return ITEM_CASING;
    }
    const light = x % 2 === 0 ? colour : colour.map((value) => Math.round(value * DIMMER_LIGHT));
    return [...light, 255];
  });
}

/** One strip back when it breaks, unless an explosion destroys it; the block gives it the strip's colour. */
function lootTable(modId) {
  const entries = [{ type: "minecraft:item", name: `${modId}:led_strip` }];
  const conditions = [{ condition: "minecraft:survives_explosion" }];
  return { type: "minecraft:block", pools: [{ rolls: 1, entries, conditions }] };
}

/** Writes the strip's resources for a data format. */
export function stripResources(out) {
  const { modId, format } = out;
  out.json("main", `assets/${modId}/blockstates/led_strip.json`, blockstate(modId));
  PATHS.forEach((ends, number) => KIND_PAIRS.forEach((kinds) => out.json("main",
    `assets/${modId}/models/block/led_strip/${number}_${kinds.join("_")}.json`,
    stripModel(modId, ends, kinds, format.glow))));
  stripColours().forEach((colour) => colourItem(out, colour));
  out.write("main", `assets/${modId}/textures/block/led_strip.png`, blockTexture());
  out.json("main", `data/${modId}/${format.lootTables}/blocks/led_strip.json`, lootTable(modId));
  // Blocks that hold a strip on any face though none is sturdy: none of its own, for packs to add to.
  out.json("main", `data/${modId}/${format.blockTags}/holds_strips.json`, { values: [] });
  // Create's schematicannon keeps the block entity data of these, so a strip printed keeps its colour.
  out.json("main", `data/create/${format.blockTags}/safe_nbt.json`, { values: [`${modId}:led_strip`] });
  // Create sets these down after every other block where a contraption stops, so a strip finds what holds it there.
  out.json("main", `data/create/${format.blockTags}/brittle.json`, { values: [`${modId}:led_strip`] });
  out.lang({ [`block.${modId}.led_strip`]: "LED Strip" });
  stripRecipes(out);
}

// What a strip is made of, as its recipe lays them out (docs/plan.md 6): glass panes over a copper ingot, redstone
// dust and something that glows, which needs no trip to the Nether; and how many strips it makes, and dyed strips
// round a dye.
const STRIP_PATTERN = ["GGG", "CRS"];
const STRIP_KEY = { G: "minecraft:glass_pane", C: "minecraft:copper_ingot", R: "minecraft:redstone" };
const STRIPS_MADE = 12;
const DYED_MADE = 8;
// What glows enough to light a strip, for packs to add to.
const GLOW_SOURCES = ["minecraft:glow_lichen", "minecraft:glow_ink_sac", "minecraft:glowstone_dust"];

/**
 * The strip's recipes: twelve strips from glass, copper, redstone and a glow source, and eight strips of a colour from
 * eight strips round its dye, for every colour with a dye; and the tags they name: what glows, and every strip.
 */
function stripRecipes(out) {
  const { modId, format } = out;
  out.json("main", `data/${modId}/${format.itemTags}/glow_sources.json`, { values: GLOW_SOURCES });
  out.json("main", `data/${modId}/${format.itemTags}/strips.json`,
    { values: stripColours().map(({ item }) => `${modId}:${item}`) });
  out.shaped("led_strip", STRIP_PATTERN, { ...STRIP_KEY, S: `#${modId}:glow_sources` }, `${modId}:led_strip`,
    STRIPS_MADE);
  stripColours().filter(({ name }) => name !== "warm_white").forEach(({ name, item }) => out.shaped(`${item}_from_dye`,
    ["SSS", "SDS", "SSS"], { S: `#${modId}:strips`, D: `minecraft:${name}_dye` }, `${modId}:${item}`, DYED_MADE));
}

/** Writes the item of one of the strip's colours: its model, its definition where the format has them, its texture. */
function colourItem(out, { item, rgb, label }) {
  const { modId, format } = out;
  out.json("main", `assets/${modId}/models/item/${item}.json`,
    { parent: "minecraft:item/generated", textures: { layer0: `${modId}:item/${item}` } });
  if (format.itemDefinitions) {
    out.json("main", `assets/${modId}/items/${item}.json`,
      { model: { type: "minecraft:model", model: `${modId}:item/${item}` } });
  }
  out.write("main", `assets/${modId}/textures/item/${item}.png`, itemTexture(rgb));
  out.lang({ [`item.${modId}.${item}`]: label });
}

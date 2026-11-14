// The strip's resources: its blockstate, a bar, a corner and a cap model for each face and edge, an item for each of
// its colours, their textures, what it drops, its tags and its names. Its paths come from strip_paths.json, which Java
// writes and freezes (StripPath), so nothing here works them out again; its bars are drawn by the rule StripShapes
// makes them solid by. Its colours come from strip_colours.json, which the mod reads too (StripColours).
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

/** Every face and edge a bar can lie on and run toward: the four edges of each face. */
const FACE_EDGES = Object.keys(FACES).flatMap((face) => Object.keys(FACES)
  .filter((edge) => FACES[edge][0] !== FACES[face][0]).map((edge) => ({ face, edge })));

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
 * A model of one box with the strip's texture on every face, as it looks; the face against what holds it is left out
 * when that is solid.
 */
function boxModel(modId, { from, to }, face, look) {
  const faces = {};
  for (const side of Object.keys(FACES)) {
    const tint = look.tinted ? { tintindex: 0 } : {};
    faces[side] = { texture: "#strip", uv: look.uv, ...tint, ...(side === face ? { cullface: face } : {}) };
  }
  const strip = `${modId}:block/led_strip`;
  const elements = [{ from, to, ...look.element, faces }];
  return { ambientocclusion: false, textures: { strip, particle: strip }, elements };
}

/** The name of a model drawn for a face and edge. */
function modelName(modId, kind, face, edge) {
  return `${modId}:block/led_strip_${kind}_${face}_${edge}`;
}

/** A path's bars: out to each end from the middle of its face, and on two faces to the edge they share as well. */
function arms([first, second]) {
  if (first.face === second.face) {
    return [[first.face, first.edge], [first.face, second.edge]];
  }
  return [[first.face, first.edge], [first.face, second.face], [second.face, first.face], [second.face, second.edge]];
}

// The kinds of end that draw a model past it, and the model each draws: a round end fills the corner round the outside
// of a block, and a cut end is capped. And the block state property each end's kind is kept in, first end first.
const END_MODELS = [["round", "corner"], ["cut", "cap"]];
const END_PROPERTIES = ["first_end", "second_end"];

/** The blockstate: each path's bars, then the corner or cap past each of its ends whose kind draws one. */
function blockstate(modId) {
  return { multipart: PATHS.flatMap((ends, number) => pathParts(modId, String(number), ends)) };
}

/** A path's parts of the blockstate: its bars, whatever its ends, then each end's corner and cap, by the end's kind. */
function pathParts(modId, path, ends) {
  const bars = arms(ends).map(([face, edge]) => ({
    when: { path }, apply: { model: modelName(modId, "bar", face, edge) },
  }));
  const pastEnds = END_MODELS.flatMap(([kind, model]) => ends.map(({ face, edge }, which) => ({
    when: { path, [END_PROPERTIES[which]]: kind },
    apply: { model: modelName(modId, model, face, edge) },
  })));
  return [...bars, ...pastEnds];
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
  for (const { face, edge } of FACE_EDGES) {
    out.json("main", `assets/${modId}/models/block/led_strip_bar_${face}_${edge}.json`,
      boxModel(modId, box(span, face, edge), face, lit(format.glow)));
    out.json("main", `assets/${modId}/models/block/led_strip_corner_${face}_${edge}.json`,
      boxModel(modId, box(cornerSpan, face, edge), null, lit(format.glow)));
    out.json("main", `assets/${modId}/models/block/led_strip_cap_${face}_${edge}.json`,
      boxModel(modId, box(capSpan, face, edge), face, CAPPED));
  }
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

// The strip's resources: its blockstate, a bar and a corner model for each face and edge, its item's model, their
// textures, what it drops and its name. Its paths come from strip_paths.json, which Java writes and freezes
// (StripPath), so nothing here works them out again; its bars are drawn by the rule StripShapes makes them solid by.
import { png } from "./encoding.mjs";
import { stripPaths } from "../nodes.mjs";

/** Every path, by its number: its two ends, each the face it lies on and the edge it leaves that face by. */
const PATHS = stripPaths().map((path) => path.split(" ").map((end) => {
  const [face, edge] = end.split(":");
  return { face, edge };
}));

// How thick a bar is, out from the face it lies on, and how wide, in pixels, as StripShapes makes it solid.
const THICKNESS = 1;
const WIDTH = 2;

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

/** A box from its spans along each axis. */
function box(spanOf, face, edge) {
  const spans = [0, 1, 2].map((axis) => spanOf(axis, face, edge));
  return { from: spans.map(([low]) => low), to: spans.map(([, high]) => high) };
}

// Where on the texture every face of a bar is drawn from: the diffuser's bright middle, so bars meeting at a block's
// middle or round a corner show as one line of light.
const STRIP_UV = [8, 7, 9, 9];

/**
 * A model of one glowing box, unshaded and lit as the format lets it, every face the texture's bright middle, tinted
 * for the strip's colour; the face against what holds it is left out when that is solid.
 */
function boxModel(modId, glow, { from, to }, face) {
  const faces = {};
  for (const side of Object.keys(FACES)) {
    faces[side] = { texture: "#strip", uv: STRIP_UV, tintindex: 0, ...(side === face ? { cullface: face } : {}) };
  }
  const strip = `${modId}:block/led_strip`;
  return {
    ambientocclusion: false,
    textures: { strip, particle: strip },
    elements: [{ from, to, shade: false, ...glow, faces }],
  };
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

/** The blockstate: each path's bars, and the corner past each end it fills round the outside of a block. */
function blockstate(modId) {
  const multipart = [];
  PATHS.forEach((ends, number) => {
    const path = String(number);
    for (const [face, edge] of arms(ends)) {
      multipart.push({ when: { path }, apply: { model: modelName(modId, "bar", face, edge) } });
    }
    ends.forEach(({ face, edge }, which) => multipart.push({
      when: { path, [which === 0 ? "wrap_first" : "wrap_second"]: "true" },
      apply: { model: modelName(modId, "corner", face, edge) },
    }));
  });
  return { multipart };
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

// The item texture's dark casing, its warm white lights, and how bright every other light is against them.
const ITEM_CASING = [0x15, 0x17, 0x1c, 255];
const WARM_WHITE = [0xff, 0xe8, 0xc0];
const DIMMER_LIGHT = 0.75;
const CLEAR = [0, 0, 0, 0];

/** The item texture, as Skyliners draws its strip's: a bar of little lights across the middle in a dark casing. */
function itemTexture(colour) {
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

/** One strip back when it breaks, unless an explosion destroys it. */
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
      boxModel(modId, format.glow, box(span, face, edge), face));
    out.json("main", `assets/${modId}/models/block/led_strip_corner_${face}_${edge}.json`,
      boxModel(modId, format.glow, box(cornerSpan, face, edge), null));
  }
  out.json("main", `assets/${modId}/models/item/led_strip.json`,
    { parent: "minecraft:item/generated", textures: { layer0: `${modId}:item/led_strip` } });
  if (format.itemDefinitions) {
    out.json("main", `assets/${modId}/items/led_strip.json`,
      { model: { type: "minecraft:model", model: `${modId}:item/led_strip` } });
  }
  out.write("main", `assets/${modId}/textures/block/led_strip.png`, blockTexture());
  out.write("main", `assets/${modId}/textures/item/led_strip.png`, itemTexture(WARM_WHITE));
  out.json("main", `data/${modId}/${format.lootTables}/blocks/led_strip.json`, lootTable(modId));
  // Blocks that hold a strip on any face though none is sturdy: none of its own, for packs to add to.
  out.json("main", `data/${modId}/${format.blockTags}/holds_strips.json`, { values: [] });
  out.lang({ [`block.${modId}.led_strip`]: "LED Strip", [`item.${modId}.led_strip`]: "LED Strip" });
}

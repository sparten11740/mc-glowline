// The strip's resources: its blockstate and a model for each way it can lie (each path with each pair of end kinds), an
// item for each of its colours, their textures, what it drops, its tags and its names; and the same for the corner
// strip, tucked into an edge where two faces meet, which the strip's items lay and which has none of its own, and for
// the junction, a T or a cross a strip becomes where a strip laid by hand meets its side, which has none either. Their
// paths come from strip_paths.json, corner_paths.json and junction_shapes.json, which Java writes and freezes
// (StripPath, CornerPath, JunctionShape), so nothing here works them out again; their bars are drawn by the rules
// StripShapes and CornerShapes make them solid by.
// Its colours come from strip_colours.json, which the mod reads too (StripColours).
import { png } from "./encoding.mjs";
import { cornerPaths, junctionShapes, stripColours, stripPaths } from "../nodes.mjs";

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

/** A box from its spans along each axis, each as a span's rule finds it for that axis and the rest given. */
function box(spanOf, ...lying) {
  const spans = [0, 1, 2].map((axis) => spanOf(axis, ...lying));
  return { from: spans.map(([low]) => low), to: spans.map(([, high]) => high) };
}

// Where on the texture a bar's faces are drawn from, the diffuser's bright middle, so bars meeting at a block's middle
// or round a corner show as one line of light; and a cap's, the pale channel along the texture's edge.
const STRIP_UV = [8, 7, 9, 9];
const CHANNEL_UV = [0, 0, 2, 1];

/** How a bar's elements are lit in a format: unshaded, and glowing as the format lets them. */
const barLighting = (format) => ({ ...format.unshaded, ...format.glow });
/** How a bar looks: the diffuser's middle, tinted for the strip's colour, lit as barLighting says. */
const lit = (lighting) => ({ uv: STRIP_UV, tinted: true, element: lighting });
/** How a cap looks: the plain channel, untinted and unlit, shaded as any block is. */
const CAPPED = { uv: CHANNEL_UV, tinted: false, element: {} };

/**
 * A box with the strip's texture on every face, as it looks; each face against what holds it, of those it lies
 * against, left out when that is solid.
 */
function element({ from, to }, against, look) {
  const faces = {};
  for (const side of Object.keys(FACES)) {
    const tint = look.tinted ? { tintindex: 0 } : {};
    faces[side] = { texture: "#strip", uv: look.uv, ...tint, ...(against.includes(side) ? { cullface: side } : {}) };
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
  round: (face, edge, lighting) => [element(box(cornerSpan, face, edge), [], lit(lighting))],
  cut: (face, edge) => [element(box(capSpan, face, edge), [face], CAPPED)],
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
function stripModel(modId, ends, kinds, lighting) {
  const bars = arms(ends).map(([face, edge]) => element(box(span, face, edge), [face], lit(lighting)));
  const past = ends.flatMap(({ face, edge }, which) => PAST_ENDS[kinds[which]](face, edge, lighting));
  return modelOf(modId, [...bars, ...past]);
}

/** A model of the strip's elements, in its texture, with no ambient occlusion darkening its glow. */
function modelOf(modId, elements) {
  const strip = `${modId}:block/led_strip`;
  return { ambientocclusion: false, textures: { strip, particle: strip }, elements };
}

/**
 * A corner strip's end by the name corner_paths.json gives it ("up-north:west"): the two faces meeting at its edge,
 * and the side it leaves toward.
 */
function cornerEndNamed(name) {
  const [edge, toward] = name.split(":");
  return { faces: edge.split("-"), toward };
}

/** Every corner strip's path, by its number: its two ends. */
const CORNER_PATHS = cornerPaths().map((path) => path.split(" ").map(cornerEndNamed));

// Each side of a block, by the side across from it.
const OPPOSITE = { down: "up", up: "down", north: "south", south: "north", west: "east", east: "west" };
// How far a corner strip's bar stands out from each face meeting at its edge, in pixels, as CornerShapes outlines it,
// as wide as a strip's bar; and how far the cap at a cut end does, a little proud of the bar.
const CORNER_THICKNESS = WIDTH;
const CORNER_CAP_THICKNESS = CORNER_THICKNESS + 0.5;

/**
 * Where a box tucked into an edge spans along an axis, in pixels: so far out from each face meeting at the edge, or
 * else from the edge's middle out to its end toward a side (as CornerShapes.span).
 */
function edgeSpan(axis, faces, toward, thickness) {
  const face = faces.find((one) => FACES[one][0] === axis);
  if (face) {
    return FACES[face][1] ? [16 - thickness, 16] : [0, thickness];
  }
  return FACES[toward][1] ? [8 - CORNER_THICKNESS / 2, 16] : [0, 8 + CORNER_THICKNESS / 2];
}

/** Where a corner strip's bar spans along an axis. */
const cornerBarSpan = (axis, faces, toward) => edgeSpan(axis, faces, toward, CORNER_THICKNESS);

/** Where the cap at a corner strip's cut end spans along an axis: tucked into the edge, at the very end. */
function cornerCapSpan(axis, faces, toward) {
  if (faces.some((face) => FACES[face][0] === axis)) {
    return edgeSpan(axis, faces, toward, CORNER_CAP_THICKNESS);
  }
  return FACES[toward][1] ? [16 - CAP_LENGTH, 16] : [0, CAP_LENGTH];
}

/**
 * A corner strip's bars: out from the middle of each edge it lies along to each of that edge's ends, both ends of one
 * edge straight, and of two turning (as CornerPath.arms).
 */
function cornerArms(ends) {
  const arms = ends.flatMap(({ faces, toward }) => [toward, OPPOSITE[toward]].map((side) => ({ faces, toward: side })));
  const same = (one, other) => one.faces.join() === other.faces.join() && one.toward === other.toward;
  return arms.filter((arm, at) => arms.findIndex((other) => same(arm, other)) === at);
}

// What each kind of a corner strip's end draws past the end of its bar: nothing when plain; when cut, the cap. It is
// never round.
const CORNER_PAST_ENDS = {
  plain: () => [],
  cut: (faces, toward) => [element(box(cornerCapSpan, faces, toward), faces, CAPPED)],
};
/** Each pair of kinds a corner strip's ends can be, its first end's first, as its block state keeps them. */
const CORNER_KIND_PAIRS = Object.keys(CORNER_PAST_ENDS)
  .flatMap((first) => Object.keys(CORNER_PAST_ENDS).map((second) => [first, second]));

/** The corner strip's blockstate: one model for each path with each pair of end kinds, as the strip's. */
function cornerBlockstate(modId) {
  const variants = CORNER_PATHS.flatMap((ends, number) => CORNER_KIND_PAIRS.map(([first, second]) => [
    `path=${number},first_end=${first},second_end=${second}`,
    { model: `${modId}:block/corner_led_strip/${number}_${first}_${second}` },
  ]));
  return { variants: Object.fromEntries(variants) };
}

/**
 * The model of a corner strip lying along a path: a square bar tucked into each edge it lies along, lit as a strip's
 * bars are, its faces against the faces holding it left out where those are solid; and past each end what the end's
 * kind draws there.
 */
function cornerModel(modId, ends, kinds, lighting) {
  const bars = cornerArms(ends).map(({ faces, toward }) => element(box(cornerBarSpan, faces, toward), faces,
    lit(lighting)));
  const past = ends.flatMap(({ faces, toward }, which) => CORNER_PAST_ENDS[kinds[which]](faces, toward));
  return modelOf(modId, [...bars, ...past]);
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

// The dark plastic of a strip's channel on its item's texture, which the panel's casing shares, and its edge turned to
// the light.
export const CASING = [0x15, 0x17, 0x1c, 255];
const CASING_LIT = [0x2a, 0x2e, 0x36, 255];
const CLEAR = [0, 0, 0, 0];
const WHITE = [255, 255, 255];
// Where the item's strip runs, corner to corner as the game draws its rods, in pixels from the top left: from its
// bottom left end to its top right one.
const ICON_FROM = [2.5, 13.5];
const ICON_TO = [13.5, 2.5];
// The strip's widths out from its middle line, in pixels: its lit chips, its casing, and the glow round it.
const ICON_CHIPS = 0.75;
const ICON_CASING = 1.55;
const ICON_GLOW = 2.6;
// How far apart its chips are along it, in pixels, and how much of that each chip fills.
const CHIP_EVERY = 2.2;
const CHIP_SHARE = 0.55;
// How far each chip's lit face, its top left catching the light, its glow and the gap between chips go toward white,
// toward the casing, or show through, as shares (the glow's from its edge to the casing's).
const CHIP_SHINE = 0.45;
const CHIP_FACE = 0.12;
const BETWEEN_CHIPS = 0.45;
const GLOW_INNER = 150;
const GLOW_OUTER = 30;
// The spark at the strip's top right end, from its middle out, as pixels and how opaque, and how white it is.
const SPARK = [[14, 1, 255], [13, 1, 150], [15, 1, 150], [14, 0, 150], [14, 2, 150]];
const SPARK_WHITE = 0.75;

/** A colour (red, green, blue) so far toward another, as a share. */
function mix(from, to, share) {
  return from.map((value, at) => Math.round(value * (1 - share) + to[at] * share));
}

/** A pixel (red, green, blue, alpha) laid over another, as paint over paint. */
function over(under, top) {
  const [alpha, underAlpha] = [top[3] / 255, under[3] / 255];
  const outAlpha = alpha + underAlpha * (1 - alpha);
  if (outAlpha === 0) {
    return CLEAR;
  }
  const rgb = [0, 1, 2].map((at) => Math.round((top[at] * alpha + under[at] * underAlpha * (1 - alpha)) / outAlpha));
  return [...rgb, Math.round(outAlpha * 255)];
}

/**
 * A pixel of the item's strip so far across its middle line (negative toward its top left) and so far along it from
 * its first end, both in pixels, in its colour: a chip or the gap between, the casing, the glow, or nothing.
 */
function iconStrip(across, along, length, colour) {
  const out = Math.abs(across);
  if (along < -0.6 || along > length + 0.6 || out >= ICON_GLOW) {
    return CLEAR;
  }
  if (out < ICON_CHIPS) {
    const chip = ((along % CHIP_EVERY) + CHIP_EVERY) % CHIP_EVERY < CHIP_EVERY * CHIP_SHARE;
    const face = chip ? mix(colour, WHITE, across < -0.2 ? CHIP_SHINE : CHIP_FACE)
      : mix(colour, CASING, BETWEEN_CHIPS);
    return [...face, 255];
  }
  if (out < ICON_CASING) {
    return across < 0 ? CASING_LIT : CASING;
  }
  return [...colour, Math.round(GLOW_INNER * (1 - (out - ICON_CASING) / (ICON_GLOW - ICON_CASING)) + GLOW_OUTER)];
}

/** A colour's red, green and blue, from its six hex digits, as the strip colours' table gives it. */
export function channels(hex) {
  return [0, 2, 4].map((at) => parseInt(hex.slice(at, at + 2), 16));
}

/**
 * An item's texture: the strip corner to corner, its chips lit in its colour (six hex digits), a soft glow of it round
 * the strip and a spark at its top right end, so a strip in an inventory looks lit.
 */
function itemTexture(hex) {
  const colour = channels(hex);
  const length = Math.hypot(ICON_TO[0] - ICON_FROM[0], ICON_TO[1] - ICON_FROM[1]);
  const [alongX, alongY] = [(ICON_TO[0] - ICON_FROM[0]) / length, (ICON_TO[1] - ICON_FROM[1]) / length];
  return png(16, 16, (x, y) => {
    const [fromX, fromY] = [x + 0.5 - ICON_FROM[0], y + 0.5 - ICON_FROM[1]];
    const strip = iconStrip(fromY * alongX - fromX * alongY, fromX * alongX + fromY * alongY, length, colour);
    const spark = SPARK.find(([sparkX, sparkY]) => sparkX === x && sparkY === y);
    return spark ? over(strip, [...mix(colour, WHITE, SPARK_WHITE), spark[2]]) : strip;
  });
}

/** Every junction shape, by its number: its arms' ends, three or four on one face. */
const JUNCTION_SHAPES = junctionShapes().map((shape) => shape.split(" ").map(endNamed));

/** The junction's blockstate: one model for each shape, which every state of it shares, as the strip's. */
function junctionBlockstate(modId) {
  const variants = JUNCTION_SHAPES.map((ends, number) => [
    `shape=${number}`, { model: `${modId}:block/led_strip_junction/${number}` },
  ]);
  return { variants: Object.fromEntries(variants) };
}

/** The model of a junction of a shape: a strip's bar out from its face's middle to each of its arms' edges. */
function junctionModel(modId, ends, lighting) {
  return modelOf(modId, ends.map(({ face, edge }) => element(box(span, face, edge), [face], lit(lighting))));
}

/**
 * One strip back when a strip, a corner strip or a junction breaks, unless an explosion destroys it; the block gives it
 * the strip's colour.
 */
function lootTable({ modId, format }) {
  const entries = [{ type: "minecraft:item", name: `${modId}:led_strip` }];
  return { type: "minecraft:block", pools: [{ rolls: 1, entries, ...format.when([["survivesExplosion"]]) }] };
}

/** Writes the strip's resources for a data format. */
export function stripResources(out) {
  const { modId, format } = out;
  out.json("main", `assets/${modId}/blockstates/led_strip.json`, blockstate(modId));
  PATHS.forEach((ends, number) => KIND_PAIRS.forEach((kinds) => out.json("main",
    `assets/${modId}/models/block/led_strip/${number}_${kinds.join("_")}.json`,
    stripModel(modId, ends, kinds, barLighting(format)))));
  stripColours().forEach((colour) => colourItem(out, colour));
  out.write("main", `assets/${modId}/textures/block/led_strip.png`, blockTexture());
  out.json("main", `data/${modId}/${format.lootTables}/blocks/led_strip.json`, lootTable(out));
  // Blocks that hold a strip on any face though none is sturdy: none of its own, for packs to add to.
  out.json("main", `data/${modId}/${format.blockTags}/holds_strips.json`, { values: [] });
  out.lang({ [`block.${modId}.led_strip`]: "LED Strip" });
  cornerResources(out);
  junctionResources(out);
  stripRecipes(out);
}

/**
 * Writes the junction's resources for a data format: its blockstate and models, what it drops (a strip, as one strip
 * became it), and its name, its own so a player looking at one (with Jade) sees what kind it is.
 */
function junctionResources(out) {
  const { modId, format } = out;
  out.json("main", `assets/${modId}/blockstates/led_strip_junction.json`, junctionBlockstate(modId));
  JUNCTION_SHAPES.forEach((ends, number) => out.json("main",
    `assets/${modId}/models/block/led_strip_junction/${number}.json`, junctionModel(modId, ends, barLighting(format))));
  out.json("main", `data/${modId}/${format.lootTables}/blocks/led_strip_junction.json`, lootTable(out));
  out.lang({ [`block.${modId}.led_strip_junction`]: "LED Strip Junction" });
}

/**
 * Writes the corner strip's resources for a data format: its blockstate and models, what it drops (a strip, as the
 * strip's items lay it), and its name, its own so a player looking at one (with Jade) sees what kind it is.
 */
function cornerResources(out) {
  const { modId, format } = out;
  out.json("main", `assets/${modId}/blockstates/corner_led_strip.json`, cornerBlockstate(modId));
  CORNER_PATHS.forEach((ends, number) => CORNER_KIND_PAIRS.forEach((kinds) => out.json("main",
    `assets/${modId}/models/block/corner_led_strip/${number}_${kinds.join("_")}.json`,
    cornerModel(modId, ends, kinds, barLighting(format)))));
  out.json("main", `data/${modId}/${format.lootTables}/blocks/corner_led_strip.json`, lootTable(out));
  out.lang({ [`block.${modId}.corner_led_strip`]: "Corner LED Strip" });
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
    ["SSS", "SDS", "SSS"], { S: `#${modId}:strips`, D: format.dye(name) }, `${modId}:${item}`, DYED_MADE));
}

/** Writes the item of one of the strip's colours: its model, its definition where the format has them, its texture. */
function colourItem(out, { item, rgb, label }) {
  out.item(item, itemTexture(rgb));
  out.lang({ [`item.${out.modId}.${item}`]: label });
}

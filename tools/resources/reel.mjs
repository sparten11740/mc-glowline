// The light reel's resources (docs/plan.md 6): its item, drawn as a coil of lit strip in every colour round a copper
// hub with its end unrolling, which Glowline's creative tab shows as its icon; its recipe and its name.
import { png } from "./encoding.mjs";
import { CASING } from "./strip.mjs";

const CLEAR = [0, 0, 0, 0];
const WHITE = [255, 255, 255];
const CASING_LIT = [0x2a, 0x2e, 0x36];
const COPPER = [0xc1, 0x6f, 0x4a];
// The item's size in pixels, finer than the game's own items so the coil reads smoothly, and how many points across
// each pixel is worked out from, so its edges blend rather than step.
const SIZE = 32;
const POINTS = 8;
// The coil's middle, in pixels from the top left, and how far out from it each part reaches: the hub's hole, the
// copper hub, its dark collar, the wound strip (so many turns, each a strip wide) and the coil's rim.
const MIDDLE = [18, 13];
const HOLE = 1.6;
const HUB = 3.6;
const COLLAR = 4.4;
const TURNS = 3;
const STRIP_WIDE = 2.6;
const RIM = 1;
// The strip's end, from where it leaves the coil's bottom to its tip at the bottom left, in pixels.
const TAIL_FROM = [17.5, 25];
const TAIL_TO = [3, 29];
// The strip's parts across it, as shares of its width out from its middle line: its lit chips and its casing; how far
// apart its chips are along it, in pixels, and how much of that each fills; how far round the rainbow a pixel along it
// goes, as one turn of colours in so many pixels; and how pale and how bright its colours are.
const CHIPS = 0.42;
const STRIP_CASING = 0.85;
const CHIP_EVERY = 2.4;
const CHIP_SHARE = 0.55;
const RAINBOW_PIXELS = 46;
const SATURATION = 0.78;
// How far a chip's face, its edge turned to the light and the gap between chips go toward white or the casing.
const CHIP_SHINE = 0.5;
const CHIP_FACE = 0.15;
const BETWEEN_CHIPS = 0.5;
const HUB_SHINE = 0.25;
const RIM_SHINE = 0.08;
// The glow round the coil: how far it spreads past the rim, in pixels, how strong it is at the rim, and how pale.
const GLOW_SPREAD = 3;
const GLOW_STRENGTH = 120;
const GLOW_SATURATION = 0.7;
// The spark on the coil's top left, as pixels and how opaque, and how white it is.
const SPARK = [[9, 5, 255], [8, 5, 140], [10, 5, 140], [9, 4, 140], [9, 6, 140]];

/** A colour (red, green, blue) so far toward another, as a share. */
function mix(from, to, share) {
  return from.map((value, at) => Math.round(value * (1 - share) + to[at] * share));
}

/** A colour of the rainbow, so far round it (0 to 1), so pale, at full brightness. */
function hue(round, saturation) {
  const sector = (round % 1) * 6;
  const fall = sector - Math.floor(sector);
  const [full, low, falling, rising] = [255, 255 * (1 - saturation), 255 * (1 - saturation * fall),
    255 * (1 - saturation * (1 - fall))];
  const sectors = [[full, rising, low], [falling, full, low], [low, full, rising], [low, falling, full],
    [rising, low, full], [full, low, falling]];
  return sectors[Math.floor(sector) % 6].map(Math.round);
}

/** A pixel (red, green, blue, alpha) laid over another, as paint over paint. */
function over(under, top) {
  const [alpha, underAlpha] = [top[3] / 255, under[3] / 255];
  const outAlpha = alpha + underAlpha * (1 - alpha);
  if (outAlpha === 0) {
    return CLEAR;
  }
  const rgb = [0, 1, 2].map((at) => (top[at] * alpha + under[at] * underAlpha * (1 - alpha)) / outAlpha);
  return [...rgb, outAlpha * 255];
}

/**
 * A point of lit strip so far across its middle line (negative toward its top left) and so far along it, both in
 * pixels, its chips in the rainbow's colour there: a chip, the gap between, the casing, or nothing.
 */
function strip(across, along) {
  const out = Math.abs(across) / STRIP_WIDE;
  if (along < 0 || out >= STRIP_CASING) {
    return CLEAR;
  }
  if (out >= CHIPS) {
    return [...(across < 0 ? CASING_LIT : CASING.slice(0, 3)), 255];
  }
  const colour = hue(along / RAINBOW_PIXELS, SATURATION);
  const chip = along % CHIP_EVERY < CHIP_EVERY * CHIP_SHARE;
  const face = chip ? mix(colour, WHITE, across < -STRIP_WIDE * 0.12 ? CHIP_SHINE : CHIP_FACE)
    : mix(colour, CASING, BETWEEN_CHIPS);
  return [...face, 255];
}

/**
 * The coil at a point so far from its middle and so far round it, the hub's top left half turned to the light: the
 * hub, its collar, the wound strip, the rim.
 */
function coil(distance, angle, lit) {
  const wound = COLLAR + TURNS * STRIP_WIDE;
  if (distance < HOLE || distance >= wound + RIM) {
    return CLEAR;
  }
  if (distance < HUB) {
    return [...mix(COPPER, WHITE, lit ? HUB_SHINE : 0), 255];
  }
  if (distance < COLLAR) {
    return CASING;
  }
  if (distance >= wound) {
    return [...mix(CASING_LIT, WHITE, RIM_SHINE), 255];
  }
  const turn = Math.floor((distance - COLLAR) / STRIP_WIDE);
  const across = distance - COLLAR - (turn + 0.5) * STRIP_WIDE;
  return strip(across, (angle + Math.PI) * (COLLAR + (turn + 0.5) * STRIP_WIDE));
}

/** The strip's end unrolling at a point, from the coil's bottom to its tip. */
function tail(x, y) {
  const length = Math.hypot(TAIL_TO[0] - TAIL_FROM[0], TAIL_TO[1] - TAIL_FROM[1]);
  const [alongX, alongY] = [(TAIL_TO[0] - TAIL_FROM[0]) / length, (TAIL_TO[1] - TAIL_FROM[1]) / length];
  const [fromX, fromY] = [x - TAIL_FROM[0], y - TAIL_FROM[1]];
  const along = fromX * alongX + fromY * alongY;
  return along > length ? CLEAR : strip(fromY * alongX - fromX * alongY, along);
}

/** The glow round the coil at a point so far from its middle and so far round it, in the rainbow's colour there. */
function glow(distance, angle) {
  const rim = COLLAR + TURNS * STRIP_WIDE + RIM / 2;
  const near = distance > rim - RIM / 2 ? Math.max(0, 1 - Math.abs(distance - rim) / GLOW_SPREAD) : 0;
  return [...hue((angle + Math.PI) / (2 * Math.PI), GLOW_SATURATION), GLOW_STRENGTH * near];
}

/** The reel at a point of the item, in pixels from its top left: the glow, the strip's end over it, the coil on top. */
function reelAt(x, y) {
  const [dx, dy] = [x - MIDDLE[0], y - MIDDLE[1]];
  const [distance, angle] = [Math.hypot(dx, dy), Math.atan2(dy, dx)];
  return over(over(glow(distance, angle), tail(x, y)), coil(distance, angle, dx + dy < 0));
}

/** A pixel of the item: the reel worked out at points across it and averaged, weighting each by its cover. */
function pixel(x, y) {
  const sum = [0, 0, 0, 0];
  for (let row = 0; row < POINTS; row++) {
    for (let column = 0; column < POINTS; column++) {
      const point = reelAt(x + (column + 0.5) / POINTS, y + (row + 0.5) / POINTS);
      [0, 1, 2].forEach((at) => { sum[at] += point[at] * point[3]; });
      sum[3] += point[3];
    }
  }
  if (sum[3] === 0) {
    return CLEAR;
  }
  return [...[0, 1, 2].map((at) => Math.round(sum[at] / sum[3])), Math.round(sum[3] / (POINTS * POINTS))];
}

/** The item's texture: the coil of lit strip in every colour, its end unrolling, with a white spark on its top left. */
function itemTexture() {
  return png(SIZE, SIZE, (x, y) => {
    const spark = SPARK.find(([sparkX, sparkY]) => sparkX === x && sparkY === y);
    const base = pixel(x, y);
    return spark ? over(base, [...WHITE, spark[2]]).map(Math.round) : base;
  });
}

// What a reel is made of: four sticks round a copper ingot, the spool and its axle, needing no trip to the Nether.
const REEL_PATTERN = [" S ", "SCS", " S "];
const REEL_KEY = { S: "minecraft:stick", C: "minecraft:copper_ingot" };

/** Writes the light reel's resources for a data format. */
export function reelResources(out) {
  out.item("light_reel", itemTexture());
  out.lang({ [`item.${out.modId}.light_reel`]: "Light Reel" });
  out.shaped("light_reel", REEL_PATTERN, REEL_KEY, `${out.modId}:light_reel`, 1);
}

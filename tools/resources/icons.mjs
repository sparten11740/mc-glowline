// The items' inventory icons, drawn by hand (Identity's renders, Jan's pick, 9 Dec 2026; docs/plan.md 2.4): a 32 px
// PNG in tools/resources/icons by each item's name, whose every pixel is solid or clear, as the game draws a strip's
// item in its block's cutout layer, where a pixel part see-through is drawn solid, so a soft glow drawn round an icon
// would come out a hard band. An icon held to less is refused, naming what is wrong with it.
import { readFileSync } from "node:fs";
import { inflateSync } from "node:zlib";

const ICONS = new URL("./icons/", import.meta.url);
/** The size every icon is drawn at, in pixels a side. */
const SIZE = 32;

/** An item's inventory icon, as its PNG holds it; refused if not 32 px square with every pixel solid or clear. */
export function icon(name) {
  const bytes = readFileSync(new URL(`${name}.png`, ICONS));
  const wrong = faults(bytes);
  if (wrong.length > 0) {
    throw new Error(`${name}'s icon must be ${SIZE} px square, each pixel solid or clear: ${wrong.join(" ")}`);
  }
  return bytes;
}

/** What is wrong with an icon: its size if not 32 px square, and each pixel part see-through, by where it is. */
export function faults(bytes) {
  const { width, height, rows } = alphas(bytes);
  const size = width === SIZE && height === SIZE ? [] : [`${width}x${height}`];
  const soft = rows.flatMap((row, y) => row.flatMap((alpha, x) => (alpha === 0 || alpha === 255 ? [] : [`${x},${y}`])));
  return [...size, ...soft];
}

/** A PNG's width, height and its pixels' alpha, row by row, as an 8-bit RGBA PNG with no interlacing holds them. */
function alphas(bytes) {
  const chunks = [];
  let header = null;
  for (let at = 8; at < bytes.length; at += 12 + bytes.readUInt32BE(at)) {
    const type = bytes.toString("ascii", at + 4, at + 8);
    const body = bytes.subarray(at + 8, at + 8 + bytes.readUInt32BE(at));
    header = type === "IHDR" ? body : header;
    chunks.push(...(type === "IDAT" ? [body] : []));
  }
  if (header.subarray(8, 13).compare(Buffer.of(8, 6, 0, 0, 0)) !== 0) {
    throw new Error("an icon must be an 8-bit RGBA PNG with no interlacing");
  }
  const width = header.readUInt32BE(0);
  const height = header.readUInt32BE(4);
  const raw = inflateSync(Buffer.concat(chunks));
  const stride = width * 4;
  const rows = [];
  let previous = Buffer.alloc(stride);
  for (let y = 0; y < height; y++) {
    const row = unfiltered(raw[y * (stride + 1)], raw.subarray(y * (stride + 1) + 1, (y + 1) * (stride + 1)), previous);
    rows.push([...Array(width).keys()].map((x) => row[x * 4 + 3]));
    previous = row;
  }
  return { width, height, rows };
}

/** One row's bytes with its PNG filter undone, by the row above it. */
function unfiltered(filter, line, above) {
  const row = Buffer.from(line);
  for (let i = 0; i < row.length; i++) {
    const left = i >= 4 ? row[i - 4] : 0;
    const up = above[i];
    const corner = i >= 4 ? above[i - 4] : 0;
    row[i] = (row[i] + [0, left, up, (left + up) >> 1, paeth(left, up, corner)][filter]) & 255;
  }
  return row;
}

/** The PNG Paeth predictor: whichever of left, up and corner is nearest their sum's guess. */
function paeth(left, up, corner) {
  const guess = left + up - corner;
  const [a, b, c] = [left, up, corner].map((value) => Math.abs(guess - value));
  return a <= b && a <= c ? left : b <= c ? up : corner;
}

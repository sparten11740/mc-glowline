// The binary files the generator writes, encoded by hand so they come out byte for byte the same from every machine
// and zlib build, as the check that rerunning the generator changes nothing needs: deflate streams are left
// uncompressed, in stored blocks, which every reader takes. Structures are gzipped named binary tags; textures are
// PNGs.
import { crc32 } from "node:zlib";

/** The most bytes a stored deflate block holds. */
const LARGEST_BLOCK = 0xffff;

/** Data as a deflate stream of stored blocks, uncompressed. */
function storedDeflate(data) {
  const blocks = [];
  for (let start = 0; start === 0 || start < data.length; start += LARGEST_BLOCK) {
    const chunk = data.subarray(start, start + LARGEST_BLOCK);
    const head = Buffer.alloc(5);
    head.writeUInt8(start + LARGEST_BLOCK >= data.length ? 1 : 0);
    head.writeUInt16LE(chunk.length, 1);
    head.writeUInt16LE(~chunk.length & 0xffff, 3);
    blocks.push(head, chunk);
  }
  return Buffer.concat(blocks);
}

/** Data gzipped, with no time and an unknown system in its header, so nothing in it depends on where it was written. */
function gzip(data) {
  const header = Buffer.of(0x1f, 0x8b, 8, 0, 0, 0, 0, 0, 0, 0xff);
  const trailer = Buffer.alloc(8);
  trailer.writeUInt32LE(crc32(data));
  trailer.writeUInt32LE(data.length, 4);
  return Buffer.concat([header, storedDeflate(data), trailer]);
}

/** Data as a zlib stream, as a PNG holds its pixels. */
function zlib(data) {
  let a = 1;
  let b = 0;
  for (const byte of data) {
    a = (a + byte) % 65521;
    b = (b + a) % 65521;
  }
  const checksum = Buffer.alloc(4);
  checksum.writeUInt32BE(((b << 16) | a) >>> 0);
  return Buffer.concat([Buffer.of(0x78, 0x01), storedDeflate(data), checksum]);
}

// --- Named binary tags, as Minecraft's structure files hold them -----------------------------------------------------

// The tag types used here, by their ids in the format.
const TAG_END = 0;
const TAG_INT = 3;
const TAG_LIST = 9;
const TAG_COMPOUND = 10;

export const nbtInt = (value) => ({ type: TAG_INT, value });
export const nbtList = (items) => ({ type: TAG_LIST, elementType: items.length ? items[0].type : TAG_END, items });
export const nbtCompound = (entries) => ({ type: TAG_COMPOUND, entries });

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

/** A compound as a gzipped named binary tag file, as Minecraft saves structures. */
export function nbtFile(root) {
  return gzip(Buffer.concat([Buffer.of(TAG_COMPOUND), nbtString(""), payload(root)]));
}

// --- PNG -------------------------------------------------------------------------------------------------------------

/** A PNG chunk: its length, type, data and the checksum over its type and data. */
function chunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length);
  const typed = Buffer.concat([Buffer.from(type, "ascii"), data]);
  const checksum = Buffer.alloc(4);
  checksum.writeUInt32BE(crc32(typed));
  return Buffer.concat([length, typed, checksum]);
}

/**
 * An image as a PNG of 8-bit red, green, blue and alpha.
 *
 * @param pixel the colour at a pixel, as [red, green, blue, alpha] from 0 to 255, counted from the top left
 */
export function png(width, height, pixel) {
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width);
  header.writeUInt32BE(height, 4);
  header.set([8, 6, 0, 0, 0], 8);
  const rows = [];
  for (let y = 0; y < height; y++) {
    const row = Buffer.alloc(1 + width * 4);
    for (let x = 0; x < width; x++) {
      row.set(pixel(x, y), 1 + x * 4);
    }
    rows.push(row);
  }
  const signature = Buffer.of(0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a);
  return Buffer.concat([signature, chunk("IHDR", header), chunk("IDAT", zlib(Buffer.concat(rows))),
    chunk("IEND", Buffer.alloc(0))]);
}

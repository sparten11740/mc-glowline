// The scenarios of laying strips (glowline/src/test/resources/scenarios, docs/plan.md 9) as a player plays them in the
// game, through Blockpilot, each on a site of its own: every step as the keys and clicks a player would use, and every
// expectation checked against the block the game shows afterwards. A strip is laid exactly as its step says, the face
// clicked, the point on it and the way the player looks alike. The player is put where their eye looks that way onto
// that point, within reach, standing clear of every block and seeing the point past every other, and a step that no
// player could play so is refused, to be written so one can. A strip laid is too thin to tell from here whether it
// stands in the way: Blockpilot clicks only what the player sees, and refuses a click a strip's bar hides. The unit
// tests (ScenarioTest) and the GameTests (ScenarioGameTest) play the same files.
import { readdirSync, readFileSync } from "node:fs";
import { join } from "node:path";
import { must, send, USE_DELAY } from "./blockpilot.mjs";
import { CORNER, cornerPaths, JUNCTION, junctionShapes, STRIP, stripPaths, TREE } from "./nodes.mjs";

const FOLDER = join(TREE, "src", "test", "resources", "scenarios");
// Each kind of strip a block may hold, by its block's id: the key a scenario's expectation names such a strip's path
// by, its paths by their numbers, and the property its block state keeps that number in.
const KINDS = {
  [STRIP]: { key: "path", paths: stripPaths(), property: "path" },
  [CORNER]: { key: "corner", paths: cornerPaths(), property: "path" },
  [JUNCTION]: { key: "junction", paths: junctionShapes(), property: "shape" },
};
// The hotbar slots the player holds a strip and shears in, as readyPlayer gives them.
const STRIP_SLOT = 0;
const SHEARS_SLOT = 1;
// Each face of a block, as the way out of it, one block long.
const FACES = {
  down: [0, -1, 0], up: [0, 1, 0], north: [0, 0, -1], south: [0, 0, 1], west: [-1, 0, 0], east: [1, 0, 0],
};
// The distances, in blocks, at which a player's eye may stand from the point they click, tried in turn: arm's length
// first, then nearer and farther, up to a little short of the five blocks a creative player reaches.
const DISTANCES = [3, 2.5, 3.5, 2, 4, 1.5, 4.5];
// A player's size, in blocks: their eye's height above their feet, standing (and flying, which they do here), how
// tall they are, and half how wide.
const EYE_HEIGHT = 1.62;
const HEIGHT = 1.8;
const HALF_WIDTH = 0.3;
// How finely the sight line from the eye to the point clicked is checked for blocks in the way, in blocks.
const SIGHT_STEP = 0.05;
// How far shears lean back over a strip from straight out of the face it lies on, so the player sees the end they
// touch past the strip's own bar: a step along the face per block out of it.
const SHEARS_LEAN = 0.6;
// How long, in ticks, a player teleported waits before clicking, and the game before the blocks are read: long enough
// for the client to have the change.
const SETTLE = "5t";

/** Every scenario, in its file's name's order, with that name. */
export function scenarios() {
  return readdirSync(FOLDER).filter((file) => file.endsWith(".json")).sort()
    .map((file) => ({ name: file.replace(/\.json$/, ""), ...JSON.parse(readFileSync(join(FOLDER, file), "utf8")) }));
}

/**
 * Gives the player what the scenarios are played with, a strip and shears in their slots, in place of anything they
 * held (the server's clear fails when they held nothing), and has them fly.
 */
export function readyPlayer(node) {
  send(node, "?server clear @p");
  must(node, `server give @p ${STRIP} 1; server give @p minecraft:shears 1; wait ${SETTLE}; fly on`);
}

/**
 * Plays a scenario on a site of the world, an empty one with its corner at a block: each step as a player plays it.
 * What each of its expectations missed, one line each; none when every one held.
 */
export function playScenario(node, scenario, corner) {
  const site = new Site(node, corner);
  scenario.steps.forEach((step) => site.play(step));
  must(node, `wait ${SETTLE}`);
  return scenario.expect.map((expected) => missed(expected, site.stripAt(expected.at))).filter(Boolean);
}

/**
 * The strip of any kind a block holds, as Blockpilot's `block` reads it: the key its kind's path is named by, its path
 * by its ends ("down:north down:south", a corner strip's "up-north:west up-north:east", or a junction's arms'
 * "down:north down:south down:west"), and the ends at which it fills a corner round the outside of a block and those at
 * which it is cut, none for a junction; nothing for no strip.
 */
export function stripIn(block) {
  const kind = KINDS[block.id];
  if (!kind) {
    return undefined;
  }
  const path = kind.paths[Number(block.props[kind.property])];
  const ends = path.split(" ");
  const kinds = [block.props.first_end, block.props.second_end];
  const endsOf = (endKind) => ends.filter((end, i) => kinds[i] === endKind);
  return { key: kind.key, path, wraps: endsOf("round"), cuts: endsOf("cut") };
}

/**
 * The sides an end of a strip of either kind is named by, by its name: a strip's face and the edge it leaves by
 * ("down:north"), a corner strip's two faces at its edge and the side it leaves toward ("up-north:west"); the side it
 * leaves toward last.
 */
function sidesOf(end) {
  return end.split(/[:-]/);
}

// Each kind of step, by the key that names it in a scenario, and how a player plays it on a site.
const STEPS = {
  fill: (site, step) => site.fill(step.fill, step.block),
  break: (site, step) => site.breakBlock(step.break),
  lay: (site, step) => site.lay(step.lay),
  shear: (site, step) => site.shear(step.shear),
};

/**
 * A scenario's site in the world, played on by the player: where it is, and the blocks filled on it, by their
 * positions on the site, which the player stands clear of and sees past, as they do the ground under the site.
 */
class Site {
  constructor(node, corner) {
    this.node = node;
    this.corner = corner;
    this.filled = new Set();
  }

  /** Plays a step, by its kind. */
  play(step) {
    const kind = Object.keys(STEPS).find((name) => name in step);
    if (!kind) {
      throw new Error(`a step of no kind the play tests know: ${JSON.stringify(step)}`);
    }
    STEPS[kind](this, step);
  }

  /** Sets every block from one corner to the other, as the server's own fill does. */
  fill([from, to], block) {
    must(this.node, `server fill ${this.world(from).join(" ")} ${this.world(to).join(" ")} ${block}`);
    for (const cell of cellsBetween(from, to)) {
      if (block === "minecraft:air") {
        this.filled.delete(String(cell));
      } else {
        this.filled.add(String(cell));
      }
    }
  }

  /** Breaks a block as a player in creative mode does, looking at it from a side open to them. */
  breakBlock(at) {
    const strip = this.stripAt(at);
    const middle = at.map((value) => value + 0.5);
    const out = strip ? scaled(FACES[sidesOf(strip.path)[0]], -1) : Object.values(FACES)
      .find((face) => !this.isSolid(add(at, face)));
    const eye = this.spotFor(middle, scaled(out, -1), at);
    must(this.node, `${this.standAt(eye, scaled(out, -1))}; mine ${this.world(at)}; wait ${USE_DELAY}`);
  }

  /** Lays a strip as its step says: from where the player looks that way onto the point clicked, with a strip. */
  lay({ click, hit, yaw, pitch, sneak }) {
    const look = lookOf(yaw, pitch);
    const eye = this.spotFor(add(click, hit), look, click);
    must(this.node, `${this.standAt(eye, look)}; select ${STRIP_SLOT}; use ${this.world(click)} at ${hit.join(",")}`
      + `${sneak ? " sneak" : ""}; wait ${USE_DELAY}`);
  }

  /**
   * Uses shears on a strip as its step says, at the point on it: from out of the faces that the end nearest the point
   * lies against, leaning back over the strip.
   */
  shear({ at, hit }) {
    const strip = this.stripAt(at);
    if (!strip) {
      throw new Error(`no strip at ${at} to shear`);
    }
    const sides = sidesOf(nearestEnd(strip.path.split(" "), hit));
    const faces = sides.slice(0, -1).map((face) => FACES[face]).reduce(add);
    const look = normalised(add(faces, scaled(FACES[sides[sides.length - 1]], SHEARS_LEAN)));
    const eye = this.spotFor(add(at, hit), look, at);
    must(this.node, `${this.standAt(eye, look)}; select ${SHEARS_SLOT}; use ${this.world(at)} at ${hit.join(",")}; `
      + `wait ${USE_DELAY}`);
  }

  /** The strip the game shows lying in a block of the site, as {@link stripIn} reads it, or nothing. */
  stripAt(at) {
    return stripIn(must(this.node, `block ${this.world(at)}`));
  }

  /**
   * Where a player's eye is to look one way onto a point on a block of the site: the first of the distances at which
   * they stand clear of every block and see the point past every block but that one.
   */
  spotFor(point, look, target) {
    const eye = DISTANCES.map((distance) => add(point, scaled(look, -distance)))
      .find((spot) => this.clearToStand(spot) && this.sees(spot, point, target));
    if (!eye) {
      throw new Error(`no player could stand within reach to look at ${point.join(" ")} on the site that way, `
        + `toward ${look.map((value) => value.toFixed(2)).join(" ")}`);
    }
    return eye;
  }

  /** The commands that put the player's eye at a point of the site, looking one way, and let the client catch up. */
  standAt(eye, look) {
    const [x, y, z] = this.world(add(eye, [0, -EYE_HEIGHT, 0]));
    const yaw = Math.atan2(-look[0], look[2]) * 180 / Math.PI;
    const pitch = -Math.asin(look[1]) * 180 / Math.PI;
    return `server tp @p ${[x, y, z, yaw, pitch].map((value) => value.toFixed(3)).join(" ")}; wait ${SETTLE}`;
  }

  /** Whether a player with their eye at a point stands clear of every block, the ground under the site among them. */
  clearToStand(eye) {
    const feet = eye[1] - EYE_HEIGHT;
    const low = [eye[0] - HALF_WIDTH, feet, eye[2] - HALF_WIDTH];
    const high = [eye[0] + HALF_WIDTH, feet + HEIGHT, eye[2] + HALF_WIDTH];
    return cellsBetween(low.map(Math.floor), high.map((value) => Math.ceil(value) - 1))
      .every((cell) => !this.isSolid(cell));
  }

  /** Whether an eye sees a point on a block past every other block of the site and the ground under it. */
  sees(eye, point, target) {
    const length = Math.hypot(...point.map((value, i) => value - eye[i]));
    const steps = Math.floor(length / SIGHT_STEP);
    return Array.from({ length: steps }, (_, step) => add(eye, scaled(add(point, scaled(eye, -1)), step / steps)))
      .map((spot) => spot.map(Math.floor))
      .every((cell) => String(cell) === String(target) || !this.isSolid(cell));
  }

  /** Whether a block of the site is in a player's way and sight: filled, or the ground under the site. */
  isSolid(cell) {
    return cell[1] < 0 || this.filled.has(String(cell));
  }

  /** A position on the site as a position in the world, as Blockpilot and the server's commands take it. */
  world(at) {
    return add(this.corner, at);
  }
}

/**
 * What an expectation missed, as a line, when the strip found in its block, or none, is not what it asks for: a strip
 * of the kind its key names, its path its ends, in any order, and the ends named for corners and cuts as many, in any.
 */
function missed(expected, found) {
  const sameEnds = (wanted, have) => wanted === undefined || [...wanted].sort().join() === [...have].sort().join();
  const key = Object.values(KINDS).map((kind) => kind.key).find((name) => name in expected);
  const wanted = expected[key] === "none" ? undefined : { ...expected, key, path: expected[key] };
  const held = !found || !wanted
    ? !found && !wanted
    : wanted.key === found.key && sameEnds(wanted.path.split(" "), found.path.split(" "))
      && sameEnds(wanted.wraps, found.wraps) && sameEnds(wanted.cuts, found.cuts);
  return held ? undefined : `${expected.at.join(" ")}: wanted ${described(wanted)}, found ${described(found)}`;
}

/** A strip as an expectation names it, or as the game shows it, in words. */
function described(strip) {
  if (!strip) {
    return "no strip";
  }
  const corners = strip.wraps === undefined ? "" : `, corners at [${strip.wraps.join(", ")}]`;
  const cuts = strip.cuts === undefined ? "" : `, cut at [${strip.cuts.join(", ")}]`;
  return `${strip.key} ${strip.path}${corners}${cuts}`;
}

/**
 * Of a strip's ends, each a face and an edge of it ("down:north") or a corner strip's two faces and a side
 * ("up-north:west"), the one nearest a point on its block: each sits against its faces, out at the side it leaves by.
 */
function nearestEnd(ends, point) {
  const where = (end) => sidesOf(end).map((name) => FACES[name]).reduce((at, face) => add(at, scaled(face, 0.5)),
    [0.5, 0.5, 0.5]);
  const away = (end) => Math.hypot(...where(end).map((value, i) => value - point[i]));
  return ends.reduce((nearest, end) => (away(end) < away(nearest) ? end : nearest));
}

/** The way a player looks, one block long: facing yaw and looking down by pitch, in Minecraft's degrees. */
function lookOf(yaw, pitch) {
  const [turn, tilt] = [yaw, pitch].map((degrees) => degrees * Math.PI / 180);
  return [-Math.sin(turn) * Math.cos(tilt), -Math.sin(tilt), Math.cos(turn) * Math.cos(tilt)];
}

/** Every block from one corner to the other, both included. */
function cellsBetween(from, to) {
  const span = (axis) => Array.from({ length: Math.abs(to[axis] - from[axis]) + 1 },
    (_, step) => Math.min(from[axis], to[axis]) + step);
  return span(0).flatMap((x) => span(1).flatMap((y) => span(2).map((z) => [x, y, z])));
}

function add(a, b) {
  return a.map((value, i) => value + b[i]);
}

function scaled(a, by) {
  return a.map((value) => value * by);
}

function normalised(a) {
  return scaled(a, 1 / Math.hypot(...a));
}

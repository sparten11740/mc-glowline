#!/usr/bin/env node
// Plays Glowline in its dev client through Blockpilot (github.com/sparten11740/mc-blockpilot), a client mod that lets a
// script drive the game with real keys and clicks and read back what happened, and says what held.
//
//   node tools/playtest.mjs [--node <node> | --nodes all] [--smoke] [--keep] [--blockpilot-jar <jar>] [--status]
//     [--mods <Modrinth project>:<version> or <jar>,...] [--list] [check...]
//
// --node names the node to play (default the checked-in 1.21.1-neoforge); --nodes all plays every node Blockpilot has a
// jar for, one after another. --smoke plays only the smoke checks, which say a node starts and the mod works at all;
// naming checks plays only those. With no dev client of the node running, one is started (./gradlew
// :glowline:<node>:runClient with Blockpilot's release, or with the jar --blockpilot-jar names, to try one built
// locally), with the mods --mods names beside Glowline, from Modrinth (Sodium and Iris for a look under shaders, say)
// or as jars built locally (Luminel's for the node, say), and closed again at the end, unless --keep. A check needing a
// mod plays where the node's client runs with it, or where --mods brings it. The checks play in a fresh flat world,
// made for them and deleted again once every check held; a failed run leaves it to be looked at. The exit code is 0
// when every check held, 1 when one failed, and 2 when a game could not be started or reached. --status posts each
// node's outcome as the commit status playtest/<node> on HEAD (through gh), which the release workflow needs green on
// every Blockpilot node: only a run of every check, of a working tree that is HEAD as pushed, on clients the run starts
// itself, posts.
import { spawn, spawnSync } from "node:child_process";
import { existsSync, mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { basename, dirname, join, resolve } from "node:path";
import { answers, GameGone, launcher, must, mustAll, REPLY_SECONDS, send, USE_DELAY } from "./blockpilot.mjs";
import {
  checkedIn, CORNER, cornerPaths, JUNCTION, junctionShapes, LOADED_ON, LOADER_NAMES, loaderOf, nodeDir, nodeProperties,
  nodes, ROOT, STRIP, stripPaths, treeProperties,
} from "./nodes.mjs";
import { playScenario, readyPlayer, scenarios, stripIn } from "./scenarios.mjs";

// The Blockpilot release the dev clients run, from its GitHub releases (see glowline/blockpilot.gradle.kts).
const BLOCKPILOT_VERSION = "1.5.0";
// The mod's id, for its colored strips' items.
const MOD_ID = treeProperties().mod_id;
// The sound a strip makes when it joins another, a lever's click pitched up, and the sparks of the glint it shows.
const SNAP = "minecraft:block.lever.click";
// The dull thunk a strip refused where nothing holds it gives.
const REFUSED_SOUND = "minecraft:block.wood.hit";
const GLINT = "electric_spark";
// The test world the checks play in, made afresh for each run.
const WORLD = "glowline-test";
// How long a client may take to start, and a world to be made or left, in seconds.
const START_SECONDS = 600;
const WORLD_SECONDS = 120;

const failures = [];

/** Records a check's outcome and prints it, with what was seen. */
function expect(held, what, seen = "") {
  console.log(`  ${held ? "ok  " : "FAIL"} ${what}${seen ? `: ${seen}` : ""}`);
  if (!held) {
    failures.push(what);
  }
}

/** The nodes Blockpilot has a jar for: those marked `blockpilot=true` in their gradle.properties. */
function blockpilotNodes() {
  return nodes().filter((node) => nodeProperties(node).blockpilot === "true");
}

/**
 * Whether a child process still runs. This script blocks Node's event loop, so a child that has exited is never reaped:
 * it stays a zombie, which still answers a signal, and only ps tells the two apart.
 */
function alive(pid) {
  const { stdout } = spawnSync("ps", ["-o", "stat=", "-p", String(pid)], { encoding: "utf8" });
  return stdout === null || (stdout.trim() !== "" && !stdout.trim().startsWith("Z"));
}

/**
 * Starts a node's dev client with Blockpilot and whatever else the client's Gradle properties ask for, unless one
 * answers; whether it did.
 */
function reachGame(node, clientProperties) {
  if (answers(node)) {
    return false;
  }
  console.log(`  starting ${node}'s dev client`);
  if (process.platform === "darwin") {
    // With the display asleep a window cannot open, so keep it awake while the client runs.
    spawn("caffeinate", ["-u", "-t", "3600"], { detached: true, stdio: "ignore" }).unref();
  }
  const gradle = spawn("./gradlew", [`:glowline:${node}:runClient`, ...clientProperties, "--console=plain"],
    { cwd: ROOT, detached: true, stdio: "ignore" });
  gradle.unref();
  const deadline = Date.now() + START_SECONDS * 1000;
  while (Date.now() < deadline) {
    spawnSync("sleep", ["5"]);
    if (!alive(gradle.pid)) {
      throw new GameGone(`${node}'s dev client closed as it started: `
        + `run ./gradlew :glowline:${node}:runClient to see why`);
    }
    const ready = existsSync(launcher(node))
      && spawnSync(launcher(node), ["--json", "--wait-ready", "5", "status"], { encoding: "utf8" }).status === 0;
    if (ready) {
      return true;
    }
  }
  throw new GameGone(`${node}'s dev client did not come up within ${START_SECONDS} s`);
}

// The game rules the test world is made with, by the names 1.21.11 gave them, which Blockpilot maps to the old ones on
// older versions: the day and the weather stand still, no animal spawns, none grazes, and nothing grows by random
// ticks, so the world changes only where a check changes it. Until 1 Dec 2026 they went by their old names, which from
// 1.21.11 set nothing: the day went on and sheep turned grass to dirt that grew back, each change rebuilding a section,
// some inside the perf check's measured window. Since 1.5.0 Blockpilot fails a rule it does not know. The animals a
// flat world is made with are taken away once it is, so none wanders through a check's scene: killed, then what they
// dropped.
const WORLD_RULES = "rule:advance_time=false rule:advance_weather=false rule:spawn_mobs=false rule:mob_griefing=false"
  + " rule:random_tick_speed=0";

/**
 * A fresh flat world, the player standing in it, with the chunks in view arrived and drawn, so the first check finds
 * the ground where it clicks; a world already open is saved and left first. Where the player stands in it: where every
 * check starts.
 */
function freshWorld(node) {
  send(node, "?leave", WORLD_SECONDS);
  send(node, `?delete world ${WORLD}`);
  must(node, `create world ${WORLD} flat peaceful ${WORLD_RULES}`, WORLD_SECONDS);
  const { pos, time } = must(node, `wait 40t; settle timeout=${WORLD_SECONDS}s; status`, WORLD_SECONDS + REPLY_SECONDS);
  send(node, "?server kill @e[type=!minecraft:player]; wait 2t; ?server kill @e[type=!minecraft:player]");
  const later = must(node, "wait 20t; status").time;
  expect(later === time, "the test world's day stands still, as the game rules it is made with have it",
    `the time of day ${time}, then ${later}, made with ${WORLD_RULES}`);
  return pos;
}

// How far every check has a run's colored light reach, in blocks, by the player's own setting (/glowline reach): as
// far as the strips' own light, as every check of Luminel's light was measured, though a player has 6 by default
// (docs/plan.md 4.6); the reach check alone sets it shorter.
const CHECKS_REACH = 12;

/**
 * Puts the player back where every check starts, whatever the check before left: on the spot they joined the world on,
 * standing on the ground in creative mode, not flying, with nothing in their inventory, the camera their own, the HUD
 * hidden and a run's colored light reaching as far as the checks measure it. Each check lays its blocks on a site of
 * its own measured from there. With the HUD hidden, what a check reads is never covered by the chat, where a command's
 * reply stays about ten seconds, nor by the crosshair or the hand; a check reading the HUD itself shows it.
 */
function backToStart(node, [x, y, z]) {
  send(node, "?server clear @p; ?fly off; ?camera reset");
  must(node, `option hud off; server gamemode creative @p; server tp @p ${x} ${y} ${z} 0 0; `
    + `cmd glowline reach ${CHECKS_REACH}; wait 5t`);
}

/** Leaves the test world, and deletes it when every check on the node held. */
function leaveWorld(node, held) {
  send(node, "?leave", WORLD_SECONDS);
  if (held) {
    send(node, `?delete world ${WORLD}`);
  }
}

/**
 * Plays a check from where every check starts, telling it the mods brought beside Glowline, by their ids: one that
 * throws has failed, but the others still play; only losing the game ends the node.
 */
function runCheck(name, node, start, brought) {
  try {
    backToStart(node, start);
    CHECKS[name].run(node, brought);
  } catch (error) {
    if (error instanceof GameGone) {
      throw error;
    }
    expect(false, `${name} could not finish`, error.message);
  }
}

/** Quits a node's client, which saves the world and waits for the game to exit. */
function closeGame(node) {
  try {
    send(node, "quit");
  } catch (error) {
    if (!(error instanceof GameGone)) {
      throw error;
    }
  }
}

// --- Checks ----------------------------------------------------------------------------------------------------------

// The game starts with Glowline in it: its log says Glowline loaded on the node's own loader.
function checkLoads(node) {
  const log = join(nodeDir(node), "run", "logs", "latest.log");
  const loader = LOADER_NAMES[loaderOf(node)];
  const lines = existsSync(log) ? readFileSync(log, "utf8").split("\n") : [];
  const line = lines.find((entry) => entry.includes(LOADED_ON));
  expect(Boolean(line) && line.includes(`${LOADED_ON} ${loader}`),
    "the game starts with Glowline loaded on its loader",
    line ? line.slice(line.indexOf("Glowline loaded")) : "no line in the log");
}

// A world can be made and played: the player stands in it, alive.
function checkInWorld(node) {
  const status = must(node, "status");
  expect(Array.isArray(status.pos) && status.hp > 0, "a fresh world is joined, the player standing in it",
    status.pos ? status.pos.join(", ") : "");
}

/** The path of the strip lying at a block, by its ends ("down:north down:south"), or "none". */
function stripAt(node, [x, y, z]) {
  return stripIn(must(node, `block ${x},${y},${z}`))?.path ?? "none";
}

// Laid by a player, a strip lies the way they look and joins the strips beside it as track does: one laid with nothing
// to join facing east runs east and west, not the way a strip starts out; two laid in a row facing north run straight
// on; and one laid beside the run's end facing west turns that end round to it. Each row is laid farthest first, so no
// strip laid stands between the player's eye and the next spot's floor.
function checkLays(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const lone = [x + 4, y, z - 3];
  const since = now(node);
  const replies = mustAll(node, `server give @p ${STRIP} 8; wait 5t; select 0; `
    + `server tp @p ${lone[0] - 1.5} ${y} ${lone[2] + 0.5} -90 40; wait 5t; place ${STRIP} ${lone.join(",")}; `
    + `server tp @p ${x + 0.5} ${y} ${z + 2.5} 180 40; wait 5t; `
    + `place ${STRIP} ${x},${y},${z - 1}; wait ${USE_DELAY}; place ${STRIP} ${x},${y},${z}; `
    + `server tp @p ${x + 3.5} ${y} ${z - 0.5} 90 40; wait 5t; place ${STRIP} ${x + 1},${y},${z - 1}; wait 5t`);
  const laid = [lone, [x, y, z], [x, y, z - 1], [x + 1, y, z - 1]].map((at) => stripAt(node, at));
  const wanted = ["down:west down:east", "down:north down:south", "down:south down:east", "down:west down:east"];
  const held = laid.every((path, i) => path === wanted[i]);
  expect(held, "strips laid by a player lie the way they look and the run's end turns to a strip laid beside it",
    laid.join(", ") + (held ? "" : `; the places answered ${JSON.stringify(replies.filter((reply) => reply.block))}, `
      + `refusals heard ${played(node, REFUSED_SOUND, since).length}`));
}

/** The game's tick now, as Blockpilot counts the sounds and messages it hears. */
function now(node) {
  return must(node, "messages limit=1").tick;
}

/** The sounds matching a pattern played since a tick, after waiting a moment for any still to come. */
function played(node, match, since) {
  const reply = must(node, `wait 10t; sounds since=${since} match=${match} limit=100`);
  return reply.rows.filter((sound) => sound.tick <= reply.tick);
}

/** How many particles of a kind the client drew since a tick, after waiting a moment for any still to come. */
function drawn(node, kind, since) {
  const rows = must(node, `wait 10t; particles since=${since}`).rows.filter((row) => row.type === kind);
  return rows.reduce((count, row) => count + row.count, 0);
}

// A strip laid on its own makes no snap and no glint; one laid to join it snaps and glints at the joint, so a player
// hears it join as well as sees it.
function checkSnaps(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  must(node, `server give @p ${STRIP} 8; wait 5t; select 0; server tp @p ${x + 0.5} ${y} ${z - 3.5} 180 40; wait 5t`);
  const lone = now(node);
  must(node, `place ${STRIP} ${x},${y},${z - 7}`);
  const [snapsLone, glintsLone] = [played(node, SNAP, lone).length, drawn(node, GLINT, lone)];
  const joining = now(node);
  must(node, `place ${STRIP} ${x},${y},${z - 6}`);
  const [snapsJoining, glintsJoining] = [played(node, SNAP, joining).length, drawn(node, GLINT, joining)];
  expect(snapsLone === 0 && glintsLone === 0 && snapsJoining > 0 && glintsJoining > 0,
    "a strip laid on its own makes no snap or glint, and one laid to join it snaps and glints",
    `${snapsLone} snaps and ${glintsLone} sparks with nothing to join, ${snapsJoining} and ${glintsJoining} joining`);
}

/**
 * Lays a run of three strips north from the player, farthest first, with shears in the next slot, and gives back how
 * to use the shears on the joint between the middle strip and the far one, and how to read a strip's ends.
 */
function runToShear(node, x, y, run) {
  must(node, `server give @p ${STRIP} 8; server give @p minecraft:shears 1; wait 5t; select 0; `
    + `server tp @p ${x + 0.5} ${y} ${run[0] + 1.5} 180 50; wait 5t; `
    + [...run].reverse().map((at) => `place ${STRIP} ${x},${y},${at}`).join(`; wait ${USE_DELAY}; `));
  return {
    shear: `select 1; use ${x},${y},${run[1]} at 0.5,0.03,0.08; wait ${USE_DELAY}`,
    ends: (at) => must(node, `block ${x},${y},${at}`).props ?? {},
  };
}

// Shears used near a joint cut it: both strips' ends there are cut (which their block states keep, and their caps are
// drawn from), with a snip.
function checkShears(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const run = [z - 10, z - 11, z - 12];
  const { shear, ends } = runToShear(node, x, y, run);
  const since = now(node);
  must(node, shear);
  const [middle, far] = [ends(run[1]), ends(run[2])];
  const snipped = played(node, "minecraft:entity.sheep.shear", since).length > 0;
  expect(middle.first_end === "cut" && far.second_end === "cut" && snipped,
    "shears used near a joint cut both strips' ends there, with a snip",
    `middle ${middle.first_end}/${middle.second_end}, far ${far.first_end}/${far.second_end}, snip ${snipped}`);
}

// Shears used again on a joint they cut mend it: both ends join again, with a snap and a glint, as a joint laid does.
function checkMends(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const run = [z - 14, z - 15, z - 16];
  const { shear, ends } = runToShear(node, x, y, run);
  must(node, shear);
  const since = now(node);
  must(node, shear);
  const [middle, far] = [ends(run[1]), ends(run[2])];
  const [snaps, glints] = [played(node, SNAP, since).length, drawn(node, GLINT, since)];
  expect(middle.first_end === "plain" && far.second_end === "plain" && snaps > 0 && glints > 0,
    "shears used on a cut joint mend it, with a snap and a glint",
    `middle ${middle.first_end}, far ${far.second_end}, ${snaps} snaps, ${glints} sparks`);
}

// A strip laid against what cannot hold it, a fence's side, is not laid, and a dull thunk and a puff of gray smoke say
// so: a player who cannot read hears and sees why nothing happened. Blockpilot may call the place failed, as nothing
// was placed, so its reply is not taken for the check's.
function checkRefused(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const row = z - 20;
  const spot = [x + 1, y + 1, row];
  must(node, `server setblock ${x} ${y} ${row} minecraft:stone; `
    + `server setblock ${x} ${y + 1} ${row} minecraft:oak_fence; server give @p ${STRIP} 1; wait 5t; `
    + `server tp @p ${x + 2.5} ${y} ${row + 0.5} 90 20; wait 10t`);
  const since = now(node);
  send(node, `place ${STRIP} ${spot.join(",")}`);
  const thunks = played(node, REFUSED_SOUND, since).length;
  const smoke = drawn(node, "smoke", since);
  const laid = stripAt(node, spot);
  expect(laid === "none" && thunks > 0 && smoke > 0,
    "a strip laid against a fence's side is refused with a thunk and gray smoke",
    `laid ${laid}, ${thunks} thunks, smoke ${smoke > 0}`);
}

// How much more of its own color than of either other a strip must show on screen to be seen in it, 0-255.
const SEEN_IN_COLOR = 60;

/** Whether a region of pixels measured shows a color ("r", "g" or "b") clearly more than the other two. */
function shows(region, channel) {
  const others = ["r", "g", "b"].filter((other) => other !== channel);
  return others.every((other) => region[channel] > region[other] + SEEN_IN_COLOR);
}

/** A region of pixels measured, as its mean red, green and blue. */
function rgb(region) {
  return [region.r, region.g, region.b].join(",");
}

// A strip laid from a colored strip's item keeps that color, saved with it on the server, and the client draws it in
// it: a red one and a blue one laid on white concrete show red and blue.
function checkColors(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [red, blue] = ["red", "blue"].map((color) => `${MOD_ID}:${color}_led_strip`);
  const [column, row] = [x + 4, z - 16];
  must(node, `server fill ${column} ${y - 1} ${row} ${column + 2} ${y - 1} ${row} minecraft:white_concrete; `
    + `server give @p ${red} 1; server give @p ${blue} 1; wait 5t; `
    + `server tp @p ${column + 1.5} ${y} ${row + 2.5} 180 50; wait 5t; place ${red} ${column},${y},${row}; `
    + `wait ${USE_DELAY}; place ${blue} ${column + 2},${y},${row}; wait 10t`);
  const saved = [column, column + 2].map((at) => must(node, `nbt ${at},${y},${row} path=colour`).value);
  const center = (at) => `@${at + 0.5},${y + 0.05},${row + 0.5} r=0.04`;
  const pixels = must(node, `camera at ${column + 1.5},${y + 1.5},${row + 1.5} look ${column + 1.5},${y},`
    + `${row + 0.5}; wait 10t; pixels red=${center(column)} blue=${center(column + 2)}`);
  must(node, "camera reset");
  const seen = shows(pixels.red, "r") && shows(pixels.blue, "b");
  expect(saved[0] === "red" && saved[1] === "blue" && seen,
    "strips laid from red and blue strips keep their colors and are drawn in them",
    `saved ${saved.join(", ")}, drawn ${rgb(pixels.red)} and ${rgb(pixels.blue)}`);
}

// A red dye used on the middle strip of a run lays the whole run in red, as a player sees it; a blue one used sneaking
// on its end strip colors that strip alone, though the game passes a block by when a player sneaks with an item.
function checkDyes(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, run] = [x + 8, [z - 3, z - 4, z - 5]];
  must(node, `server fill ${column - 1} ${y - 1} ${run[2] - 1} ${column + 1} ${y - 1} ${run[0] + 1} `
    + `minecraft:white_concrete; server give @p ${STRIP} 8; server give @p minecraft:red_dye 1; wait 5t; select 0; `
    + `server tp @p ${column + 0.5} ${y} ${run[0] + 1.5} 180 50; wait 5t; `
    + [...run].reverse().map((at) => `place ${STRIP} ${column},${y},${at}`).join(`; wait ${USE_DELAY}; `)
    + `; wait ${USE_DELAY}; select 1; use ${column},${y},${run[1]} at 0.5,0.03,0.5; wait 10t`);
  const end = `@${column + 0.5},${y + 0.05},${run[2] + 0.5} r=0.04`;
  const middle = `@${column + 0.5},${y + 0.05},${run[1] + 0.5} r=0.04`;
  const camera = `camera at ${column + 0.5},${y + 1.5},${run[2] + 1.5} look ${column + 0.5},${y},${run[1] + 0.5}`;
  const red = must(node, `${camera}; wait 10t; pixels end=${end}`);
  must(node, `camera reset; server give @p minecraft:blue_dye 1; wait 5t; select 2; `
    + `use ${column},${y},${run[2]} at 0.5,0.03,0.5 sneak; wait 10t`);
  const sneaked = mustAll(node, `${camera}; wait 10t; pixels end=${end}; pixels middle=${middle}`);
  must(node, "camera reset");
  const [blueEnd, stillRed] = [sneaked.find((reply) => reply.end).end, sneaked.find((reply) => reply.middle).middle];
  expect(shows(red.end, "r") && shows(blueEnd, "b") && shows(stillRed, "r"),
    "a red dye used on a run's middle strip lays the whole run in red, and a blue one used sneaking on its end strip "
      + "colors that strip alone",
    `the far end drawn ${rgb(red.end)}, then ${rgb(blueEnd)} sneaking blue, the middle ${rgb(stillRed)}`);
}

// What the crafting check gives the player to craft with: a strip's twelve, eight of them dyed red, and a panel.
const CRAFTED_FROM = ["minecraft:glass_pane 4", "minecraft:copper_ingot 2", "minecraft:redstone 2",
  "minecraft:glow_lichen 1", "minecraft:comparator 1", "minecraft:red_dye 1"];

// Strips, dyed strips and an LED panel are crafted at a crafting table from their recipes, through the recipe book, as
// a player crafts them: twelve strips from glass, copper, redstone and glow lichen, eight of them dyed red round a red
// dye, and a panel from redstone, a comparator, glass and copper.
function checkCrafting(node) {
  must(node, `server recipe give @p *; server setblock ~1 ~ ~ minecraft:crafting_table; `
    + CRAFTED_FROM.map((stack) => `server give @p ${stack}`).join("; ")
    + `; wait 5t; craft ${STRIP}; wait 5t; craft ${MOD_ID}:red_led_strip; wait 5t; craft ${MOD_ID}:led_panel; wait 5t`);
  const rows = must(node, "inv").rows ?? [];
  const count = (item) => rows.filter((row) => row.item === item).reduce((sum, row) => sum + (row.count ?? 1), 0);
  const [strips, red, panels] = [STRIP, `${MOD_ID}:red_led_strip`, `${MOD_ID}:led_panel`].map(count);
  expect(strips === 4 && red === 8 && panels === 1,
    "twelve strips, eight of them dyed red, and a panel are crafted from their recipes",
    `${strips} strips, ${red} red, ${panels} panels left`);
}

// Where touches land on a controller lying on the floor, facing north, as the block's own points, each a tile's middle
// as PanelControls lays its face out: the red swatch, first of the paint drop's page; the sun's tab; the dark sun,
// first along the sun's page's top; the chase, third of its modes; the blue swatch, second row, second along; the
// redstone page's tab; its switch, second of its settings; and its alarm, last of the row under them.
const RED_SWATCH = "0.123,0.0625,0.172";
const SUN_TAB = "0.42,0.0625,0.895";
const REDSTONE_TAB = "0.668,0.0625,0.895";
const SWITCH = "0.387,0.0625,0.159";
const ALARM = "0.862,0.0625,0.66";
const BLUE_SWATCH = "0.274,0.0625,0.42";
const DARK_SUN = "0.161,0.0625,0.17";
const CHASE = "0.801,0.0625,0.389";
// The redstone page's gauge, third along its second row of settings; and the sun's page's rainbow, first along its
// second row of modes.
const GAUGE = "0.613,0.0625,0.389";
const RAINBOW = "0.207,0.0625,0.55";
/**
 * Lays a run of four strips on white concrete, running north to a row, and an LED Panel lying on the floor east of its
 * far end, as a player lays and places them, the strips farthest first, facing north; the run's rows, nearest first,
 * and where the panel is. Another panel's item, or the panel in another column of that row, can be given instead.
 */
function layLitRun(node, column, y, panelAt, { item = `${MOD_ID}:led_panel`, panelColumn = column + 1 } = {}) {
  const run = [panelAt + 3, panelAt + 2, panelAt + 1, panelAt];
  const panel = `${panelColumn},${y},${panelAt}`;
  must(node, `server fill ${Math.min(column, panelColumn) - 1} ${y - 1} ${panelAt - 1} ${column + 3} ${y - 1} `
    + `${run[0] + 1} minecraft:white_concrete; server give @p ${STRIP} 8; server give @p ${item} 1; wait 5t; select 0; `
    + `server tp @p ${column + 0.5} ${y} ${run[0] + 1.5} 180 50; wait 5t; `
    + [...run].reverse().map((at) => `place ${STRIP} ${column},${y},${at}`).join(`; wait ${USE_DELAY}; `)
    + `; wait ${USE_DELAY}; select 1; server tp @p ${panelColumn + 0.5} ${y} ${panelAt + 2.5} 180 50; wait 5t; `
    + `place ${item} ${panel}; wait 10t`);
  return { run, panel };
}

// How far north of the player the captions check lays its run, in blocks: on a site of its own. On the controller
// check's, 6 north, it found that check's floor and strips already laid, and its fill failed ("No blocks were filled",
// on every node playing both, 30 Nov 2026); 38 north, the computer check's run, 22 north, lies beyond the 12 blocks a
// run's light reaches.
const CAPTIONS_NORTH = 38;

// Resting the crosshair on a panel's tile says, over the hotbar, what the tile is and what touching it does, for
// players who read (docs/plan.md 7): the red swatch and the redstone page's switch each in their own words; and once
// the crosshair has left the panel, nothing more is said.
function checkCaptions(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x - CONTROLLER_WEST, z - CAPTIONS_NORTH];
  const { panel } = layLitRun(node, column, y, panelAt);
  const said = (since) => (must(node, `messages since=${since} kind=actionbar`).rows ?? []).map((row) => row.text);
  let since = now(node);
  must(node, `face ${panel} at ${RED_SWATCH}; wait 10t`);
  const swatch = said(since);
  must(node, `use ${panel} at ${REDSTONE_TAB}; wait ${USE_DELAY}`);
  since = now(node);
  must(node, `face ${panel} at ${SWITCH}; wait 10t`);
  const redstone = said(since);
  must(node, "server tp @p ~ ~ ~ 0 -90; wait 5t");
  since = now(node);
  must(node, "wait 60t");
  const away = said(since);
  expect(swatch.includes("Red: the whole run in this color")
    && redstone.includes("Switch: the run is lit while the panel is powered") && away.length === 0,
  "a panel's tile looked at says what it is and does over the hotbar, and nothing once looked away",
  `the red swatch said ${JSON.stringify(swatch)}, the switch ${JSON.stringify(redstone)}, looking away `
    + JSON.stringify(away));
}

// How much a strip's red must change over the frames watched while it chases, 0-255; how many frames are watched, and
// how many ticks apart: a whole comet spacing (12 strips at a quarter strip a tick, 48 ticks), so a frame falls within
// a frame's gap of a comet's head whenever the watch begins. Watched for 24 ticks, a little longer than a strip stays
// dim between comets (20), the frames could catch only the faint end of one comet's tail and the start of the next's
// head: "chasing red 115 88 88 88 88 88 98" (far, 1.21.11-neoforge, Luminel 0.1.0-alpha.23 at a6b49960, 29 Nov 2026).
const CHASING = 30;
const CHASE_FRAMES = 13;
const CHASE_FRAME_TICKS = 4;

// How far west of the player a controller check's run lies, in blocks: beyond the light of any other check's strips,
// which reaches 12 blocks, so the run's own light is all there is beside it.
const CONTROLLER_WEST = 24;

// A controller beside a run lights it in the color touched on its face, as a player sees it; a swatch looked at a
// moment, untouched, shows the run in its color, to that player; its chase sends light
// running along the run, so a strip's brightness changes from one frame to the next; and its dark sun turns the run's
// light off, so no block light is left beside the strips.
function checkController(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x - CONTROLLER_WEST, z - 6];
  const { run } = layLitRun(node, column, y, panelAt);
  must(node, `use ${column + 1},${y},${panelAt} at ${RED_SWATCH}; wait 20t`);
  const strip = `@${column + 0.5},${y + 0.05},${run[1] + 0.5} r=0.04`;
  const pixels = must(node, `camera at ${column + 0.5},${y + 1.5},${run[1] + 1.5} look ${column + 0.5},${y},`
    + `${run[1] + 0.5}; wait 10t; pixels red=${strip}`);
  const previewed = must(node, `face ${column + 1},${y},${panelAt} at ${BLUE_SWATCH}; wait 20t; pixels blue=${strip}`);
  const watch = Array.from({ length: CHASE_FRAMES }, () => `pixels frame=${strip}`)
    .join(`; wait ${CHASE_FRAME_TICKS}t; `);
  const frames = send(node, `use ${column + 1},${y},${panelAt} at ${SUN_TAB}; wait ${USE_DELAY}; `
    + `use ${column + 1},${y},${panelAt} at ${CHASE}; wait 10t; ${watch}`).filter((reply) => reply.frame)
    .map((reply) => reply.frame.r);
  const changed = frames.length ? Math.max(...frames) - Math.min(...frames) : 0;
  must(node, `camera reset; use ${column + 1},${y},${panelAt} at ${DARK_SUN}; wait 20t`);
  const dark = must(node, `block ${column},${y},${run[1]} light`);
  expect(shows(pixels.red, "r") && shows(previewed.blue, "b") && changed >= CHASING && dark.props?.glow === "dark"
    && dark.block_light === 0,
    "a controller lights its run red from its red swatch, previews blue looked at, chases, and goes dark",
    `drawn ${rgb(pixels.red)}, previewing ${rgb(previewed.blue)}, chasing red ${frames.join(" ")}, then glow `
      + `${dark.props?.glow}, block light ${dark.block_light}`);
}

// How long a run's light is left alone before a lever is pulled, so the lever comes after a quiet spell: more than the
// two seconds between two changes redstone makes; and how soon the light must follow it then, in ticks.
const QUIET = 50;
const PROMPT = 10;

// How bright the lamp's middle must be drawn, its brightest channel 0-255, to show a lit dot, and how dim at most to
// show the unlit torch, a thin stick over dark glass.
const LAMP_LIT = 150;
const LAMP_UNLIT = 110;

// A panel set to switch darkens its run until a lever beside it is pulled, then lights it, its light coming back at
// once, the lever pulled after a quiet spell; pulled back, the run goes dark again as promptly. Its lamp says so: an
// unlit torch, dim, while redstone keeps the run dark; a bright dot in the run's color while the run is lit.
function checkRedstone(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x - CONTROLLER_WEST, z - 14];
  const { run, panel } = layLitRun(node, column, y, panelAt);
  const lever = `${column + 2},${y},${panelAt}`;
  must(node, `use ${panel} at ${REDSTONE_TAB}; wait ${USE_DELAY}; use ${panel} at ${SWITCH}; wait 10t; `
    + `server setblock ${column + 2} ${y} ${panelAt} minecraft:lever[face=floor,facing=north]; wait 5t`);
  const strip = `${column},${y},${run[1]}`;
  const off = must(node, `block ${strip}`).props?.glow;
  const torch = lampOf(node, column, y, panelAt);
  const on = must(node, `wait ${QUIET}t; use ${lever}; wait ${PROMPT}t; block ${strip} light`);
  const dot = lampOf(node, column, y, panelAt);
  const back = must(node, `wait ${QUIET}t; use ${lever}; wait ${PROMPT}t; block ${strip}`).props?.glow;
  const brightest = (region) => Math.max(region.r, region.g, region.b);
  expect(off === "dark" && on.props?.glow === "full" && on.block_light === 12 && back === "dark"
    && brightest(torch) <= LAMP_UNLIT && brightest(dot) >= LAMP_LIT,
    "a panel set to switch lights its run while a lever beside it is on, and darkens it while off, its lamp an unlit "
      + "torch while dark and a bright dot while lit",
    `off ${off} with the lamp drawn ${rgb(torch)}, lever on ${on.props?.glow} with light ${on.block_light} and the `
      + `lamp ${rgb(dot)}, lever off ${back}`);
}

/**
 * The middle of the lamp of a panel lying on the floor facing north at a block, as drawn seen from just above, its mean
 * red, green and blue.
 */
function lampOf(node, column, y, panelAt) {
  const middle = `${column + 1.875},${y + 0.07},${panelAt + 0.895}`;
  const replies = mustAll(node, `camera at ${column + 1.875},${y + 0.9},${panelAt + 1.1} look ${middle}; wait 10t; `
    + `pixels lamp=@${middle} r=0.02; camera reset`);
  return replies.find((reply) => reply.lamp).lamp;
}

// How long a panel set on endless energy is given to light its run again, in ticks: past the two seconds' cost it must
// store before it lights again and the two seconds a change of the light then waits, with time to spare; how many
// times its lamp is looked at while it is unpowered, and how many ticks apart, to see its slow red blink (a 60-tick
// cycle) both lit and dark; and how much redder than green, 0-255, the lamp must be drawn to show red.
const POWER_RETURN_TICKS = 140;
const LAMP_FRAMES = 7;
const LAMP_FRAME_TICKS = 10;
const LAMP_RED = 80;
// The endless energy each mod the power check plays with brings, by the mod's id: Create Crafts & Additions' creative
// energy block on NeoForge, Tech Reborn's creative solar panel on Fabric.
const ENDLESS_ENERGY = {
  createaddition: "createaddition:creative_energy", techreborn: "techreborn:creative_solar_panel",
};

// With power turned on in the server's settings and a mod that makes energy installed, an LED Panel needs energy for
// the strips it lights (docs/plan.md 8, Energy): with Create Crafts & Additions in the game on NeoForge, or Tech Reborn
// on Fabric, a panel lighting a run from nothing leaves it dark, its strips giving no light, and its lamp blinks slowly
// red, as a player sees; with the mod's endless energy set beside it (not under it, as a panel cannot hang on Crafts &
// Additions' block), it lights the run again within seconds, its strips glowing. The client it plays in starts with
// power turned on, which has every panel there take energy, so it plays alone in a game with an energy mod.
function checkPower(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x - CONTROLLER_WEST, z - 6];
  const { run, panel } = layLitRun(node, column, y, panelAt);
  const glowOf = () => must(node, `block ${column},${y},${run[1]}`).props?.glow;
  const statusOf = () => must(node, `nbt ${panel} path=status`).value;
  must(node, `use ${panel} at ${RED_SWATCH}; wait 60t`);
  const [darkGlow, darkStatus] = [glowOf(), statusOf()];
  const middle = `${column + 1.875},${y + 0.07},${panelAt + 0.895}`;
  const looks = Array.from({ length: LAMP_FRAMES }, () => `pixels lamp=@${middle} r=0.02`)
    .join(`; wait ${LAMP_FRAME_TICKS}t; `);
  const lamps = send(node, `camera at ${column + 1.875},${y + 0.9},${panelAt + 1.1} look ${middle}; wait 10t; `
    + `${looks}; camera reset`).filter((reply) => reply.lamp).map((reply) => reply.lamp);
  const redness = (lamp) => lamp.r - lamp.g;
  const blinkedRed = lamps.some((lamp) => redness(lamp) >= LAMP_RED) && lamps.some((lamp) => redness(lamp) < LAMP_RED);
  const endless = Object.values(ENDLESS_ENERGY)
    .map((block) => `?server setblock ${column + 2} ${y} ${panelAt} ${block}`);
  send(node, `${endless.join("; ")}; wait ${POWER_RETURN_TICKS}t`, REPLY_SECONDS + POWER_RETURN_TICKS / 20);
  const [litGlow, litStatus] = [glowOf(), statusOf()];
  expect(darkStatus === "unpowered" && darkGlow === "dark" && blinkedRed && litStatus !== "unpowered"
    && litGlow === "full",
    "a panel with no energy leaves its run dark and blinks red, and given energy lights it",
    `with none: ${darkStatus}, strips ${darkGlow}, lamp ${lamps.map(rgb).join(" ")}; on creative energy: `
      + `${litStatus}, strips ${litGlow}`);
}

// Redstone dust used on a strip makes it its own indicator: dark until a lever on the block it lies on is pulled, then
// glowing full, as a player sees by its light. Its site, south of the start, lies farther from every other check's lit
// strips than their light reaches.
function checkIndicator(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + 12, z + 12];
  const strip = `${column},${y + 1},${row}`;
  const lever = `${column + 1},${y},${row}`;
  must(node, `server setblock ${column} ${y} ${row} minecraft:stone; server give @p ${STRIP} 1; `
    + `server give @p minecraft:redstone 1; wait 5t; select 0; server tp @p ${column + 0.5} ${y + 1} ${row + 2.5} `
    + `180 45; wait 5t; place ${STRIP} ${strip}; wait ${USE_DELAY}; select 1; use ${strip} at 0.5,0.03,0.5; `
    + `wait ${USE_DELAY}; server setblock ${column + 1} ${y} ${row} minecraft:lever[face=wall,facing=east]; wait 5t`);
  const unpowered = must(node, `block ${strip} light`);
  const powered = must(node, `use ${lever}; wait 10t; block ${strip} light`);
  expect(unpowered.props?.glow === "dark" && unpowered.block_light === 0 && powered.props?.glow === "full"
    && powered.block_light === 12, "a strip dusted with redstone lights only while the block it lies on is powered",
    `unpowered ${unpowered.props?.glow} light ${unpowered.block_light}, lever pulled ${powered.props?.glow} light `
      + `${powered.block_light}`);
}

// A panel's armed alarm sees a zombie beside its run: a bell rings and the run pulses orange-red, as a player hears and
// sees. The world is made easy for the while, so the zombie stays; it stands still, and is gone again after.
function checkAlarm(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x + CONTROLLER_WEST, z - 6];
  const { run, panel } = layLitRun(node, column, y, panelAt);
  must(node, `use ${panel} at ${REDSTONE_TAB}; wait ${USE_DELAY}; use ${panel} at ${ALARM}; wait 10t; `
    + "server difficulty easy");
  const since = now(node);
  must(node, `server summon minecraft:zombie ${column - 2} ${y} ${run[1]} {NoAI:1b,PersistenceRequired:1b}; wait 30t`);
  const rang = played(node, "minecraft:block.bell.use", since).length;
  const strip = `@${column + 0.5},${y + 0.05},${run[2] + 0.5} r=0.04`;
  const pixels = must(node, `camera at ${column + 0.5},${y + 1.5},${run[2] + 1.5} look ${column + 0.5},${y},`
    + `${run[2] + 0.5}; wait 10t; pixels alarm=${strip}`);
  must(node, "camera reset; server kill @e[type=minecraft:zombie]; server difficulty peaceful");
  expect(rang > 0 && shows(pixels.alarm, "r"),
    "an armed panel's alarm rings and turns the run orange-red near a zombie",
    `${rang} bells, the run drawn ${rgb(pixels.alarm)}`);
}

// Where Jade's tooltip is looked for, as frame fractions from the top left (left, top, right, bottom): its lines at the
// top of the screen, however long their words; how many cells across and down it is measured in, each about half as
// wide and high as the swatch, so a few lie wholly in it; and how many more cells of a color its swatch must make.
const JADE_AREA = [0.38, 0, 0.62, 0.2];
const JADE_CELLS = [40, 16];
const JADE_SWATCH_CELLS = 2;

/** Jade's tooltip, cut into cells, as pixels regions named c0, c1, ... */
function jadeGrid() {
  const [across, down] = JADE_CELLS;
  return Array.from({ length: across * down }, (_, cell) => jadeCell(cell)).join(" ");
}

/** One cell of Jade's tooltip, as a pixels region named c<number>, counted along each row from the top left. */
function jadeCell(cell) {
  const [left, top, right, bottom] = JADE_AREA;
  const [across, down] = JADE_CELLS;
  const [width, height] = [(right - left) / across, (bottom - top) / down];
  const [x0, y0] = [left + (cell % across) * width, top + Math.floor(cell / across) * height];
  return `c${cell}=${[x0, y0, x0 + width, y0 + height].map((at) => at.toFixed(4)).join(",")}`;
}

/** How many of Jade's tooltip's cells measured are clearly red, and how many clearly blue. */
function jadeColors(pixels) {
  const cells = Object.entries(pixels).filter(([name]) => /^c\d+$/.test(name)).map(([, cell]) => cell);
  return { r: cells.filter((cell) => shows(cell, "r")).length, b: cells.filter((cell) => shows(cell, "b")).length };
}

// Looking at a strip of a run a panel lights, Jade's tooltip shows the panel's color as a swatch beside its mode: more
// of the tooltip's cells are clearly red while the panel is red than once it is blue, and more are clearly blue then.
// Counted against each other, the rest of the tooltip, the panel's many-colored picture and the blue name of the mod
// among it, counts alike both times. The player looks down at the run's far strip from close by, so the run and the
// panel stay below the tooltip on screen and only the ground, never the blue sky, lies behind it. The tooltip is part
// of the HUD, which this check alone shows.
function checkJade(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x + CONTROLLER_WEST, z - 14];
  const { run, panel } = layLitRun(node, column, y, panelAt);
  const look = `server tp @p ${column + 0.5} ${y} ${panelAt + 2.1} 180 45; wait 5t; `
    + `face ${column},${y},${run[3]} at 0.5,0.03,0.5; wait 20t; pixels ${jadeGrid()}`;
  const red = jadeColors(must(node, `option hud on; use ${panel} at ${RED_SWATCH}; wait 10t; ${look}`));
  must(node, `server tp @p ${column + 1.5} ${y} ${panelAt + 2.5} 180 50; wait 5t; use ${panel} at ${BLUE_SWATCH}; `
    + "wait 10t");
  const blue = jadeColors(must(node, look));
  expect(red.r - blue.r >= JADE_SWATCH_CELLS && blue.b - red.b >= JADE_SWATCH_CELLS,
    "Jade's tooltip on a strip a panel lights shows the panel's color, red and then blue",
    `panel red: ${red.r} red cells, ${red.b} blue; panel blue: ${blue.r} red, ${blue.b} blue`);
}

// How long a creative motor's piston takes to push a block two blocks and set it down, in ticks, with time to spare.
const PISTON_TICKS = 160;

// A strip on a block that a Create contraption moves goes along with it, its color and all, and is set down on the
// block again where the contraption stops: a mechanical piston, turned by a creative motor, pushes a stone with a red
// strip on it two blocks on.
function checkCreate(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const row = z - 24;
  const [piston, stone] = [x + 2, x + 3];
  must(node, `server setblock ${x} ${y} ${row} create:piston_extension_pole[facing=east]; `
    + `server setblock ${x + 1} ${y} ${row} create:piston_extension_pole[facing=east]; `
    + `server setblock ${stone} ${y} ${row} minecraft:stone; `
    + `server setblock ${stone} ${y + 1} ${row} ${STRIP}[path=0]{colour:"red"}; `
    + `server setblock ${piston} ${y} ${row} create:mechanical_piston[facing=east]; `
    + `server setblock ${piston} ${y + 1} ${row} create:creative_motor[facing=down]; wait ${PISTON_TICKS}t`);
  const [left, carried] = [stripAt(node, [stone, y + 1, row]), stripAt(node, [stone + 2, y + 1, row])];
  const color = carried === "none" ? "none" : must(node, `nbt ${stone + 2},${y + 1},${row} path=colour`).value;
  expect(left === "none" && carried !== "none" && color === "red",
    "a strip on a block a Create piston pushes goes along with it and keeps its color",
    `left behind ${left}, carried ${carried} in ${color}`);
}

// How far west and north of the player the run a piston carries lies, in blocks, clear of the other Create checks'
// sites; how many strips it has, north of the panel at its south end; how many extension poles the piston has behind
// it, so how far it pushes, in blocks; how fast its motor turns, in revolutions a minute: so slowly that the run moves
// a few hundredths of a block while it is watched, along its own length, so the point watched stays on a strip; and
// how long the piston is given to start pushing before it is watched, in ticks. Facing north, a piston takes its
// motor's turning from above only with its axis not along the first of the axes across it (axis_along_first=false).
const ABOARD_WEST = 8;
const ABOARD_NORTH = 32;
const ABOARD_STRIPS = 4;
const ABOARD_POLES = 2;
const ABOARD_RPM = 1;
const ABOARD_SETTLE = 40;

// A run's moving light goes on moving aboard a Create contraption (docs/plan.md 4.6, 8): a mechanical piston pushes a
// row of stone north, a panel on its south end showing a red chase and a run of strips north of it, and while the row
// moves, a strip still chases, as a player looking down on it sees. The motor is taken away after, which sets the row
// down.
function checkAboard(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, north] = [x - ABOARD_WEST, z - ABOARD_NORTH];
  const panelAt = north + ABOARD_STRIPS;
  const piston = panelAt + 1;
  const poles = Array.from({ length: ABOARD_POLES }, (_, pole) => `server setblock ${column} ${y} ${piston + 1 + pole} `
    + "create:piston_extension_pole[facing=north]").join("; ");
  must(node, `server fill ${column} ${y} ${north} ${column} ${y} ${panelAt} minecraft:stone; `
    + `server fill ${column} ${y + 1} ${north} ${column} ${y + 1} ${panelAt - 1} ${STRIP}[path=0]; `
    + `server setblock ${column} ${y + 1} ${panelAt} ${MOD_ID}:led_panel[face=floor,facing=north]`
    + `{colour:"red",mode:"chase"}; ${poles}; server setblock ${column} ${y} ${piston} `
    + "create:mechanical_piston[facing=north,axis_along_first=false]; "
    + `server setblock ${column} ${y + 1} ${piston} create:creative_motor[facing=down]{ScrollValue:${ABOARD_RPM}}; `
    + `wait ${ABOARD_SETTLE}t`);
  const strip = `@${column + 0.5},${y + 1.05},${north + 1.5} r=0.04`;
  const watch = Array.from({ length: CHASE_FRAMES }, () => `pixels frame=${strip}`)
    .join(`; wait ${CHASE_FRAME_TICKS}t; `);
  const frames = send(node, `camera at ${column + 0.5},${y + 2.5},${north + 3} look ${column + 0.5},${y + 1},`
    + `${north + 1.5}; wait 10t; ${watch}`).filter((reply) => reply.frame).map((reply) => reply.frame.r);
  const left = stripAt(node, [column, y + 1, north + 1]);
  must(node, `camera reset; server setblock ${column} ${y + 1} ${piston} minecraft:air`);
  const changed = frames.length ? Math.max(...frames) - Math.min(...frames) : 0;
  expect(left === "none" && changed >= CHASING, "a chasing run a Create piston pushes goes on chasing while it moves",
    `the strip watched ${left === "none" ? "aboard" : "still in the world"}, chasing red ${frames.join(" ")}`);
}

// How fast the creative motors turn the bearings, in revolutions a minute: slowly, so a wheel stopped by the tick stops
// well within the eighth of a turn either side of a quarter that a bearing rounds to as it sets its blocks down; and
// how long a bearing takes to turn a quarter at that speed, in ticks, as it turns 0.3 degrees a tick for each
// revolution a minute.
const BEARING_RPM = 4;
const QUARTER_TURN_TICKS = 75;
// The paths of a strip lying up a block's north face and across it, and of one lying north to south along a block's top
// and its bottom and east to west across its top, by their numbers in the frozen path table.
const UP_THE_FACE = stripPaths().indexOf("south:down south:up");
const ACROSS_THE_FACE = stripPaths().indexOf("south:west south:east");
const ALONG_THE_TOP = stripPaths().indexOf("down:north down:south");
const ALONG_THE_BOTTOM = stripPaths().indexOf("up:north up:south");
const ACROSS_THE_TOP = stripPaths().indexOf("down:west down:east");
// Where a panel's red swatch is on its face, from the face's top left corner, across and down, in blocks, as RED_SWATCH
// touches it; and how far its face stands out from what it hangs on, in blocks (PanelFace.THICKNESS).
const SWATCH = [0.123, 0.172];
const PANEL_THICKNESS = 1 / 16;

// A strip and a panel on a wheel that a Create bearing turns round a level axis lie as the wheel turned them once it
// stops and sets them down, as on a turntable. Before two bearings facing north, each turning a white concrete block:
// a red strip running up the first block's face runs across it after a quarter turn, as a player in front sees; after
// a half turn of the second, the red strip that lay along its bottom lies along its top, the panel that lay on its top
// hangs under it, and the panel on its face is upside down, each panel's red swatch where the wheel took it, as a
// player below and one in front see. And on a bearing facing up, a red strip lying north to south over its block runs
// east to west after a quarter turn. Each bearing stops as its motor is taken away.
function checkBearing(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const row = z - 32;
  const [quarter, half, turntable] = [x, x + 3, x + 6];
  const wheel = (column) => `server setblock ${column} ${y + 2} ${row} create:mechanical_bearing[facing=north]; `
    + `server setblock ${column} ${y + 2} ${row - 1} minecraft:white_concrete`;
  const red = (at, path) => `server setblock ${at.join(" ")} ${STRIP}[path=${path}]{colour:"red"}`;
  const panel = (at, face) => `server setblock ${at.join(" ")} ${MOD_ID}:led_panel[face=${face},facing=north]`;
  const motor = (at, facing) => `server setblock ${at} create:creative_motor[facing=${facing}]`
    + `{ScrollValue:${BEARING_RPM}}`;
  const [quarterMotor, halfMotor, turntableMotor] = [`${quarter} ${y + 2} ${row + 1}`, `${half} ${y + 2} ${row + 1}`,
    `${turntable} ${y} ${row}`];
  const [onTop, onFace] = [[half, y + 3, row - 1], [half, y + 2, row - 2]];
  must(node, `${wheel(quarter)}; ${red([quarter, y + 2, row - 2], UP_THE_FACE)}; ${wheel(half)}; `
    + `${red([half, y + 1, row - 1], ALONG_THE_BOTTOM)}; ${panel(onTop, "floor")}; ${panel(onFace, "wall")}; `
    + `server setblock ${turntable} ${y + 1} ${row} create:mechanical_bearing[facing=up]; `
    + `server setblock ${turntable} ${y + 2} ${row} minecraft:white_concrete; `
    + `${red([turntable, y + 3, row], ALONG_THE_TOP)}; wait 5t; `
    + `${motor(quarterMotor, "north")}; ${motor(halfMotor, "north")}; ${motor(turntableMotor, "up")}; `
    + `wait ${QUARTER_TURN_TICKS}t; server setblock ${quarterMotor} minecraft:air; `
    + `server setblock ${turntableMotor} minecraft:air; wait ${QUARTER_TURN_TICKS}t; `
    + `server setblock ${halfMotor} minecraft:air; wait 20t`);
  const paths = [[quarter, y + 2, row - 2], [half, y + 3, row - 1], [turntable, y + 3, row]]
    .map((at) => stripAt(node, at));
  const hanging = [[half, y + 1, row - 1], onFace].map((at) => must(node, `block ${at.join(",")}`).props ?? {})
    .map((props) => `${props.face} facing ${props.facing} turned ${props.turn ?? "never"}`);
  const face = (across, up) => `@${quarter + across},${y + 2 + up},${row - 1.05} r=0.03`;
  const quartered = must(node, `camera at ${quarter + 0.5},${y + 2.5},${row - 4} look ${quarter + 0.5},${y + 2.5},`
    + `${row - 1.05}; wait 20t; pixels west=${face(0.2, 0.5)} east=${face(0.8, 0.5)} up=${face(0.5, 0.8)}`);
  // A half turn round the wheel's axis, north to south through the block's middle, takes a point in a block on it,
  // given before the turn from the block's corner, to as far from the east as it lay from the west, and from the
  // bottom as it lay from the top.
  const halfTurned = ([column, height, along], [fromWest, fromBottom, fromNorth]) => `@${column + 1 - fromWest},`
    + `${height + 1 - fromBottom},${along + fromNorth} r=0.03`;
  const underneath = halfTurned([half, y + 1, row - 1], [SWATCH[0], PANEL_THICKNESS, SWATCH[1]]);
  const upsideDown = halfTurned(onFace, [1 - SWATCH[0], 1 - SWATCH[1], 1 - PANEL_THICKNESS]);
  const below = must(node, `camera at ${half + 0.5},${y + 0.2},${row - 0.5} look ${half + 0.5},${y + 2},`
    + `${row - 0.5}; wait 20t; pixels swatch=${underneath}`);
  const front = must(node, `camera at ${half + 0.5},${y + 2.5},${row - 4} look ${half + 0.5},${y + 2.5},`
    + `${row - 1}; wait 20t; pixels swatch=${upsideDown}`);
  const top = (across, along) => `@${turntable + across},${y + 3.05},${row + along} r=0.03`;
  const above = must(node, `camera at ${turntable + 0.5},${y + 5},${row + 1.5} look ${turntable + 0.5},${y + 3.05},`
    + `${row + 0.5}; wait 20t; pixels west=${top(0.2, 0.5)} east=${top(0.8, 0.5)} north=${top(0.5, 0.2)}`);
  must(node, "camera reset");
  const wanted = [ACROSS_THE_FACE, ALONG_THE_TOP, ACROSS_THE_TOP].map((number) => stripPaths()[number]);
  expect(paths.every((path, i) => path === wanted[i]) && hanging[0] === "ceiling facing south turned 0"
    && hanging[1] === "wall facing north turned 2" && shows(quartered.west, "r") && shows(quartered.east, "r")
    && !shows(quartered.up, "r") && shows(below.swatch, "r") && shows(front.swatch, "r") && shows(above.west, "r")
    && shows(above.east, "r") && !shows(above.north, "r"),
    "a strip and a panel on a wheel a Create bearing turns round a level axis lie as it turned them, as on a turntable",
    `quarter turn: strip ${paths[0]}, drawn ${rgb(quartered.west)} and ${rgb(quartered.east)} across, `
      + `${rgb(quartered.up)} up; half turn: strip ${paths[1]}, panels ${hanging.join(" and ")}, their red swatches `
      + `drawn ${rgb(below.swatch)} and ${rgb(front.swatch)}; turntable: strip ${paths[2]}, drawn ${rgb(above.west)} `
      + `and ${rgb(above.east)} across, ${rgb(above.north)} along`);
}

// A strip and a panel are picked up whole by a player sneaking with Create's wrench, as Create's own blocks are: each
// stands on a stone in a row of its own, the panel lying on it, and a player in survival, who keeps what the wrench
// picks up, uses the wrench on each from arm's length while sneaking.
function checkWrench(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const row = z - 28;
  const [strip, panel] = [`${x},${y + 1},${row}`, `${x + 2},${y + 1},${row}`];
  must(node, `server setblock ${x} ${y} ${row} minecraft:stone; server setblock ${x + 2} ${y} ${row} minecraft:stone; `
    + `server setblock ${strip.replaceAll(",", " ")} ${STRIP}[path=0]; `
    + `server setblock ${panel.replaceAll(",", " ")} ${MOD_ID}:led_panel[face=floor,facing=north]; `
    + "server give @p create:wrench 1; server gamemode survival @p; wait 5t; select 0; "
    + `server tp @p ${x + 1.5} ${y} ${row + 1.5} 180 60; wait 5t; use ${strip} at 0.5,0.03,0.5 sneak; `
    + `wait ${USE_DELAY}; use ${panel} at 0.5,0.0625,0.5 sneak; wait ${USE_DELAY}`);
  const rows = must(node, "inv").rows ?? [];
  must(node, "server gamemode creative @p");
  const kept = (item) => rows.some((held) => held.item === item);
  const gone = [strip, panel].map((at) => must(node, `block ${at}`).id === "air");
  expect(gone.every(Boolean) && kept(STRIP) && kept(`${MOD_ID}:led_panel`),
    "a strip and a panel are picked up whole with Create's wrench, sneaking",
    `blocks gone ${gone.join(", ")}; inventory ${rows.map((held) => held.item).join(", ")}`);
}

// How much nearer than a second, in ticks, two changes of a run's color may come while a computer flips it every
// tick, for the frames' spacing; how many frames are watched, and how many ticks apart.
const COMPUTER_PACE = 18;
const COMPUTER_FRAMES = 50;
const COMPUTER_FRAME_TICKS = 2;
// How long after the frames the flipping program may still run, in ticks: what is typed meanwhile is lost to it.
const COMPUTER_LOOP_END = 80;
// How many frames of a breathing run are watched, as many ticks apart as a chase's, so its brightest is among them.
const BREATH_FRAMES = 12;

// A computer beside a panel works it through CC:Tweaked as a player types Lua into it: the run turns blue when the
// program asks; and a program asking every other tick for red or blue by turns every 7 ticks, which unpaced would
// switch the run's color three times a second, changes it, but never twice in a second, as the flashing limits ask.
// Its turns fall out of step with the panel's once a second, so the run does change. Last, it sets the run's own
// colors strip by strip, red beside the panel and lime next, and the run shows them, still and breathing.
function checkComputer(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x - CONTROLLER_WEST, z - 22];
  const { run } = layLitRun(node, column, y, panelAt);
  const computer = `${column + 2},${y},${panelAt}`;
  const strip = `@${column + 0.5},${y + 0.05},${run[1] + 0.5} r=0.04`;
  const camera = `camera at ${column + 0.5},${y + 1.5},${run[1] + 1.5} look ${column + 0.5},${y},${run[1] + 0.5}`;
  must(node, `server setblock ${computer.replaceAll(",", " ")} computercraft:computer_normal[facing=south]; `
    + `wait 5t; use ${computer}; wait 20t; type lua; key enter; wait 5t; type p = peripheral.find("led_panel"); `
    + `key enter; type p.setColor("blue"); key enter; wait 30t; key escape; ${camera}; wait 5t`);
  const blue = must(node, `pixels blue=${strip}`).blue;
  must(node, `camera reset; use ${computer}; wait 10t; `
    + "type for i = 1, 60 do p.setColor(math.floor(os.clock() / 0.35) % 2 == 0 and \"red\" or \"blue\") "
    + "sleep(0) end; key enter; "
    + `key escape; wait 2t; ${camera}; wait 3t`);
  const colors = must(node, `sample pixels s=${strip} every ${COMPUTER_FRAME_TICKS}t x${COMPUTER_FRAMES}`).rows
    .map((row) => (shows(row.s, "r") ? "r" : "b"));
  const near = (step) => `@${column + 0.5},${y + 0.05},${run[3 - step] + 0.5} r=0.04`;
  const pixels = must(node, `camera reset; wait ${COMPUTER_LOOP_END}t; use ${computer}; wait 10t; `
    + `type p.setPixels({"red", "lime"}); key enter; `
    + `wait 50t; key escape; ${camera}; wait 5t; pixels first=${near(0)} second=${near(1)}`);
  const breaths = must(node, `camera reset; use ${computer}; wait 10t; type p.setMode("breathe"); key enter; `
    + `wait 50t; key escape; ${camera}; wait 5t; sample pixels first=${near(0)} second=${near(1)} `
    + `every ${CHASE_FRAME_TICKS}t x${BREATH_FRAMES}`).rows;
  const brightest = (name) => breaths.map((row) => row[name]).reduce((most, frame) => (frame.luma > most.luma ? frame
    : most));
  const breathing = { first: brightest("first"), second: brightest("second") };
  must(node, "camera reset");
  const changes = colors.flatMap((color, frame) => (frame > 0 && color !== colors[frame - 1] ? [frame] : []));
  const nearest = Math.min(...changes.slice(1).map((frame, i) => (frame - changes[i]) * COMPUTER_FRAME_TICKS));
  expect(shows(blue, "b") && changes.length > 0 && nearest >= COMPUTER_PACE && shows(pixels.first, "r")
    && shows(pixels.second, "g") && shows(breathing.first, "r") && shows(breathing.second, "g"),
    "a computer turns a panel's run blue, changes its color at most once a second, and colors it strip by strip",
    `drawn ${rgb(blue)}; colors ${colors.join("")}, changes at least ${nearest} ticks apart; strips drawn `
      + `${rgb(pixels.first)} and ${rgb(pixels.second)}, breathing ${rgb(breathing.first)} and `
      + `${rgb(breathing.second)}`);
}

// How far the ship is moved, east, up and south, in blocks, and how long it is given to come to rest again, in ticks.
const SHIP_MOVE = [8, 3, 0];
const SHIP_REST = 60;

// A run aboard a Sable ship keeps its chase drawn in place: a run set chasing in red, its panel and the concrete under
// them are assembled into a ship, which is moved off, and a strip aboard, where it is now, is drawn red and chasing.
function checkSable(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x - CONTROLLER_WEST, z + 12];
  const { run, panel } = layLitRun(node, column, y, panelAt);
  must(node, `use ${panel} at ${RED_SWATCH}; wait ${USE_DELAY}; use ${panel} at ${SUN_TAB}; wait ${USE_DELAY}; `
    + `use ${panel} at ${CHASE}; wait 10t; server tp @p ${column + 0.5} ${y} ${run[0] + 6.5} 180 30; wait 5t; `
    + `server sable assemble area ${column - 1} ${y - 1} ${panelAt - 1} ${column + 3} ${y} ${run[0] + 1}; wait 20t`);
  const ship = must(node, "sable:list 32").rows?.[0]?.id;
  must(node, `server sable physics translation ${ship} add ${SHIP_MOVE.join(" ")} global; wait ${SHIP_REST}t`);
  const [sx, sy, sz] = must(node, `sable:find ${ship} ${STRIP} 1`).rows[0].world;
  const strip = `@${sx},${sy - 0.45},${sz} r=0.04`;
  const frames = must(node, `camera at ${sx},${sy + 1},${sz + 1} look ${sx},${sy - 0.45},${sz}; wait 10t; `
    + `sample pixels s=${strip} every ${CHASE_FRAME_TICKS}t x${CHASE_FRAMES}`).rows.map((row) => row.s);
  must(node, "camera reset");
  const reds = frames.map((frame) => frame.r);
  expect(sx >= column + SHIP_MOVE[0] && frames.some((frame) => shows(frame, "r"))
    && Math.max(...reds) - Math.min(...reds) >= CHASING,
    "a run chasing in red aboard a Sable ship, moved off, is drawn chasing where the ship now is",
    `a strip aboard at ${sx},${sy},${sz}, its red ${reds.join(" ")}`);
}

// How many stacks of stone the chest holds, of its 27, so a Stockpile Switch reads it a little less than half full;
// and how long a Display Link is given to read it and send its bar, in ticks.
const CHEST_STACKS = 13;
const DISPLAY_TICKS = 120;

// A Create Display Link sends a panel set to gauge how full a chest is, as a Stockpile Switch reads it, as a progress
// bar as long as the run: a little less than half full, its bar a strip lit of four, so the strip beside the panel is
// drawn bright red and the run's far end dim.
function checkDisplay(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x + CONTROLLER_WEST, z - 22];
  const { run, panel } = layLitRun(node, column, y, panelAt);
  must(node, `use ${panel} at ${RED_SWATCH}; wait ${USE_DELAY}; use ${panel} at ${REDSTONE_TAB}; wait ${USE_DELAY}; `
    + `use ${panel} at ${GAUGE}; wait 10t; `
    + `server setblock ${column + 1} ${y} ${panelAt - 3} minecraft:chest[facing=south]; `
    + `server setblock ${column + 1} ${y} ${panelAt - 2} create:stockpile_switch[facing=north]; `
    + `server setblock ${column + 2} ${y} ${panelAt - 2} create:display_link[facing=east]{TargetOffset:[I\\;-1,0,2],`
    + 'TargetLine:0,Source:{Id:"create:fill_level",Mode:1}}; '
    + Array.from({ length: CHEST_STACKS }, (_, slot) => `server item replace block ${column + 1} ${y} ${panelAt - 3} `
      + `container.${slot} with minecraft:stone 64`).join("; ")
    + `; wait ${DISPLAY_TICKS}t`);
  const read = Number(must(node, `nbt ${panel} path=displayed`).value);
  const strip = (at) => `@${column + 0.5},${y + 0.05},${at + 0.5} r=0.04`;
  const pixels = must(node, `camera at ${column + 0.5},${y + 2},${panelAt - 1} look ${column + 0.5},${y},${run[1]}; `
    + `wait 10t; pixels near=${strip(run[3])} far=${strip(run[0])}`);
  must(node, "camera reset");
  expect(read > 0 && read < 1 && shows(pixels.near, "r") && pixels.far.r < pixels.near.r / 2,
    "a Display Link's bar of how full a chest is lights that share of a gauge's run",
    `the panel read ${read}; drawn ${rgb(pixels.near)} beside it, ${rgb(pixels.far)} at the far end`);
}

// How bright, 0-255, a warm white strip's red must be drawn at midnight to be drawn at full brightness, as its glowing
// face is; one lit only by its own light, as a lamp lights a block, is drawn darker.
const FULLBRIGHT_RED = 240;

// The least share of a strip's red glowing full that one glowing mid, and one glowing low, are drawn with, so a dim
// strip still looks lit: drawn at three quarters and half, as they were to 0.1.0-alpha.4, the low strip read as a dark
// bar under the wall its own light lit brighter (Jan, 23 Nov 2026).
const MID_DRAWN = 0.85;
const LOW_DRAWN = 0.7;
// How far apart along the row the strips glowing full, mid and low lie, in blocks, so each is read alone.
const GLOWS_APART = 2;

// A strip is drawn at full brightness, however dark round it, and nearly so at a dim glow: warm white strips laid on
// gray concrete at midnight, far from every other check's lights, one glowing full as laid, one mid and one low, the
// first drawn as bright as by day and the dim ones not much darker.
function checkGlows(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - 8, z + 20];
  const [midAt, lowAt] = [column - GLOWS_APART, column + GLOWS_APART];
  must(node, `server time set 18000; server fill ${midAt} ${y - 1} ${row} ${lowAt} ${y - 1} ${row} `
    + `minecraft:gray_concrete; server give @p ${STRIP} 1; wait 5t; select 0; `
    + `server tp @p ${column + 0.5} ${y} ${row + 2.5} 180 50; wait 5t; place ${STRIP} ${column},${y},${row}; `
    + `server setblock ${midAt} ${y} ${row} ${STRIP}[path=0,glow=mid]; `
    + `server setblock ${lowAt} ${y} ${row} ${STRIP}[path=0,glow=low]; wait 10t`);
  const drawn = (at) => must(node, `camera at ${at + 0.5},${y + 1.5},${row + 1.5} look ${at + 0.5},${y},${row + 0.5}; `
    + `wait 20t; pixels strip=@${at + 0.5},${y + 0.05},${row + 0.5} r=0.04`).strip;
  const [full, mid, low] = [column, midAt, lowAt].map(drawn);
  must(node, "camera reset; server time set 1000");
  expect(full.r >= FULLBRIGHT_RED, "a warm white strip is drawn at full brightness at midnight", `drawn ${rgb(full)}`);
  expect(mid.r >= MID_DRAWN * full.r && low.r >= LOW_DRAWN * full.r,
    "a strip glowing mid or low is drawn nearly as bright as one glowing full, so it still looks lit",
    `drawn ${rgb(full)} full, ${rgb(mid)} mid, ${rgb(low)} low`);
}

// Where the dimmer check's run lies, west and south of the player, in blocks; how many blocks of dust its weakest
// signal runs through to its panel from a block of redstone, each taking one from it; and how much redder, 0-255, the
// floor beside its run must be drawn at the strongest signal than at the weakest, for its light to follow the signal:
// about half the least seen, 77 without Luminel on 1.21.11-neoforge, 85 with it on 1.21.1-fabric (23 Nov 2026).
const DIMMER_WEST = 40;
const DIMMER_SOUTH = 60;
const WEAKEST_DUST = 15;
const DIMMER_LIGHT_FALLS = 35;

// A run a redstone dimmer lights is painted no dimmer than one glowing low, however weak the signal, while its light
// follows the signal down (docs/plan.md 5, Jan, 23 Nov 2026): a red run of four on gray concrete at midnight, its
// panel set to dimmer and fed signal 1 through a line of dust from a block of redstone, then signal 15 from a block of
// redstone beside it, its strip and the floor beside it read from above each time. Painted at the signal's share, as to
// 0.1.0-alpha.4, the run at signal 1 was drawn nearly black.
function checkDimmer(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - DIMMER_WEST, z + DIMMER_SOUTH];
  const [middle, source] = [row + 2.5, column + 2 + WEAKEST_DUST];
  must(node, `server fill ${column - 2} ${y - 1} ${row - 1} ${source + 1} ${y - 1} ${row + 4} minecraft:gray_concrete; `
    + `server fill ${column} ${y} ${row} ${column} ${y} ${row + 3} ${STRIP}[path=0]; `
    + `server setblock ${column + 1} ${y} ${row} ${MOD_ID}:led_panel[face=floor,facing=north]`
    + `{colour:"red",redstone:"dimmer"}; `
    + `server fill ${column + 2} ${y} ${row} ${source - 1} ${y} ${row} minecraft:redstone_wire; `
    + `server setblock ${source} ${y} ${row} minecraft:redstone_block; server time set 18000; wait 60t`);
  const read = () => must(node, `camera at ${column + 0.5},${y + HALO_CAMERA_HEIGHT},${middle} `
    + `look ${column + 0.5},${y},${middle - 0.01}; wait 20t; `
    + `pixels strip=@${column + 0.5},${y + 0.05},${middle} r=0.03 `
    + `floor=@${column + BESIDE_STRIP[1]},${y + ON_FLOOR},${middle} r=0.01`);
  const weak = read();
  must(node, `server setblock ${column + 2} ${y} ${row} minecraft:redstone_block; wait 60t`);
  const strong = read();
  must(node, "camera reset; server time set 1000");
  expect(weak.strip.r >= LOW_DRAWN * strong.strip.r && strong.floor.r - weak.floor.r >= DIMMER_LIGHT_FALLS,
    "a run a dimmer lights at signal 1 is painted nearly as bright as at 15, as a low glow is, while its light dims",
    `the strip drawn ${rgb(weak.strip)} at signal 1, ${rgb(strong.strip)} at 15; the floor beside it `
      + `${rgb(weak.floor)} and ${rgb(strong.floor)}`);
}

// Where the settings check's slider of the colored light's reach stands once clicked at its middle, in blocks: half
// way from 1 to 12, 6.5, rounded up.
const SETTINGS_REACH = 7;
// How much of the labels the settings check saw on its way it says when it fails, in characters.
const SEEN_SHOWN = 600;

// The widget of a screen, among the rows Blockpilot's screen lists, whose label matches, or nothing.
function widgetLabeled(screen, pattern) {
  return (screen.rows ?? []).find((widget) => pattern.test(widget.label ?? ""));
}

// A player's own settings open from the mod list (docs/plan.md 4.6, Jan, 23 Nov 2026): from the pause menu, Mods, then
// Glowline (from 26.3 its row says "Mod Glowline with version ..."), then its Config button opens Glowline's settings,
// whose slider of the colored light's reach, clicked at its middle, stands at 7 blocks, says so and keeps it in
// config/glowline-client.json; Done goes back to the mod list. The reach is put back to the default after.
function checkSettings(node) {
  const seen = [];
  const press = (pattern) => {
    const screen = must(node, "screen");
    seen.push((screen.rows ?? []).map((row) => row.label));
    const widget = widgetLabeled(screen, pattern);
    if (widget) {
      must(node, `click ${widget.key}; wait 20t`);
    }
    return widget;
  };
  try {
    must(node, "key press escape; wait 20t");
    const found = [/^Mods$/, /^(Mod )?Glowline\b/, /^Config$/].map(press);
    const slider = widgetLabeled(must(node, "screen"), /^Colored light reach/);
    if (slider) {
      must(node, `click ${slider.key}; wait 10t`);
    }
    const moved = slider && widgetLabeled(must(node, "screen"), /^Colored light reach/);
    const file = join(nodeDir(node), "run", "config", "glowline-client.json");
    const kept = existsSync(file) ? JSON.parse(readFileSync(file, "utf8")) : {};
    const done = press(/^Done$/);
    expect(found.every(Boolean) && moved?.label.includes(`${SETTINGS_REACH} blocks`)
        && kept.lightReach === `${SETTINGS_REACH}` && done,
      "the mod list's Config button opens Glowline's settings, whose reach slider keeps where it is set",
      `found ${JSON.stringify(found.map((widget) => widget?.label ?? null))}, the slider `
        + `${JSON.stringify(slider?.label)} then ${JSON.stringify(moved?.label)}, kept ${JSON.stringify(kept)}, `
        + `Done ${JSON.stringify(done?.label)}; the screens' labels ${JSON.stringify(seen).slice(0, SEEN_SHOWN)}`);
  } finally {
    send(node, `?close; ?wait 10t; ?close; ?wait 10t; ?close; ?wait 10t; ?cmd glowline reach ${CHECKS_REACH}`);
  }
}

// A long run, the longest a panel walks (the server's bound, 256 strips), laid back and forth on the floor: how many
// rows it has, and how many strips each row; and the paths of a row's strips by their ends, along the row and, at each
// end, turning into the row before it (north) or the next one (south).
const LONG_RUN_ROWS = 16;
const LONG_RUN_ROW = 16;
const LONG_RUN_PATHS = stripPaths().map((path) => path.split(" "));
const pathBetween = (...ends) => LONG_RUN_PATHS.findIndex((path) => ends.every((end) => path.includes(end)));
const ALONG_ROW = pathBetween("down:west", "down:east");

/**
 * The paths of the strips at a row's two ends, west and east, in a long run laid back and forth: the run goes east
 * along the even rows and west along the odd ones, so each row turns into the next at the end it reaches, and out of
 * the one before at the end it starts from; the first row starts, and the last ends, straight along the row.
 */
function longRunEnds(row) {
  const goingEast = row % 2 === 0;
  const [starts, reaches] = goingEast ? ["west", "east"] : ["east", "west"];
  const turn = (side, toward) => pathBetween(`down:${toward}`, `down:${side === "west" ? "east" : "west"}`);
  const ends = {
    [starts]: row > 0 ? turn(starts, "north") : ALONG_ROW,
    [reaches]: row < LONG_RUN_ROWS - 1 ? turn(reaches, "south") : ALONG_ROW,
  };
  return [ends.west, ends.east];
}

/**
 * Lays a long run on the floor, its first row along a row of the world from a column eastward and each next row south
 * of it, with an LED Panel lying on the floor at the first strip's west end, facing north; where the panel is.
 */
function layLongRun(node, column, y, row) {
  const east = column + LONG_RUN_ROW - 1;
  const rows = Array.from({ length: LONG_RUN_ROWS }, (_, at) => {
    const [west, eastEnd] = longRunEnds(at);
    return `server fill ${column + 1} ${y} ${row + at} ${east - 1} ${y} ${row + at} ${STRIP}[path=${ALONG_ROW}]; `
      + `server setblock ${column} ${y} ${row + at} ${STRIP}[path=${west}]; `
      + `server setblock ${east} ${y} ${row + at} ${STRIP}[path=${eastEnd}]`;
  });
  must(node, `${rows.join("; ")}; `
    + `server setblock ${column - 1} ${y} ${row} ${MOD_ID}:led_panel[face=floor,facing=north]`);
  return `${column - 1},${y},${row}`;
}

// How far west of the player the clocked run lies, in blocks, beyond the light of every other check's strips; how long
// its cost is measured, in seconds; the most a server tick may take on average meanwhile, in milliseconds; the most
// times a second clients may be told of the panel; and the least time between two changes redstone makes to the light
// a run gives off, in seconds (PanelBlockEntity's GLOW_GAP_TICKS).
const CLOCK_WEST = 56;
const CLOCK_SECONDS = 10;
const CLOCK_MSPT = 5;
const PANEL_TOLD_PER_S = 4;
const GLOW_GAP_SECONDS = 2;

// A fast clock on a long run costs next to nothing (docs/plan.md 5, M3): a long run whose panel is set to switch, fed
// by an observer clock through redstone dust, flickers as the signal does, but the light its strips give off, their
// block states, which clients mesh and light anew, follows the signal at most once every two seconds, the panel tells
// clients at most four times a second, and the server ticks lightly. Section rebuilds are reported, not judged: how
// many the clock's own blocks cause differs by version. The clock is taken away after.
function checkClock(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - CLOCK_WEST, z + 30];
  const panel = layLongRun(node, column, y, row);
  const [wire, ...clock] = [column - 2, column - 3, column - 4].map((at) => `${at} ${y} ${row}`);
  must(node, `server tp @p ${column - 0.5} ${y} ${row + 2.5} 180 50; wait 20t; use ${panel} at ${REDSTONE_TAB}; `
    + `wait ${USE_DELAY}; use ${panel} at ${SWITCH}; wait 10t; server setblock ${wire} minecraft:redstone_wire; `
    + `server setblock ${clock[0]} minecraft:observer[facing=west]; `
    + `server setblock ${clock[1]} minecraft:observer[facing=east]; wait 40t`);
  const summary = must(node, `perf ${CLOCK_SECONDS}s clock`, CLOCK_SECONDS + REPLY_SECONDS).summary;
  must(node, `server setblock ${clock[1]} minecraft:air; server setblock ${clock[0]} minecraft:air`);
  const [strips, told, dust, observers] = [STRIP, `${MOD_ID}:led_panel`, "redstone_wire", "observer"]
    .map((block) => changesPerSecond(summary, block));
  const busiestStrip = Math.max(0, ...summary.server.block_change_positions
    .filter((change) => change.block === STRIP).map((change) => change.count));
  const mostRelit = Math.floor(summary.duration_s / GLOW_GAP_SECONDS) + 1;
  const { mspt } = summary.server;
  const rebuilds = summary.client.sections.per_s;
  expect(busiestStrip <= mostRelit && told <= PANEL_TOLD_PER_S && mspt.avg <= CLOCK_MSPT,
    "a fast clock on a panel's long run relights a strip at most every two seconds, tells clients four times a "
      + "second and costs little",
    `busiest strip changed ${busiestStrip} times in ${summary.duration_s} s (${strips} strip changes/s), panel told `
      + `${told}/s, server ${mspt.avg} ms a tick, ${rebuilds} section rebuilds/s for the clock's ${dust + observers} `
      + "changes/s");
}

/** How many times a second a capture saw the server send clients a change to a kind of block or its block entity. */
function changesPerSecond(summary, block) {
  return summary.server.block_changes.find((change) => change.block === block)?.per_s ?? 0;
}

// How far west and north of the player the fading check's run lies, in blocks, beyond every other check's light, which
// reaches 12 blocks; how many client ticks it reads the run for, once a tick; the least a strip's red must swing over
// that time, 0-255, to be seen changing at all; and the most of its swing it may change by in a tick, as a share.
// Fading over four ticks, it changes by about a quarter of its swing a tick; switched in a frame, by all of it.
const FADES_WEST = 40;
const FADES_NORTH = 20;
const FADES_TICKS = 60;
const FADES_SWING = 40;
const FADES_STEEPEST = 0.5;

// How far south of the player the corner fading check's run lies, in blocks, as far west as the fading check's and
// beyond every other check's light; and the path of a corner strip lying straight along the edge where a floor meets a
// west wall.
const CORNER_FADES_SOUTH = 4;
const ALONG_THE_FOOT = "down-west:north down-west:south";

// A panel set to switch on a fast clock fades its run rather than switching it in a frame (docs/plan.md 4.5): a red run
// of strips on the floor, its strip, lit and dark by turns, never changing by more than half its swing in a tick.
function checkFades(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - FADES_WEST, z - FADES_NORTH];
  const run = `server fill ${column} ${y} ${row} ${column} ${y} ${row + 3} ${STRIP}[path=0]`;
  expectFades(node, column, y, row, run, [column + 0.5, y + 0.05],
    "a panel set to switch on a fast clock fades its run in and out, never switching it in a frame");
}

// So it fades a run of corner strips (docs/plan.md 3, 4.5): a red run of them tucked into the edge where the floor
// meets a stone wall west of them, the top of a bar, lit and dark by turns, never changing by more than half its swing
// in a tick, as it would where the run's own light, cast a little way out of its corner, lit the bar too.
function checkCornerFades(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - FADES_WEST, z + CORNER_FADES_SOUTH];
  const run = `server fill ${column - 1} ${y} ${row} ${column - 1} ${y + 1} ${row + 3} minecraft:stone; `
    + `server fill ${column} ${y} ${row} ${column} ${y} ${row + 3} `
    + `${CORNER}[path=${cornerPaths().indexOf(ALONG_THE_FOOT)}]`;
  expectFades(node, column, y, row, run, [column + CORNER_DEPTH / 2, y + CORNER_DEPTH - 0.005],
    "a panel set to switch on a fast clock fades a run of corner strips in and out, never switching it in a frame");
}

/**
 * Has a red run of four, laid north from a row in a column by a script, faded by a panel set to switch, lying on the
 * floor east of the run's north end, fed by an observer clock through redstone dust; watches a spot on its middle, so
 * far across and so high, from above, every tick for three seconds; and expects it, lit and dark by turns, never to
 * change by more than half its swing in a tick. Read by day, so the light the strips give off, which follows the clock
 * by steps every two seconds, does not show on them; a key pressed first, as a game that has had no key or click for
 * ten minutes draws ten frames a second, too few to see a fade of four ticks in (on a 26.3-fabric client kept that
 * long, these checks alone read 108 to 111 a tick, each frame shown for two ticks, and 55 to 59 once a key was
 * pressed, 16 Nov 2026). The clock is taken away after.
 */
function expectFades(node, column, y, row, run, [across, height], what) {
  const end = row + 3;
  const middle = row + 2.5;
  const clock = [column + 3, column + 4].map((at) => `${at} ${y} ${row}`);
  must(node, `server fill ${column - 2} ${y - 1} ${row - 1} ${column + 5} ${y - 1} ${end + 1} `
    + `minecraft:gray_concrete; ${run}; server setblock ${column + 1} ${y} ${row} `
    + `${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red",redstone:"switch"}; `
    + `server setblock ${column + 2} ${y} ${row} minecraft:redstone_wire; `
    + `server setblock ${clock[0]} minecraft:observer[facing=east]; `
    + `server setblock ${clock[1]} minecraft:observer[facing=west]; wait 40t`);
  try {
    const strip = `pixels strip=@${across},${height},${middle} r=0.03`;
    const reds = must(node, `camera at ${column + 0.5},${y + HALO_CAMERA_HEIGHT},${middle} look ${across},${y},`
      + `${middle - 0.01}; key press left_shift; wait 20t; sample ${strip} every 1t x${FADES_TICKS} clock=client`,
    REPLY_SECONDS + FADES_TICKS / 20).rows.map((tick) => tick.strip.r);
    const swing = Math.max(...reds) - Math.min(...reds);
    const steepest = Math.max(...reds.slice(1).map((red, at) => Math.abs(red - reds[at])));
    expect(swing >= FADES_SWING && steepest <= FADES_STEEPEST * swing, what,
      `the strip's red drawn between ${Math.min(...reds)} and ${Math.max(...reds)} over ${reds.length} ticks, `
        + `changing by at most ${steepest.toFixed(1)} a tick`);
  } finally {
    send(node, `?camera reset; ?server setblock ${clock[0]} minecraft:air; ?server setblock ${clock[1]} minecraft:air`);
  }
}

// How far east and south of the player the Rainbow run lies, in blocks, beyond the light of every other check's
// strips; how long its cost is measured, in seconds; the most it may add to the server's 99th-percentile tick, in
// milliseconds (docs/plan.md 9); and where the camera looks down on the whole run from, beside and above its middle.
const RAINBOW_EAST = 8;
const RAINBOW_SOUTH = 44;
const PERF_SECONDS = 10;
const RAINBOW_ADDS_MS = 1;
const OVER_THE_RUN = [8, 14, 24];

// A moving mode costs nothing but drawing (docs/plan.md 4.6 and 9, M2): while a long run's panel shows the Rainbow,
// seen whole from above, the server sends clients no change to its strips or its panel, the client remeshes no more
// sections than with no run there, and the server's 99th-percentile tick takes under a millisecond more than it did
// before the run was laid. The panel's own server time and its renderer's time a frame are reported, not judged.
function checkPerf(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + RAINBOW_EAST, z + RAINBOW_SOUTH];
  const [eyeX, eyeY, eyeZ] = OVER_THE_RUN;
  const look = `camera at ${column + eyeX},${y + eyeY},${row + eyeZ} look ${column + LONG_RUN_ROW / 2},${y},`
    + `${row + LONG_RUN_ROWS / 2}; wait 40t`;
  const before = must(node, `${look}; perf ${PERF_SECONDS}s perf-before`, PERF_SECONDS + REPLY_SECONDS).summary;
  const panel = layLongRun(node, column, y, row);
  must(node, `camera reset; server tp @p ${column - 0.5} ${y} ${row + 2.5} 180 50; wait 20t; `
    + `use ${panel} at ${SUN_TAB}; wait ${USE_DELAY}; use ${panel} at ${RAINBOW}; wait 20t`);
  const during = must(node, `${look}; perf ${PERF_SECONDS}s perf-rainbow`, PERF_SECONDS + REPLY_SECONDS).summary;
  must(node, "camera reset");
  const [strips, told] = [STRIP, `${MOD_ID}:led_panel`].map((block) => changesPerSecond(during, block));
  const rebuilds = [before, during].map((summary) => summary.client.sections.per_s);
  const p99 = [before, during].map((summary) => summary.server.mspt.p99);
  const panelTime = during.server.block_entities.find((entity) => entity.type === `${MOD_ID}:led_panel`);
  const drawing = during.client.block_entity_renderers.find((renderer) => renderer.type === `${MOD_ID}:led_panel`);
  expect(strips === 0 && told === 0 && rebuilds[1] <= rebuilds[0] && p99[1] - p99[0] < RAINBOW_ADDS_MS,
    "a long run's Rainbow sends clients nothing, remeshes nothing and adds under a millisecond to the server's tick",
    `strips changed ${strips}/s, panel told ${told}/s, ${rebuilds[1]} section rebuilds/s (${rebuilds[0]} before), `
      + `server p99 ${p99[1]} ms a tick (${p99[0]} before), panel ${panelTime?.ms_per_tick ?? 0} ms a tick, `
      + `drawn in ${drawing?.ms_per_frame ?? 0} ms a frame at ${during.client.fps.avg} fps`);
}

// How far east and north of the player the reel's walk lies, in blocks, beyond every other check's site; how many red
// strips the player carries for it, and how far they walk with it, one block more than those strips lay.
const REEL_EAST = 40;
const REEL_NORTH = 30;
const REEL_STRIPS = 4;
const REEL_WALK = REEL_STRIPS + 1;
// The whirr a reel makes laying a strip and picking one up, and the dry click of its empty spool.
const WHIRR = "minecraft:entity.fishing_bobber.retrieve";
const DRY_CLICK = "minecraft:block.dispenser.fail";

// A light reel lays strips behind a player walking with it and picks them up as they walk back (docs/plan.md 6): in
// survival, carrying four red strips, a player starts it, looking up into the air, and walks five blocks south, a red
// strip going down behind each step, running along the walk and joined to the one before, until they have none left,
// with a whirr for each and then a dry click; walking back, the strips come up again into their inventory, all but the
// first, which nothing lies before.
function checkReel(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + REEL_EAST, z - REEL_NORTH];
  const red = `${MOD_ID}:red_led_strip`;
  const walk = Array.from({ length: REEL_WALK }, (_, step) => row + step);
  const strips = () => walk.map((at) => {
    const strip = stripIn(must(node, `block ${column},${y},${at}`));
    const color = strip && must(node, `nbt ${column},${y},${at} path=colour`).value;
    return strip && `${strip.path}${strip.cuts.length ? " cut" : ""} ${color}`;
  });
  const carried = () => (must(node, "inv").rows ?? []).filter((held) => held.item === red)
    .reduce((sum, held) => sum + (held.count ?? 1), 0);
  must(node, `server gamemode survival @p; server give @p ${MOD_ID}:light_reel 1; `
    + `server give @p ${red} ${REEL_STRIPS}; wait 5t; select 0; server tp @p ${column + 0.5} ${y} ${row + 0.5} 0 -60; `
    + "wait 10t");
  const started = now(node);
  must(node, `use any; wait 5t; move forward ${REEL_WALK}; wait 10t`);
  const [laid, carriedOut] = [strips(), carried()];
  const [whirrs, dry] = [WHIRR, DRY_CLICK].map((sound) => played(node, sound, started).length);
  must(node, `move back ${REEL_WALK}; wait 10t`);
  const [left, carriedBack] = [strips(), carried()];
  must(node, "use any; wait 5t");
  const along = "down:north down:south red";
  expect(laid.every((strip, step) => strip === (step < REEL_STRIPS ? along : undefined)) && carriedOut === 0
    && whirrs >= REEL_STRIPS && dry > 0 && left.every((strip, step) => strip === (step === 0 ? along : undefined))
    && carriedBack === REEL_STRIPS - 1,
    "a light reel lays a red strip behind each step, joined, until none is left, and picks them up walking back",
    `laid ${laid.map((strip) => strip ?? "none").join(", ")} with ${carriedOut} left, ${whirrs} whirrs, ${dry} dry `
      + `clicks; walking back, ${left.map((strip) => strip ?? "none").join(", ")} with ${carriedBack} carried`);
}

// How far east and north of the player the chevron's walk lies, in blocks, beside the reel's; how far it walks, past
// the eighth strip laid, which carries the chevron; where on a strip running north to south the widest row of a
// chevron pointing north lies, across and along, in blocks from its block's corner, by one of its wings; and how much
// brighter, 0-255, the wing must be drawn beside the eighth strip than the same spot beside the seventh.
const CHEVRON_EAST = 44;
const CHEVRON_WALK = 10;
const CHEVRON_WING = [10.5 / 16, 5.5 / 16];
// How high over the face its strip lies on a chevron's wing is read, in blocks: just under the top of its boxes.
const CHEVRON_WING_HEIGHT = 1.25 / 16;
const CHEVRON_BRIGHTER = 40;

// Every eighth strip a light reel lays carries a chevron pointing back along its trail (docs/plan.md 6): at midnight,
// on gray concrete, a player walks south with a laying reel, and beside the eighth strip a wing of its chevron glows
// where the floor beside the seventh, which carries none, stays dark, as a player looking down sees.
function checkChevron(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + CHEVRON_EAST, z - REEL_NORTH];
  const [across, along] = CHEVRON_WING;
  must(node, `server fill ${column - 2} ${y - 1} ${row - 1} ${column + 2} ${y - 1} ${row + CHEVRON_WALK + 1} `
    + `minecraft:gray_concrete; server give @p ${MOD_ID}:light_reel 1; wait 5t; select 0; `
    + `server tp @p ${column + 0.5} ${y} ${row + 0.5} 0 -60; wait 10t; use any; wait 5t; move forward ${CHEVRON_WALK}; `
    + "wait 10t; use any; wait 5t; server time set 18000; wait 20t");
  const wing = (strip) => `@${column + across},${y + CHEVRON_WING_HEIGHT},${row + strip + along} r=0.015`;
  const eighth = 7;
  const pixels = must(node, `camera at ${column + 0.5},${y + 1.5},${row + eighth - 0.5} look ${column + 0.5},${y},`
    + `${row + eighth}; wait 20t; pixels marked=${wing(eighth)} plain=${wing(eighth - 1)}`);
  must(node, "camera reset; server time set 1000");
  const brightness = (region) => Math.max(region.r, region.g, region.b);
  expect(brightness(pixels.marked) >= brightness(pixels.plain) + CHEVRON_BRIGHTER,
    "the eighth strip a light reel lays carries a glowing chevron, and the seventh none",
    `beside the eighth strip ${rgb(pixels.marked)}, beside the seventh ${rgb(pixels.plain)}`);
}

// How much redder, 0-255 of red over green, the floor just beside a red run's strip must be drawn than the floor past
// its halo's reach, for its halo to show; and where that floor is read, in blocks from the strip's block's west side:
// two and a half east, past the block beside it that the halo spreads across (docs/plan.md 4.6).
const HALO_REDDER = 15;
const PAST_HALO = 2.5;

// How far above a floor's surface a spot read on it lies, in blocks: a hair, as Blockpilot takes a whole coordinate for
// the middle of its block, and the floor's top is a whole coordinate; and where the floor beside a north to south strip
// is read either side of it, in blocks from its block's west side: a pixel out from its bar, which spans 7 to 9.
const ON_FLOOR = 0.01;
const BESIDE_STRIP = [6 / 16, 10 / 16];
// How high over the floor the halo check looks straight down from, in blocks, over the middle of the spots it reads:
// high enough to see them all, the farthest a block off.
const HALO_CAMERA_HEIGHT = 3;

// A run a panel lights casts a soft halo of its color on the floor round it (docs/plan.md 4.6): a red run at midnight
// on gray concrete, looked straight down on, and the floor a pixel either side of a strip, west and east alike, is
// drawn redder than the floor past the halo's reach.
function checkHalo(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x + 8, z + 20];
  const { run, panel } = layLitRun(node, column, y, panelAt);
  must(node, `server fill ${column - 1} ${y - 1} ${panelAt - 1} ${column + 3} ${y - 1} ${run[0] + 1} `
    + `minecraft:gray_concrete; use ${panel} at ${RED_SWATCH}; wait 10t; server time set 18000; wait 20t`);
  const floor = (across, along) => `@${column + across},${y + ON_FLOOR},${along} r=0.02`;
  const [west, east] = BESIDE_STRIP.map((across) => floor(across, run[2] + 0.5));
  const between = panelAt + 0.5;
  const pixels = must(node, `camera at ${column + 0.5},${y + HALO_CAMERA_HEIGHT},${between} look ${column + 0.5},${y},`
    + `${between}; wait 20t; pixels west=${west} east=${east} far=${floor(PAST_HALO, run[2] + 0.5)}`);
  must(node, "camera reset; server time set 1000");
  const redness = (region) => region.r - region.g;
  const lit = (side) => redness(side) >= redness(pixels.far) + HALO_REDDER;
  expect(lit(pixels.west) && lit(pixels.east), "a red run a panel lights casts a red halo on the floor either side",
    `floor west of a strip drawn ${rgb(pixels.west)}, east ${rgb(pixels.east)}, past the halo ${rgb(pixels.far)}`);
}

// A run no panel lights glows in its own color all the same, still and full (docs/plan.md 4.6): four red strips laid
// with no panel beside them, at midnight on gray concrete, looked straight down on, and the floor a pixel either side
// of a strip, west and east alike, is drawn redder than the floor past the halo's reach, as round a run a panel
// lights. A panel set to blue put beside it takes the run over, its halo blue and no longer red; broken as a
// player breaks it (a plain setblock skips what a block does as it goes from 1.21.5), the run glows red once more.
function checkLooseHalo(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, start] = [x + 14, z + 20];
  const run = [start, start + 1, start + 2, start + 3];
  const panel = `${column + 1} ${y} ${start}`;
  must(node, `server fill ${column - 1} ${y - 1} ${start - 2} ${column + 2} ${y - 1} ${start + 4} `
    + `minecraft:gray_concrete; `
    + run.map((at) => `server setblock ${column} ${y} ${at} ${STRIP}[path=0]{colour:"red"}`).join("; ")
    + "; wait 10t; server time set 18000; wait 20t");
  const floor = (across, along) => `@${column + across},${y + ON_FLOOR},${along} r=0.02`;
  const [west, east] = BESIDE_STRIP.map((across) => floor(across, run[2] + 0.5));
  const between = start + 0.5;
  const look = `camera at ${column + 0.5},${y + HALO_CAMERA_HEIGHT},${between} look ${column + 0.5},${y},${between}; `
    + "wait 20t";
  const pixels = must(node, `${look}; pixels west=${west} east=${east} far=${floor(PAST_HALO, run[2] + 0.5)}`);
  const paneled = must(node, `server setblock ${panel} ${MOD_ID}:led_panel[face=floor,facing=north]`
    + `{colour:"blue"}; wait 60t; pixels west=${west}`).west;
  const again = must(node, `server setblock ${panel} minecraft:air destroy; wait 60t; pixels west=${west}`).west;
  must(node, "camera reset; server time set 1000");
  const redness = (region) => region.r - region.g;
  const lit = (side) => redness(side) >= redness(pixels.far) + HALO_REDDER;
  expect(lit(pixels.west) && lit(pixels.east), "a red run no panel lights casts a red halo on the floor either side",
    `floor west of a strip drawn ${rgb(pixels.west)}, east ${rgb(pixels.east)}, past the halo ${rgb(pixels.far)}`);
  expect(paneled.b > paneled.r && lit(again),
    "a panel set to blue takes that run over, its halo blue and not red, and taken away leaves it red again",
    `floor west of a strip drawn ${rgb(paneled)} with the panel, ${rgb(again)} once it is gone`);
}

// How far east and north of the player the halo spread check's runs lie, in blocks, on a site of their own; how much
// redder, 0-255 of red over green, the floor a quarter block past a strip's block must be drawn than the floor past the
// halo's reach, for the halo to reach onto the block beside, and the most the floor at the foot of a drop beside a run
// may be, for none to hang over the drop.
const HALO_SPREAD_EAST = 230;
const HALO_SPREAD_NORTH = 200;
const SPREAD_REDDER = 8;
// The paths, as a strip's block state numbers them (strip_paths.json), of a floor strip running south to north, one
// bending round from south to east, and one running west to east.
const SOUTH_TO_NORTH = 0;
const SOUTH_TO_EAST = 13;
const WEST_TO_EAST = 23;
// How far west of the bend's block the floor past its halo is read, in blocks: half a block past its reach, and near
// enough the camera straight above the bend, three blocks up, to be in view; the floor inside its corner is read a
// fifth of a block east and a tenth south of its block's south east corner, and beside its east leg a block further.
const BEND_FAR = 1.5;

// A run's halo spreads past its strip's block onto the floor beside it, where the floor goes on, and past the run's
// end, fading out softly, round a bend's outer corner as well as its inner one, but never out over a drop (docs/plan.md
// 4.6, Jan, 6 Dec 2026): three red runs a panel lights, at midnight on gray concrete, one in the open, one along a drop
// a block deep and one bending round from south to east, each looked straight down on. Beside the first, the floor a
// quarter block past the strip's block, and half a block past the run's end, are drawn redder than the floor past the
// halo's reach; beside the second, the drop's floor is drawn no redder than it is past it; and the floor in the third's
// outer corner, across from both its bars, is drawn redder than past its halo, and the floor inside its corner, which
// the halos of the strips either side of the bend both reach, no redder than beside a straight stretch of it, as it is
// lit once and not twice. Luminel's light would color all of them, so it plays without Luminel.
function checkHaloSpread(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [cx, cz] = [x + HALO_SPREAD_EAST, z - HALO_SPREAD_NORTH];
  const dropAt = cx + 6;
  const bendAt = cx - 5;
  const run = (column, panelAside) => `server fill ${column} ${y} ${cz + 1} ${column} ${y} ${cz + 6} ${STRIP}[path=0]; `
    + `server setblock ${column + panelAside} ${y} ${cz + 1} ${MOD_ID}:led_panel[face=floor,facing=north]`
    + `{colour:"red"}; `;
  must(node, `server tp @p ${cx + 0.5} ${y} ${cz + 14.5} 180 0; wait 60t; `
    + `server fill ${bendAt - 4} ${y - 2} ${cz - 2} ${dropAt + 4} ${y - 1} ${cz + 9} minecraft:gray_concrete; `
    + `server fill ${dropAt} ${y - 1} ${cz - 2} ${dropAt + 4} ${y - 1} ${cz + 9} minecraft:air; `
    + run(cx, 1) + run(dropAt - 1, -1)
    + `server fill ${bendAt} ${y} ${cz + 3} ${bendAt} ${y} ${cz + 6} ${STRIP}[path=${SOUTH_TO_NORTH}]; `
    + `server setblock ${bendAt} ${y} ${cz + 2} ${STRIP}[path=${SOUTH_TO_EAST}]; `
    + `server fill ${bendAt + 1} ${y} ${cz + 2} ${bendAt + 3} ${y} ${cz + 2} ${STRIP}[path=${WEST_TO_EAST}]; `
    + `server setblock ${bendAt - 1} ${y} ${cz + 6} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red"}; `
    + "server time set 18000; wait 80t");
  try {
    const floor = (east, north, below = 0) => `@${east},${y - below + ON_FLOOR},${north} r=0.02`;
    const middle = cz + 3.5;
    const above = `${cx + 1.5},${y + HALO_CAMERA_HEIGHT},${cz + 2}`;
    const open = must(node, `camera at ${above} look ${cx + 1.5},${y},${cz + 2}; wait 20t; `
      + `pixels spread=${floor(cx + 1.25, middle)} end=${floor(cx + 0.5, cz + 0.5)} `
      + `far=${floor(cx + PAST_HALO, middle)}`);
    const drop = must(node, `camera at ${dropAt + 1},${y + HALO_CAMERA_HEIGHT},${middle} look ${dropAt + 1},${y},`
      + `${middle}; wait 20t; pixels over=${floor(dropAt + 0.25, middle, 1)} past=${floor(dropAt + 2.5, middle, 1)}`);
    const bend = must(node, `camera at ${bendAt + 0.35},${y + HALO_CAMERA_HEIGHT},${cz + 2.7} look ${bendAt + 0.35},`
      + `${y},${cz + 2.7}; wait 20t; pixels outer=${floor(bendAt + 0.25, cz + 2.25)} `
      + `far=${floor(bendAt - BEND_FAR, cz + 2.5)} inner=${floor(bendAt + 1.2, cz + 3.1)} `
      + `straight=${floor(bendAt + 2.2, cz + 3.1)}`);
    const redness = (region) => region.r - region.g;
    expect(redness(open.spread) >= redness(open.far) + SPREAD_REDDER
      && redness(open.end) >= redness(open.far) + HALO_REDDER,
    "a run's halo spreads past its strip's block onto the floor beside it and past the run's end",
    `the floor a quarter block past a strip's block drawn ${rgb(open.spread)}, half a block past the run's end `
      + `${rgb(open.end)}, past the halo ${rgb(open.far)}`);
    expect(redness(drop.over) < redness(drop.past) + SPREAD_REDDER,
      "a run's halo does not hang out over a drop beside it",
      `the drop's floor drawn ${rgb(drop.over)} beside the run, ${rgb(drop.past)} past it`);
    expect(redness(bend.outer) >= redness(bend.far) + SPREAD_REDDER,
      "a run's halo lights a bend's outer corner too",
      `the floor in a bend's outer corner drawn ${rgb(bend.outer)}, past its halo ${rgb(bend.far)}`);
    expect(redness(bend.inner) < redness(bend.straight) + SPREAD_REDDER,
      "a run's halo lights the floor inside a bend's corner once, no redder than beside a straight stretch of it",
      `the floor inside a bend's corner drawn ${rgb(bend.inner)}, beside the run past it ${rgb(bend.straight)}`);
  } finally {
    send(node, "?camera reset; ?wait 5t; ?server time set 1000");
  }
}

// How far east and north of the player the junction check's run lies, in blocks, on a site of its own; the number of
// the T on the floor with its gap to the north, as junction_shapes.json numbers it; and how high over the T the camera
// looks straight down, in blocks, to see the run's far end two blocks off.
const JUNCTION_EAST = 250;
const JUNCTION_NORTH = 200;
const TEE_GAP_NORTH = junctionShapes().indexOf("down:south down:west down:east");
const JUNCTION_CAMERA_HEIGHT = 4;

// A junction is drawn with an arm out to each strip it joins and none at its bare side, and a panel lights a run
// through it, out along its branch (docs/plan.md 3, 4.1): a run on white concrete along x, its middle strip a T with
// its gap to the north, two strips running south from it, and a red panel at the run's west end, looked straight down
// on. The T's south arm, the branch's far strip and the run's far end are each drawn red, and at the T's bare north
// side the floor shows through, far greener than the arm. The branch goes down before the T: up to 1.21.4 the strip the
// T replaces lays the strips round it again as it goes (onRemove), which would lay a T whose arm meets no strip back
// as a plain strip, and /setblock would fail.
function checkJunction(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [cx, cz] = [x + JUNCTION_EAST, z - JUNCTION_NORTH];
  const tee = cx + 2;
  must(node, `server tp @p ${tee + 0.5} ${y} ${cz + 6.5} 180 0; wait 60t; `
    + `server fill ${cx - 2} ${y - 1} ${cz - 2} ${cx + 6} ${y - 1} ${cz + 4} minecraft:white_concrete; `
    + `server fill ${cx} ${y} ${cz} ${cx + 4} ${y} ${cz} ${STRIP}[path=${WEST_TO_EAST}]; `
    + `server fill ${tee} ${y} ${cz + 1} ${tee} ${y} ${cz + 2} ${STRIP}[path=${SOUTH_TO_NORTH}]; `
    + `server setblock ${tee} ${y} ${cz} ${JUNCTION}[shape=${TEE_GAP_NORTH}]; `
    + `server setblock ${cx - 1} ${y} ${cz} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red"}; wait 40t`);
  try {
    const bar = (east, south) => `@${east},${y + 0.05},${south} r=0.04`;
    const pixels = must(node, `camera at ${tee + 0.5},${y + JUNCTION_CAMERA_HEIGHT},${cz + 1} look ${tee + 0.5},${y},`
      + `${cz + 1}; wait 20t; pixels arm=${bar(tee + 0.5, cz + 0.8)} gap=${bar(tee + 0.5, cz + 0.2)} `
      + `branch=${bar(tee + 0.5, cz + 2.5)} far=${bar(cx + 4.5, cz + 0.5)}`);
    expect(shows(pixels.arm, "r") && shows(pixels.branch, "r") && shows(pixels.far, "r")
      && pixels.gap.g >= pixels.arm.g + SEEN_IN_COLOR,
    "a T in a run is drawn with an arm out to each strip it joins, none at its bare side, and lit out along its branch",
    `the T's arm drawn ${rgb(pixels.arm)}, its bare side ${rgb(pixels.gap)}, the branch's far strip `
      + `${rgb(pixels.branch)}, the run's far end ${rgb(pixels.far)}`);
  } finally {
    send(node, "?camera reset");
  }
}

// How far west and south of the player the far halo check's run lies, in blocks, clear of the other checks and well
// within the 64 blocks round the player that runs nothing lights are walked in; how many strips it has; how far off
// the check looks at it from, in blocks, past the 20 to 40 where a halo's lift off its floor stops being more than a
// step of the depth, and how high above the floor's plane, in degrees, where Luminel's sweep found that lift fight its
// face worst (a view straight down meets it at one depth across the screen, which ties alike everywhere); the camera's
// field of view, in degrees, narrow enough there for the halo a pixel out from each bar to be many pixels wide; where
// along each strip, as a share of it, the halo is read, a pixel at a time; and the share of those pixels that must show
// it.
const FAR_HALO_WEST = 20;
const FAR_HALO_SOUTH = 40;
const FAR_HALO_STRIPS = 8;
const FAR_HALO_DISTANCE = 100;
const FAR_HALO_ELEVATION = 60;
const FAR_HALO_FOV = 8;
const FAR_HALO_ALONG = [0.15, 0.35, 0.55, 0.75, 0.95];
const FAR_HALO_PIXEL = 0.004;
const FAR_HALO_SHOWN = 0.9;

// A run's halo shows from far off, not in stripes where the depth can no longer tell it from its floor: a red run no
// panel lights, at midnight on gray concrete, its halo first seen close by, as loose-halo sees it, then looked at from
// 100 blocks off and 60 degrees up through a narrow lens, and the floor a pixel either side of its strips' bars drawn
// redder than the floor past its end, past the halo's reach, at nine in ten of the pixels read along them.
function checkFarHalo(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, start] = [x - FAR_HALO_WEST, z + FAR_HALO_SOUTH];
  const run = Array.from({ length: FAR_HALO_STRIPS }, (_, at) => start + at);
  must(node, `server fill ${column - 1} ${y - 1} ${start - 3} ${column + 2} ${y - 1} ${start + FAR_HALO_STRIPS + 1} `
    + `minecraft:gray_concrete; `
    + run.map((at) => `server setblock ${column} ${y} ${at} ${STRIP}[path=0]{colour:"red"}`).join("; ")
    + "; wait 10t; server time set 18000; wait 20t");
  const floor = (across, along, r = 0.02) => `@${column + across},${y + ON_FLOOR},${along} r=${r}`;
  const far = floor(BESIDE_STRIP[0], start - PAST_HALO);
  const close = floor(BESIDE_STRIP[0], start + 0.5);
  const near = must(node, `camera at ${column + 0.5},${y + HALO_CAMERA_HEIGHT},${start + 0.5} look ${column + 0.5},`
    + `${y},${start + 0.5}; wait 20t; pixels close=${close} far=${far}`);
  const pixel = (at, part, across) => floor(across, at + part, FAR_HALO_PIXEL);
  const spots = run.flatMap((at) => FAR_HALO_ALONG.flatMap((part, along) => BESIDE_STRIP.map((across, side) =>
    [`s${at - start}${along}${side}`, pixel(at, part, across)])));
  const middle = start + FAR_HALO_STRIPS / 2;
  const up = (FAR_HALO_ELEVATION * Math.PI) / 180;
  const [height, back] = [FAR_HALO_DISTANCE * Math.sin(up), FAR_HALO_DISTANCE * Math.cos(up)];
  const pixels = must(node, `camera at ${column + 0.5},${y + height},${middle + back} look ${column + 0.5},${y},`
    + `${middle} fov=${FAR_HALO_FOV}; wait 20t; pixels ${spots.map(([name, spot]) => `${name}=${spot}`).join(" ")} `
    + `far=${far}`);
  must(node, "camera reset; server time set 1000");
  const redness = (region) => region.r - region.g;
  const lit = (region, past) => redness(region) >= redness(past) + HALO_REDDER;
  const read = spots.map(([name]) => pixels[name]);
  const shown = read.filter((spot) => lit(spot, pixels.far)).length;
  expect(lit(near.close, near.far) && shown >= FAR_HALO_SHOWN * read.length,
    "a red run's halo, shown close by, shows from 100 blocks off too, not in stripes against its floor",
    `close by ${rgb(near.close)} against ${rgb(near.far)}; from 100 blocks ${shown} of ${read.length} pixels beside `
      + `its strips redder than the floor past its end ${rgb(pixels.far)}`);
}

// Where the corner checks' rooms lie, in blocks east and south of the player's start, the snapping one east of the
// other; how high their stone ceilings hang over the ground, so a cove under one is in reach of a player standing on
// the ground three blocks off; how far the ceiling reaches out from the wall, over where they stand; and how many
// corner strips a cove has.
const CORNER_EAST = 24;
const CORNER_SNAP_EAST = 32;
const CORNER_SOUTH = 30;
const CORNER_CEILING = 3;
const CORNER_REACH = 4;
const COVE_STRIPS = 4;
// Where a player stands to lay a cove, south of the wall, in blocks: three blocks off it, under the ceiling.
const COVE_STANCE = 3.5;
// Where on a block a click lands, from its corner, laying a corner strip: on the wall a pixel under the ceiling, on
// the ceiling a pixel off the wall, both within the 3 pixels a click tucks a corner strip into an edge by; in the
// ceiling's middle, beside a corner run; and on a corner strip's underside by its free east end.
const ON_THE_WALL = "0.5,0.94,1";
const ON_THE_CEILING = "0.5,0,0.06";
const CEILING_MIDDLE = "0.5,0,0.5";
const BY_THE_FREE_END = "0.9,0.875,0.06";
// How far a corner strip's bar stands out of each face at its edge, in blocks, so a spot on its underside is read.
const CORNER_DEPTH = 2 / 16;
// How far south of the cove the player steps once it is laid, in blocks, out of the room and out of the camera's way,
// as a camera placed in a player looks out through their own body.
const CORNER_ASIDE = 6.5;
// The path of a corner strip lying straight along the edge where a ceiling meets a north wall.
const ALONG_THE_WALL = "up-north:west up-north:east";
// How far from a cove the wall under it and the ceiling beside it are read, each a hair off its surface (ON_FLOOR), in
// blocks: a hair short of a block, as Blockpilot takes a whole coordinate for the middle of its block; and with
// Luminel, how much redder, 0-255 of red over green, each must be drawn by day while the cove is lit red. Cast from the
// middle of its bars, a sixteenth of a block out of each face, its light reached them at a grazing angle, drawing the
// wall 78 redder and the ceiling 81; cast a quarter block out of the corner, 115 to 120 and 122 to 124, in a fresh
// world's early morning and at the hour the other checks leave alike, where the wall's saturation (chroma over the
// brightest channel) swung with the hour from 0.58 to 0.53 (26.3-fabric and 1.21.11-neoforge, Luminel 0.1.0-alpha.4,
// 16 Nov 2026). Luminel 0.1.0-alpha.11 draws every light at 0.6 and fading fast, as Jan chose: from the middle of the
// bars the wall 52 redder and the ceiling 45, from a quarter block out 65 and 69, on 26.3-neoforge, 1.21.11-neoforge
// and 26.3-fabric alike (20 Nov 2026).
const BESIDE_COVE = 1 - ON_FLOOR;
const COVE_LIT_REDDER = 58;
// The least the brightest channel of a corner strip's underside reads, 0-255, seen from the floor as it glows its own
// warm white: as bright as a strip's face turned up, its elements unshaded whichever way they face. 232 where they are;
// 125 on 26.3-fabric, half as bright as a downward face is shaded, when its models said so only as shade false, which
// 26.3 drops without a word (Luminel 0.1.0-alpha.23, 30 Nov 2026).
const COVE_UNSHADED = 200;

/**
 * Builds a corner check's room, a stone wall and a stone ceiling over it reaching out over the ground south of it, the
 * cove's blocks under the ceiling along the wall from a column; puts the player on the ground three blocks off, facing
 * the wall, with undyed strips in their first slot and red ones in their second; and gives back the ceiling's height
 * and the cove's.
 */
function coveRoom(node, column, y, row) {
  const ceiling = y + CORNER_CEILING;
  must(node, `server fill ${column - 1} ${y} ${row - 1} ${column + COVE_STRIPS} ${ceiling - 1} ${row - 1} `
    + `minecraft:stone; server fill ${column - 1} ${ceiling} ${row - 1} ${column + COVE_STRIPS} ${ceiling} `
    + `${row + CORNER_REACH} minecraft:stone; server give @p ${STRIP} ${COVE_STRIPS}; `
    + `server give @p ${MOD_ID}:red_led_strip ${COVE_STRIPS}; wait 5t; select 0; `
    + `server tp @p ${column + 1.5} ${y} ${row + COVE_STANCE} 180 -25; wait 5t`);
  return { ceiling, cove: ceiling - 1 };
}

/** A corner strip's block, as the play tests read it: its kind's key and its path, or "none". */
function cornerAt(node, [x, y, z]) {
  const strip = stripIn(must(node, `block ${x},${y},${z}`));
  return strip ? `${strip.key} ${strip.path}` : "none";
}

// A player on the ground three blocks off, looking up at the line where a ceiling meets a wall, lays a cove of corner
// strips tucked into it (docs/plan.md 3): the first clicked on the wall a pixel under the ceiling, the third on the
// ceiling a pixel off the wall, and the second and fourth anywhere on the ceiling, in its middle, each running on from
// the corner strips beside it, all four one run lying straight along the edge; a red LED panel on the ceiling at the
// cove's end lights them red, as a player sees them in the corner, where they showed their own warm white before, as
// bright from below as a strip's face turned up. With Luminel, the cove's red light, cast a little way out of its
// corner (docs/plan.md 4.6, decision 17), colors the wall a block under it and the ceiling a block out from it, which
// a light cast from the corner itself reached at a grazing angle.
function checkCorner(node, brought) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + CORNER_EAST, z + CORNER_SOUTH];
  const { ceiling, cove } = coveRoom(node, column, y, row);
  const strips = Array.from({ length: COVE_STRIPS }, (_, at) => column + at);
  const clicks = [`use ${strips[0]},${cove},${row - 1} at ${ON_THE_WALL}`,
    `use ${strips[2]},${ceiling},${row} at ${ON_THE_CEILING}`,
    `use ${strips[1]},${ceiling},${row} at ${CEILING_MIDDLE}`,
    `use ${strips[3]},${ceiling},${row} at ${CEILING_MIDDLE}`];
  must(node, `${clicks.join(`; wait ${USE_DELAY}; `)}; wait 10t; `
    + `server tp @p ${column + 1.5} ${y} ${row + CORNER_ASIDE} 180 0; wait 5t`);
  const laid = strips.map((at) => cornerAt(node, [at, cove, row]));
  const underside = (at) => `@${at + 0.5},${cove + 1 - CORNER_DEPTH - 0.005},${row + CORNER_DEPTH / 2} r=0.02`;
  const beside = strips[1] + 0.5;
  const look = `camera at ${column + 1.5},${y + 1},${row + 2.5} look ${column + 1.5},${cove + 0.9},${row + 0.06}; `
    + `wait 20t; pixels near=${underside(strips[1])} far=${underside(strips[COVE_STRIPS - 1])} `
    + `wall=@${beside},${ceiling - BESIDE_COVE},${row + ON_FLOOR} r=0.04 `
    + `ceiling=@${beside},${ceiling - ON_FLOOR},${row + BESIDE_COVE} r=0.04`;
  const own = must(node, look);
  must(node, `camera reset; server setblock ${column - 1} ${cove} ${row} `
    + `${MOD_ID}:led_panel[face=ceiling,facing=north]{colour:"red"}; wait 40t`);
  const lit = must(node, look);
  must(node, "camera reset");
  expect(laid.every((strip) => strip === `corner ${ALONG_THE_WALL}`) && !shows(own.near, "r")
    && shows(lit.near, "r") && shows(lit.far, "r"),
    "clicks from the floor at a ceiling's edge by a wall, on either face, and beside the cove lay a cove of corner "
      + "strips there, which a panel lights red",
    `laid ${laid.join(", ")}; drawn ${rgb(own.near)} on their own, ${rgb(lit.near)} and ${rgb(lit.far)} lit`);
  expect(Math.max(own.near.r, own.near.g, own.near.b) >= COVE_UNSHADED,
    "a corner strip's underside glows as bright as a strip's face turned up, unshaded",
    `the underside drawn ${rgb(own.near)} on its own`);
  const redness = (region) => region.r - region.g;
  if (luminelDraws(node, brought)) {
    expect(redness(lit.wall) >= COVE_LIT_REDDER && redness(lit.ceiling) >= COVE_LIT_REDDER,
      "with Luminel, a red cove's light colors the wall a block under it and the ceiling a block out from it",
      `the wall drawn ${rgb(lit.wall)}, the ceiling ${rgb(lit.ceiling)}`);
  }
}

// Beside a corner strip, a player holding a red strip and looking at the middle of the next block's ceiling sees a red
// ghost of the corner strip that a click would lay there, tucked into the corner, gone holding nothing; clicked, it
// lays that corner strip, joined on with a snap and a glint; and with a block put under it, looking at its underside
// by its free end shows the ghost of the next one on past it, along the edge, and a click there lays it, though the
// block under the one clicked is taken.
function checkCornerSnap(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + CORNER_SNAP_EAST, z + CORNER_SOUTH];
  const { ceiling, cove } = coveRoom(node, column, y, row);
  const spot = (at) => `@${at + 0.5},${cove + 1 - CORNER_DEPTH - 0.005},${row + CORNER_DEPTH / 2} r=0.02`;
  must(node, `use ${column},${cove},${row - 1} at ${ON_THE_WALL}; wait ${USE_DELAY}; select 1; `
    + `face ${column + 1},${ceiling},${row} at ${CEILING_MIDDLE}; wait 10t`);
  const held = must(node, `pixels spot=${spot(column + 1)}`).spot;
  const empty = must(node, `select 8; wait 10t; pixels spot=${spot(column + 1)}`).spot;
  const since = now(node);
  must(node, `select 1; use ${column + 1},${ceiling},${row} at ${CEILING_MIDDLE}; wait 10t`);
  const [snaps, glints] = [played(node, SNAP, since).length, drawn(node, GLINT, since)];
  const snapped = cornerAt(node, [column + 1, cove, row]);
  must(node, `server setblock ${column + 1} ${cove - 1} ${row} minecraft:stone; wait 5t; `
    + `face ${column + 1},${cove},${row} at ${BY_THE_FREE_END}; wait 10t`);
  const heldPast = must(node, `pixels spot=${spot(column + 2)}`).spot;
  const emptyPast = must(node, `select 8; wait 10t; pixels spot=${spot(column + 2)}`).spot;
  must(node, `select 1; use ${column + 1},${cove},${row} at ${BY_THE_FREE_END}; wait 10t`);
  const beyond = cornerAt(node, [column + 2, cove, row]);
  const redness = (region) => region.r - region.g;
  expect(redness(held) >= redness(empty) + GHOST_REDDER && snapped === `corner ${ALONG_THE_WALL}` && snaps > 0
    && glints > 0 && redness(heldPast) >= redness(emptyPast) + GHOST_REDDER && beyond === `corner ${ALONG_THE_WALL}`,
    "beside a corner strip, a click on the next block's ceiling shows its ghost, lays the next corner strip with a "
      + "snap, and on its free end, over a block, shows and lays the one past it",
    `the corner drawn ${rgb(held)} holding a red strip, ${rgb(empty)} holding nothing; laid ${snapped} with `
      + `${snaps} snaps and ${glints} sparks; past its end drawn ${rgb(heldPast)} holding a red strip, `
      + `${rgb(emptyPast)} holding nothing, and laid ${beyond}`);
}

// How far west of the player the Luminel check's room lies, in blocks: beyond every other check's light, which reaches
// 12 blocks; how high its stone ceiling is over its floor, so the run lying under it is three blocks above the floor;
// and the path of a strip lying on a ceiling, running north and south, by its number in the frozen path table.
const LUMINEL_WEST = 64;
const CEILING_HEIGHT = 3;
const CEILING_PATH = stripPaths().indexOf("up:north up:south");
// How much redder, 0-255 of red over green, the floor under a run must be drawn while the run is red than while it is
// white, for its real light to show there: its halo reaches three pixels from a strip, so it alone draws them alike.
const LIT_REDDER = 40;
// How far east of the run, in blocks, a camera looks down at the floor, and how high over the floor it stands: near
// enough for the run's light, and low enough that the run on the ceiling and its panel are out of its view.
const BESIDE_RUN = 2;
const LOOKING_DOWN = 1.2;
// How far north of the Luminel check's room its light-blue run lies, in blocks, beyond the light of the room's run,
// which reaches 12 blocks; and how blue, 0-255 of blue over the mean of red and green, the white floor a block beside
// that run must be drawn at midnight: before the run's light stood in for its strips' own warm white game light, that
// light washed it pale cyan (191.8,213.7,226.4, +24, on 1.21.1-neoforge, 16 Nov 2026), where standing in it reads +74
// to +83 (105-107,156-162,204-218 on 1.21.1-, 1.21.11- and 26.3-neoforge).
const BLUE_RUN_NORTH = 24;
const STANDING_IN_BLUE = 50;

// A light-blue run of four strips lying on white concrete at midnight, lit by its panel, laid with its first strip at
// that column and row: the floor a block west of its strips' middle, seen from three blocks over the run, looking
// straight down.
function besideLightBlueRun(node, column, y, row) {
  must(node, `server fill ${column - 4} ${y - 1} ${row - 2} ${column + 4} ${y - 1} ${row + 5} `
    + `minecraft:white_concrete; server fill ${column} ${y} ${row} ${column} ${y} ${row + 3} ${STRIP}[path=0]; `
    + `server setblock ${column + 1} ${y} ${row} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"light_blue"}; `
    + "wait 40t");
  const middle = row + 2;
  return must(node, `camera at ${column + 0.5},${y + 3},${middle} look ${column + 0.5},${y},${middle - 0.01}; `
    + `wait 20t; pixels floor=@${column - 0.5},${y + ON_FLOOR},${middle} r=0.1`).floor;
}

// With Luminel installed, a run casts real colored light on its surroundings, far beyond its halo (docs/plan.md 4.6,
// decision 15): at midnight, under a stone ceiling, a run of strips lying on the ceiling, lit red by its panel, lights
// the white concrete floor three blocks below it red, as a player sees it there, and lit white, white; and so it does
// seen looking down at the floor beside the run, the run and its panel out of view overhead, where the light first went
// out with the panel no longer drawn. A light-blue run lying on the floor in the open lights the floor beside it blue,
// its light standing in for the warm white game light its strips give off, which washed it pale cyan.
function checkLuminel(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - LUMINEL_WEST, z - 8];
  const ceiling = y + CEILING_HEIGHT;
  const panel = `${column + 1} ${ceiling - 1} ${row}`;
  const [west, east, north, south] = [column - 4, column + 4, row - 4, row + 7];
  must(node, `server fill ${west} ${y - 1} ${north} ${east} ${y - 1} ${south} minecraft:white_concrete; `
    + `server fill ${west} ${ceiling} ${north} ${east} ${ceiling} ${south} minecraft:stone; `
    + `server fill ${column} ${ceiling - 1} ${row} ${column} ${ceiling - 1} ${row + 3} ${STRIP}[path=${CEILING_PATH}]; `
    + `server setblock ${panel} ${MOD_ID}:led_panel[face=ceiling,facing=north]{colour:"red"}; `
    + `server tp @p ${column + 2.5} ${y} ${row + 5.5} 180 30; server time set 18000; wait 40t`);
  const floor = `@${column + 0.5},${y + ON_FLOOR},${row + 2.5} r=0.1`;
  const besideAt = column + BESIDE_RUN + 0.5;
  const down = `camera at ${besideAt},${y + LOOKING_DOWN},${row + 2.3} look ${besideAt},${y},${row + 2}; wait 20t; `
    + `pixels floor=@${besideAt},${y + ON_FLOOR},${row + 2.5} r=0.1`;
  const look = (camera) => must(node, camera).floor;
  const aside = `camera at ${column + 2.5},${y + 1.5},${row + 4.5} look ${column + 0.5},${y},${row + 2}; wait 20t; `
    + `pixels floor=${floor}`;
  const red = { aside: look(aside), down: look(down) };
  must(node, `server data merge block ${panel} {colour:"white"}; wait 40t`);
  const white = { aside: look(aside), down: look(down) };
  const lightBlue = besideLightBlueRun(node, column, y, row - BLUE_RUN_NORTH);
  must(node, "camera reset; server time set 1000");
  const redness = (region) => region.r - region.g;
  const blueness = (region) => region.b - (region.r + region.g) / 2;
  expect(redness(red.aside) >= redness(white.aside) + LIT_REDDER,
    "a red run on a ceiling lights the floor three blocks below it red, where the run lit white does not",
    `floor drawn ${rgb(red.aside)} under the red run, ${rgb(white.aside)} under the white one`);
  expect(redness(red.down) >= redness(white.down) + LIT_REDDER,
    "looking down at the floor beside the run, the run and its panel out of view overhead, it is still lit red",
    `floor drawn ${rgb(red.down)} by the red run, ${rgb(white.down)} by the white one`);
  expect(blueness(lightBlue) >= STANDING_IN_BLUE,
    "a light-blue run lights the floor beside it blue, not pale cyan under its strips' own warm game light",
    `floor a block beside the run drawn ${rgb(lightBlue)}`);
}

// With Luminel installed, a run no panel lights casts the light of its own color far beyond its halo all the same
// (docs/plan.md 4.6): at midnight, under a stone ceiling, a run of red strips lying on the ceiling with no panel lights
// the white concrete floor three blocks below it red, as a player sees it there, and the same run laid in white, white.
function checkLooseLuminel(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - LUMINEL_WEST, z + LOOSE_ROOM_SOUTH];
  const ceiling = y + CEILING_HEIGHT;
  const [west, east, north, south] = [column - 4, column + 4, row - 4, row + 7];
  const lay = (color) => [0, 1, 2, 3].map((along) => `server setblock ${column} ${ceiling - 1} ${row + along} `
    + `${STRIP}[path=${CEILING_PATH}]{colour:"${color}"}`).join("; ");
  must(node, `server fill ${west} ${y - 1} ${north} ${east} ${y - 1} ${south} minecraft:white_concrete; `
    + `server fill ${west} ${ceiling} ${north} ${east} ${ceiling} ${south} minecraft:stone; ${lay("red")}; `
    + `server tp @p ${column + 2.5} ${y} ${row + 5.5} 180 30; server time set 18000; wait 60t`);
  const aside = `camera at ${column + 2.5},${y + 1.5},${row + 4.5} look ${column + 0.5},${y},${row + 2}; wait 20t; `
    + `pixels floor=@${column + 0.5},${y + ON_FLOOR},${row + 2.5} r=0.1`;
  const red = must(node, aside).floor;
  send(node, `?server fill ${column} ${ceiling - 1} ${row} ${column} ${ceiling - 1} ${row + 3} minecraft:air`);
  must(node, `wait 5t; ${lay("white")}; wait 60t`);
  const white = must(node, aside).floor;
  must(node, "camera reset; server time set 1000");
  const redness = (region) => region.r - region.g;
  expect(redness(red) >= redness(white) + LIT_REDDER,
    "with Luminel, a red run no panel lights lights the floor three blocks below it red, where in white it does not",
    `floor drawn ${rgb(red)} under the red run, ${rgb(white)} under the white one`);
}

// How far south of the player the room of the run no panel lights lies, in blocks, clear of the Luminel check's room.
const LOOSE_ROOM_SOUTH = 14;

// The three runs' room (docs/plan.md 4.6): a closed white room, its floor polished andesite, three runs no panel
// lights on it two blocks apart, red to the west, cyan in the middle and orange to the east; at midnight, seen from the
// middle of its south end. Answers the spots on its west and east walls beside the runs, to read with pixels.
function threeRunRoom(node, west, north, y) {
  const [east, south, top] = [west + 10, north + 12, y + 4];
  must(node, `server fill ${west} ${y - 1} ${north} ${east} ${top} ${south} minecraft:white_concrete; `
    + `server fill ${west + 1} ${y} ${north + 1} ${east - 1} ${top - 1} ${south - 1} minecraft:air; `
    + `server fill ${west + 1} ${y - 1} ${north + 1} ${east - 1} ${y - 1} ${south - 1} minecraft:polished_andesite`);
  for (const [color, across] of [["red", 3], ["cyan", 5], ["orange", 7]]) {
    must(node, `server fill ${west + across} ${y} ${north + 2} ${west + across} ${y} ${south - 2} `
      + `${STRIP}[path=0]{colour:"${color}"}`);
  }
  must(node, `server tp @p ${west + 5.5} ${y} ${south - 0.7} 180 0; server time set 18000; wait 80t; `
    + `camera at ${west + 5.5},${y + 2.2},${south - 0.6} look ${west + 5.5},${y + 1.5},${north + 1}; wait 40t`);
  const wall = (along) => `@${along},${y + 1.5},${north + 3.5} r=0.15`;
  return `west=${wall(west + 1.01)} east=${wall(east - 0.01)}`;
}

// With Luminel installed, three runs with no panel color the walls nearest them, as Jan expects (19 Nov 2026): in the
// three runs' room, the west wall red and the east wall orange, from the middle of the room, and neither wall washed
// out toward white. Luminel's light to 0.1.0-alpha.10, fading little over its reach and three times the game light's
// brightness, drew both walls cream: the west 229,206,179, the east 229,219,168; 0.1.0-alpha.11's, the look Jan chose,
// 90,55,53 and 90,73,46 on 26.3-neoforge, 1.21.11-neoforge and 26.3-fabric alike.
function checkLuminelWalls(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const walls = must(node, `pixels ${threeRunRoom(node, x - WALLS_ROOM_WEST, z, y)}`);
  must(node, "camera reset; server time set 1000");
  const share = (region, channel) => region[channel] / (region.r + region.g + region.b);
  const brightest = (region) => Math.max(region.r, region.g, region.b);
  expect(share(walls.west, "r") - share(walls.west, "g") >= WALL_REDDER
      && share(walls.east, "r") - share(walls.east, "b") >= WALL_ORANGER
      && Math.max(brightest(walls.west), brightest(walls.east)) <= WALL_UNWASHED,
    "with Luminel, three runs no panel lights color the walls nearest them: the west red, the east orange, not white",
    `west wall drawn ${rgb(walls.west)}, east ${rgb(walls.east)}`);
}

// How far west of the player the walls check's room lies, in blocks, clear of every other Luminel check's room.
const WALLS_ROOM_WEST = 100;
// How far south of the player the reach check's room of three runs lies, in blocks, beyond the reach of the walls
// check's runs; how far it sets a full glow's colored light to reach, in blocks; and how much more of the west wall's
// light must then be red than green, as a share of all its light, than at 12 blocks, the runs' own light's: about half
// what was seen, 0.18 to 0.34 on 1.21.11-neoforge with Luminel's alpha.17 release candidate (23 Nov 2026).
const REACH_ROOM_SOUTH = 40;
const SHORT_REACH = 6;
const REACH_REDDER = 0.08;

// A player sets the colored light to reach shorter with /glowline reach, so runs lying near each other mix their
// colors less (docs/plan.md 4.6, Jan, 23 Nov 2026): in the three runs' room, the west wall beside the red run, with
// the cyan and orange runs' light reaching it less, is redder at a reach of 6 blocks, a player's default, than at 12,
// as far as the strips' own light. What the command answers in the chat is not read here: Blockpilot sees what the
// client adds to the chat only since 1.4.2, and the settings check reads the same words on the slider. The reach is
// put back to the checks' 12 after.
function checkLightReach(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const room = threeRunRoom(node, x - WALLS_ROOM_WEST, z + REACH_ROOM_SOUTH, y);
  try {
    const at = (reach) => must(node, `cmd glowline reach ${reach}; wait 40t; pixels ${room}`);
    const whole = at(CHECKS_REACH);
    const short = at(SHORT_REACH);
    const redness = (region) => (region.r - region.g) / (region.r + region.g + region.b);
    expect(redness(short.west) >= redness(whole.west) + REACH_REDDER,
      "/glowline reach 6 has the runs' colored light reach shorter, so the wall beside the red run is redder",
      `the west wall drawn ${rgb(whole.west)} at ${CHECKS_REACH} blocks, ${rgb(short.west)} at ${SHORT_REACH}; the `
        + `east ${rgb(whole.east)} and ${rgb(short.east)}`);
  } finally {
    send(node, `?cmd glowline reach ${CHECKS_REACH}; ?camera reset; ?server time set 1000`);
  }
}
// How much more of the west wall's light is red than green, beside the red run, as a share of all its light: today's
// cream reads 0.03, the light Jan chose 0.17.
const WALL_REDDER = 0.1;
// How much more of the east wall's light is red than blue, beside the orange run, as a share: today 0.10, chosen 0.21.
const WALL_ORANGER = 0.16;
// The brightest a channel of either wall may be drawn, out of 255, so its color is not washed out toward white: today
// 229, chosen 90, the game light alone 81.
const WALL_UNWASHED = 200;

// With Luminel installed, a long run no panel lights keeps its light as the player walks along it (docs/plan.md 4.6): a
// red run of 90 strips laid along the ground at midnight, its west end just inside the 64 blocks round the player
// within which runs nothing lights cast their light, and the player moves on east until that end is out of them. The
// floor beside a strip near its east end, watched tick by tick from overhead, keeps its red, where the run was known
// by its first strip among those near the player, so the run became another as that end left them, its light taken
// away and cast anew, the one fading in over the other: the floor flashed from 116.5 red to 151.3, 148.9 and 134.9 over
// three ticks on 26.3-neoforge with Luminel 0.1.0-alpha.11 (20 Nov 2026).
function checkLooseLong(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [west, row] = [Math.max(x, 0) + LONG_RUN_EAST, z + LONG_RUN_SOUTH];
  const east = west + LONG_RUN_STRIPS - 1;
  const near = west + LONG_RUN_STRIPS - 10;
  must(node, `server tp @p ${west + LONG_RUN_REACH - 2 + 0.5} ${y} ${row + 0.5}; wait 20t; `
    + `server fill ${west - 1} ${y - 1} ${row - 2} ${east + 1} ${y - 1} ${row + 2} minecraft:gray_concrete; `
    + `server fill ${west} ${y} ${row} ${east} ${y} ${row} ${STRIP}[path=${ACROSS_THE_TOP}]{colour:"red"}; `
    + `server time set 18000; wait 60t`);
  const edge = `edge=@${near + 0.5},${y + ON_FLOOR},${row + BESIDE_STRIP[1]} r=0.01`;
  try {
    const overhead = `camera at ${near + 0.5},${y + CAPPED_CAMERA_HEIGHT},${row + 0.5} `
      + `look ${near + 0.5},${y},${row + 0.49}`;
    const steady = must(node, `${overhead}; wait 20t; pixels ${edge}`).edge;
    const walking = must(node, `server tp @p ${west + LONG_RUN_REACH + 3 + 0.5} ${y} ${row + 0.5}; `
      + `sample pixels ${edge} every 1t x${LONG_RUN_TICKS} clock=client`).rows.map((read) => read.edge.r);
    expect(walking.every((red) => Math.abs(red - steady.r) <= LONG_RUN_CHANGE),
      "with Luminel, a long run no panel lights keeps its light as the player walks along it, its far end left behind",
      `red beside a strip ${steady.r} before, then ${walking.join(", ")} a tick as the player moved on`);
  } finally {
    send(node, "?camera reset; ?server time set 1000");
  }
}

// How far east of the player, at the least, and south the long run lies, in blocks, clear of every other check's
// scene; how many strips it has, more than the 64 blocks round the player its light is cast within (LooseRuns.REACH),
// which the player stands just inside of its west end and then moves out of; how many ticks the floor is watched for,
// more than the once a second the runs are walked again; and how much more or less red, out of 255, the floor may be
// drawn as it is watched than before, where a run's light taken away and cast anew flashed it 35 brighter.
const LONG_RUN_EAST = 20;
const LONG_RUN_SOUTH = 120;
const LONG_RUN_STRIPS = 90;
const LONG_RUN_REACH = 64;
const LONG_RUN_TICKS = 40;
const LONG_RUN_CHANGE = 8;

// With Luminel installed, a piece of a run's light runs from its color at one end to its color at the other
// (docs/plan.md 4.6): at midnight, a run of two red strips and then two blue on the ground a block from a white wall,
// with no panel, one piece of light, lights the wall beside its red end red and beside its blue end blue, where one
// light of the piece's average color drew the wall the same purple beside both ends.
function checkLuminelGradient(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [west, row] = [Math.max(x, 0) + GRADIENT_EAST, z + GRADIENT_SOUTH];
  const east = west + 3;
  const lay = (from, to, color) => `server fill ${from} ${y} ${row + 1} ${to} ${y} ${row + 1} `
    + `${STRIP}[path=${ACROSS_THE_TOP}]{colour:"${color}"}`;
  must(node, `server tp @p ${west + 1.5} ${y} ${row + 6.5} 180 0; wait 20t; `
    + `server fill ${west - 3} ${y - 1} ${row - 1} ${east + 3} ${y - 1} ${row + 5} minecraft:gray_concrete; `
    + `server fill ${west - 3} ${y} ${row} ${east + 3} ${y + 3} ${row} minecraft:white_concrete; `
    + `${lay(west, west + 1, "red")}; ${lay(west + 2, east, "blue")}; server time set 18000; wait 60t`);
  const wall = (along) => `@${along},${y + GRADIENT_WALL_HEIGHT},${row + 1.01} r=0.1`;
  const read = must(node, `camera at ${west + 2},${y + 1.5},${row + 4.5} look ${west + 2},${y + 0.5},${row + 1}; `
    + `wait 30t; pixels redEnd=${wall(west + 0.5)} blueEnd=${wall(east + 0.5)}`);
  must(node, "camera reset; server time set 1000");
  const lean = (region) => region.r - region.b;
  expect(lean(read.redEnd) - lean(read.blueEnd) >= GRADIENT_APART,
    "with Luminel, a piece of red and blue strips lights the wall beside its red end red and its blue end blue",
    `wall drawn ${rgb(read.redEnd)} beside the red end, ${rgb(read.blueEnd)} beside the blue end`);
}

// How far east of the player, at the least, and south the gradient check's run lies, in blocks, clear of every other
// check's scene; how high up the wall it is read, in blocks; and how much redder over blue, out of 255, the wall
// beside the run's red end must be drawn than beside its blue end: 108.7 with the piece's light running from red to
// blue (127,62,106 against 72,81,161), none in one light of its average (101,71,134 beside both), on 26.3-neoforge
// with Luminel 0.1.0-alpha.12 (20 Nov 2026).
const GRADIENT_EAST = 20;
const GRADIENT_SOUTH = 136;
const GRADIENT_WALL_HEIGHT = 0.6;
const GRADIENT_APART = 50;

// How far south of the player the capped check's run lies, in blocks, beside the Luminel check's room and beyond its
// run's light, which reaches 12 blocks; how many of Luminel's test lights fill Luminel's cap, as many as its command
// places, how far apart they hang, in blocks, and how far each reaches, so that each ranks above the run's light; how
// far under the floor the player stands to place them, in blocks, so they hang inside the ground, where they light
// nothing the camera sees; how high over the run the camera looks straight down, in blocks, near enough for a strip's
// halo to cover many pixels and far enough for the lights in the ground to outrank the run's; and how far west of the
// run's strips' blocks the floor its light lights is read, in blocks: a quarter block past the halo's reach
// (docs/plan.md 4.6), so its halo, back once the light goes out, does not redden it. Its spots lie ON_FLOOR over the
// floor, as the halo check's do.
const CAPPED_SOUTH = 16;
const CAP_FILLERS = 1024;
const CAP_FILLER_SPACING = 0.5;
const CAP_FILLER_REACH = 32;
const CAP_FILLERS_UNDER = 3;
const CAPPED_CAMERA_HEIGHT = 3;
const CAPPED_BESIDE = 1.25;
// How much redder, 0-255 of red over green, the gray floor beside the run must be drawn while Luminel draws the run's
// light than once Luminel leaves it out: Luminel lights a gray surface in the surface's own color, more weakly than
// white, and past the halo's reach its red light reads 20.1 to 21.1 redder than none (1.21.11-neoforge, 26.3-fabric and
// 1.21.1-fabric with Luminel 0.1.0-alpha.25, 6 Dec 2026; about 36 half a block out, 16 Nov 2026), where a light
// Luminel went on drawing past its cap would leave it as red: half that.
const CAPPED_LIT_REDDER = 10;

// With Luminel installed, a run whose light Luminel leaves out keeps its halo (docs/plan.md 4.6, decision 15): a red
// run on gray concrete at midnight, lit by Luminel, is then pushed past Luminel's cap by a grid of its test lights
// hung in the ground round the camera, every one ranking above the run's light though none lights anything in view;
// the floor beside the run past its halo's reach, lit red while Luminel drew the run, goes dark, and the floor two
// pixels east of a strip is drawn redder than it, the run's halo back, where it first showed neither light nor halo.
function checkCapped(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - LUMINEL_WEST, z + CAPPED_SOUTH];
  const end = row + 3;
  const away = `server tp @p ${column + 0.5} ${y} ${end + 5.5} 180 30`;
  must(node, `server fill ${column - 4} ${y - 1} ${row - 1} ${column + 4} ${y - 1} ${end + 4} `
    + `minecraft:gray_concrete; server fill ${column} ${y} ${row} ${column} ${y} ${end} ${STRIP}[path=0]; `
    + `server setblock ${column + 1} ${y} ${row} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red"}; `
    + `${away}; server time set 18000; wait 40t`);
  const middle = row + 2.5;
  const floor = (across, r) => `@${across},${y + ON_FLOOR},${middle} r=${r}`;
  const look = `camera at ${column + 0.5},${y + CAPPED_CAMERA_HEIGHT},${middle} look ${column + 0.5},${y},`
    + `${middle - 0.01}; wait 20t; pixels near=${floor(column + 11 / 16, 0.01)} `
    + `beside=${floor(column - CAPPED_BESIDE, 0.1)}`;
  const redness = (region) => region.r - region.g;
  try {
    const drawn = must(node, look);
    must(node, `server tp @p ${column + 0.5} ${y - CAP_FILLERS_UNDER} ${middle}; wait 5t; `
      + `cmd luminel grid ${CAP_FILLERS} ${CAP_FILLER_SPACING} ${CAP_FILLER_REACH}; wait 5t; ${away}; wait 40t`);
    const capped = must(node, look);
    expect(redness(drawn.beside) >= redness(capped.beside) + CAPPED_LIT_REDDER,
      "a red run's light, drawn by Luminel, goes out once Luminel's cap is filled with lights ranking above it",
      `floor beside the run past its halo drawn ${rgb(drawn.beside)} before, ${rgb(capped.beside)} past the cap`);
    expect(redness(capped.near) >= redness(capped.beside) + HALO_REDDER,
      "a run whose light Luminel leaves out past its cap casts its red halo on the floor beside it again",
      `floor two pixels east of a strip drawn ${rgb(capped.near)}, past its halo ${rgb(capped.beside)}`);
  } finally {
    send(node, "?cmd luminel clear; ?camera reset; ?server time set 1000");
  }
}

// How far south of the player the cross-fade check's run lies, in blocks, beyond the capped check's run and its light;
// how many client ticks it reads the floor beside a strip for, once a tick, as Luminel's light returns: past the three
// ticks Luminel fades a light in over, and the frame the halo follows it by; and how much redder, 0-255 of red, that
// floor may be drawn at any of those ticks than the redder of the halo alone and the light alone, for the readings' own
// noise of a point or two. Drawn before Luminel's light, the halo was taken for the floor's own color and lit, and
// faded as the panel was drawn, it lagged a frame behind the light; the edge read 104 with the halo alone, 174 to 176
// with the light alone and 188 to 194 a tick as they crossed (1.21.11- and 26.3-neoforge; 143, 176 and 200 on
// 1.21.1-fabric, whose spot falls nearer the strip); drawn over the light and faded then, never more than 2.4 above the
// light alone (1.21.1-fabric, 1.21.11-neoforge, 26.3-fabric and -neoforge, three runs each, 16 Nov 2026). And how much
// darker, 0-255 of red, it may be drawn than the darker of the two, so the edge does not dim for a tick as one hands
// over to the other: Luminel's main from 0.1.0-alpha.20 on never more than 0.9 under (23 runs, 1.21.11-neoforge and
// 1.21.1-fabric, 26-27 Nov 2026); a Luminel build counting the fade of a light standing in once where it had counted it
// twice (standin-jump a4cef4ee) 2 to 6 under on its light's first tick or two of fade, 4 to 6 on 1.21.1-fabric in four
// runs, which this fails every time, and 2 to 5.8 on 1.21.11-neoforge in four, three of them failed, a tick's reading
// landing at times past the dip's deepest frame.
const CROSSFADE_SOUTH = 32;
const CROSSFADE_TICKS = 10;
const CROSSFADE_OVER = 6;
const CROSSFADE_UNDER = 2.5;
// Where the cross-fade check reads the floor, in blocks east of the strip's block's west side: a quarter block west of
// that block, in the halo's spread past it (docs/plan.md 4.6, 6 Dec 2026), where it shows a fifth as strongly as at the
// strip and about as strongly as Luminel's light, 64.5 to 66.7 against 60.3 to 63.9, and the floor never read more
// than 0.8 under the darker nor over the brighter (three runs each on 1.21.11-neoforge, 26.3-fabric, 1.21.1-fabric and
// -neoforge with Luminel 0.2.0-alpha.1, 7 Dec 2026). Where the halo shows more strongly, its blend dims the light under
// it while both are half faded, so as one hands over to the other the floor dips under both for a tick, a dip the halo
// makes itself, not the hand-over this check watches: a pixel out from the bar, where the wide halo shows brighter than
// the light (116.6 against 112.1), 2.5 to 3.0 under the light; four pixels out, fainter (95.1 against 98.3), 1.2 to 2.6
// under the halo, past the limit once in eight runs. Here it still sees a flash, both drawn, and a gap, neither; a dip
// in Luminel's own fade-in shows here about a third as deep as at a strip's edge.
const CROSSFADE_ACROSS = -0.25;

// With Luminel installed, a run's halo and its light cross-fade without a flash or a dip (docs/plan.md 4.5, 4.6,
// decision 15): a red run on gray concrete at midnight, pushed past Luminel's cap by its test lights hung in the
// ground, as the capped check does, so it shows its halo alone; then the test lights are taken away and Luminel's light
// returns, fading in as the halo fades out, and the floor a quarter block west of a strip's block, read every tick, is
// never drawn much redder than with the halo alone or, once the light is back, with the light alone, nor much darker
// than the darker of the two.
function checkCrossfade(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - LUMINEL_WEST, z + CROSSFADE_SOUTH];
  const end = row + 3;
  const middle = row + 2.5;
  const away = `server tp @p ${column + 0.5} ${y} ${end + 5.5} 180 30`;
  must(node, `server fill ${column - 4} ${y - 1} ${row - 1} ${column + 4} ${y - 1} ${end + 4} `
    + `minecraft:gray_concrete; server fill ${column} ${y} ${row} ${column} ${y} ${end} ${STRIP}[path=0]; `
    + `server setblock ${column + 1} ${y} ${row} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red"}; `
    + `server time set 18000; server tp @p ${column + 0.5} ${y - CAP_FILLERS_UNDER} ${middle}; wait 40t; `
    + `cmd luminel grid ${CAP_FILLERS} ${CAP_FILLER_SPACING} ${CAP_FILLER_REACH}; wait 5t; ${away}; wait 40t`);
  const edge = `pixels edge=@${column + CROSSFADE_ACROSS},${y + ON_FLOOR},${middle} r=0.01`;
  try {
    const halo = must(node, `camera at ${column + 0.5},${y + CAPPED_CAMERA_HEIGHT},${middle} look ${column + 0.5},${y},`
      + `${middle - 0.01}; wait 20t; ${edge}`).edge;
    const fading = must(node, `cmd luminel clear; sample ${edge} every 1t x${CROSSFADE_TICKS} clock=client`).rows
      .map((row) => row.edge.r);
    const light = must(node, `wait 40t; ${edge}`).edge;
    const steady = Math.max(halo.r, light.r);
    const darker = Math.min(halo.r, light.r);
    expect(Math.max(...fading) <= steady + CROSSFADE_OVER && Math.min(...fading) >= darker - CROSSFADE_UNDER,
      "a run's halo and Luminel's light, returning past its cap, cross-fade on the floor beside it without a flash "
        + "or a dip",
      `red beside a strip ${halo.r} with the halo alone, then ${fading.join(", ")} a tick as the light returned, `
        + `${light.r} with the light alone`);
  } finally {
    send(node, "?cmd luminel clear; ?camera reset; ?server time set 1000");
  }
}

// How far south of the player the hand-over check's run lies, in blocks, beyond the cross-fade check's; how many client
// ticks it reads the floor beside a strip for after each change, past the second a panel placed beside strips once
// waited to walk them; and how much darker, then redder, 0-255 of red, that floor may be drawn than the darker, then
// the redder, of it settled before and after. A red panel placed beside a lit red run nothing lit drew neither halo nor
// light for 19 to 22 ticks, the floor 103.7 with the halo alone (111 with Luminel's light) falling to 48.7, the strips'
// own game light, on 1.21.11-neoforge and 1.21.1-fabric, with Luminel (main 0e12f174) and without; and that panel
// broken, the run loose again, flashed 22 to 35 redder for a tick or two with Luminel, two lights fading over each
// other, and not at all without it; and with the light taken on but the panel's halo drawn whole until its first tick,
// the run taken over flashed to 148 to 150 for a tick (27 Nov 2026). And within how many ticks of the panel switched
// dark, and how near, 0-255 of red, the floor must be drawn as dark as it settles: 6 ticks with Luminel, 3 without;
// with the light given up for a taker that could not come, held still for its lease, 33 for six ticks, 12; and with
// Luminel 0819d131 the first tick flashed to 159 to 163 on 1.21.1-fabric, 108 lit (27 Nov). With each light kept by
// where it lies, a panel taking over a run let go at a frame took its light on at its own tick, a frame or more later,
// faded that far, until it cast in that frame (`LooseRuns.takersOf`): the floor dipped 2.6 to 3.4 under for a tick
// (Luminel 0.1.0-alpha.25, 30 Nov), where Glowline 0.1.0-alpha.6's hand-overs never read more than 1.0 under.
const HANDOVER_SOUTH = 48;
const HANDOVER_TICKS = 30;
const HANDOVER_UNDER = 2.5;
const HANDOVER_OVER = 6;
const HANDOVER_DARK_TICKS = 9;
const HANDOVER_DARK_NEAR = 2;
// How far south of the player the hand-over check across a section's border starts looking for the next border, in
// blocks, beyond the ghost-on-glass check's floor; and how many blocks a section of the world spans along each axis.
const HANDOVER_BORDER_SOUTH = 104;
const SECTION_BLOCKS = 16;

// A run changing hands keeps its halo and its light (docs/plan.md 4.6): a red run no panel lights, at midnight on gray
// concrete, taken over by a red panel placed beside it, and the floor a pixel west of a strip, read every tick, never
// much darker nor much redder than settled before and after; switched dark, the floor dark again soon, its light not
// held; lit again and broken, the run loose again, and that floor never much redder. With Luminel, its light goes on
// through the hand-overs; without it, the halo.
function checkHandover(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const row = z + HANDOVER_SOUTH;
  handOver(node, x - LUMINEL_WEST, y, row, [["", row + 2.5]]);
}

// The hand-over with its run laid across the border between two sections of the world, two strips on either side, and
// the floor read beside the strip each side of the border: the game draws each section from a picture of its own, built
// again as its blocks or light change, so a light standing in for the blocks of both is to be taken on and let go in
// step with each, leaving no seam at the border for a frame.
function checkHandoverBorder(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const border = Math.ceil((z + HANDOVER_BORDER_SOUTH) / SECTION_BLOCKS) * SECTION_BLOCKS;
  handOver(node, x - LUMINEL_WEST, y, border - 2,
    [[", north of a section's border", border - 0.5], [", south of it", border + 0.5]]);
}

// Plays the hand-over on a red run of four strips from row southwards in column, reading the floor a pixel west of a
// strip at each side's place along the run, each side's name added to what it says (none for one alone).
function handOver(node, column, y, row, sides) {
  const end = row + 3;
  const middle = row + 2.5;
  const panel = `${column + 1} ${y} ${row}`;
  must(node, `server fill ${column - 4} ${y - 1} ${row - 1} ${column + 4} ${y - 1} ${end + 4} minecraft:gray_concrete; `
    + `server fill ${column} ${y} ${row} ${column} ${y} ${end} ${STRIP}[path=0]{colour:"red"}; `
    + `server time set 18000; server tp @p ${column + 0.5} ${y} ${end + 5.5} 180 30; wait 40t`);
  const probe = ([, along], at) => `edge${at}=@${column + BESIDE_STRIP[0]},${y + ON_FLOOR},${along} r=0.01`;
  const edges = `pixels ${sides.map(probe).join(" ")}`;
  const reds = (read) => sides.map((_, at) => read[`edge${at}`].r);
  const settled = () => reds(must(node, `wait 40t; ${edges}`));
  const through = (change) => {
    const rows = must(node, `${change}; sample ${edges} every 1t x${HANDOVER_TICKS} clock=client`).rows.map(reds);
    return sides.map((_, at) => rows.map((reading) => reading[at]));
  };
  try {
    must(node, `camera at ${column + 0.5},${y + CAPPED_CAMERA_HEIGHT},${middle} look ${column + 0.5},${y},`
      + `${middle - 0.01}; wait 20t`);
    const loose = settled();
    const taking = through(`server setblock ${panel} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red"}`);
    const lit = settled();
    sides.forEach(([side], at) => expect(Math.min(...taking[at]) >= Math.min(loose[at], lit[at]) - HANDOVER_UNDER
      && Math.max(...taking[at]) <= Math.max(loose[at], lit[at]) + HANDOVER_OVER,
      `a red panel placed beside a red run nothing lit takes its halo and light over with no gap nor flash${side}`,
      `red beside a strip ${loose[at]} with the run loose, then ${taking[at].join(", ")} a tick as the panel took it, `
        + `${lit[at]} with the panel`));
    const darkening = through(`server data merge block ${panel} {glow:"dark"}`);
    const dark = settled();
    const darkAt = darkening.map((fall, at) => fall.findIndex((red) => Math.abs(red - dark[at]) <= HANDOVER_DARK_NEAR));
    sides.forEach(([side], at) => expect(darkAt[at] >= 0 && darkAt[at] <= HANDOVER_DARK_TICKS
      && Math.max(...darkening[at]) <= lit[at] + HANDOVER_OVER,
      `that panel switched dark lets its run's light go at once, not held for a taker nor flashing${side}`,
      `red beside a strip ${lit[at]} lit, then ${darkening[at].join(", ")} a tick as it went dark, ${dark[at]} dark`));
    const relit = reds(must(node, `server data merge block ${panel} {glow:"full"}; wait 40t; ${edges}`));
    const leaving = through(`server setblock ${panel} minecraft:air destroy`);
    const again = settled();
    sides.forEach(([side], at) => expect(Math.max(...leaving[at]) <= Math.max(relit[at], again[at]) + HANDOVER_OVER,
      `that panel broken, the run loose again keeps its halo and light without a flash${side}`,
      `red beside a strip ${relit[at]} with the panel, then ${leaving[at].join(", ")} a tick as it went, `
        + `${again[at]} loose again`));
  } finally {
    send(node, "?camera reset; ?server time set 1000");
  }
}

// How far south of the player the haze check's closed room lies, in blocks, as far west as the Luminel check's room and
// beyond the cross-fade check's run and its light; the brightness setting it plays at, Moody, the darkest; and the most
// red the black concrete a block beside a red run at a low glow may be drawn, as a share of the white's a block beside
// it on the other side, for the floor to keep its texture: 0.09 with Luminel 0.1.0-alpha.5 (5.3 against 57.6 on
// 26.3-fabric), where alpha.4 drew the black 0.86 as red, 49.8 against 57.6 (16 Nov 2026).
const HAZE_SOUTH = 52;
const MOODY = 0;
const HAZE_DARKER = 0.5;

// With Luminel installed, a dim room keeps its textures under a run's light (docs/plan.md 4.6, decision 15): in a
// closed stone room at midnight, at the Moody brightness, a red run on the floor at a low glow, giving off light of
// level 5, lights the black concrete a block west of it and the white a block east, and the black is drawn far darker
// than the white, where a light kept its own color and strength on every surface of a dim room and drew both alike, a
// flat red fog. The brightness setting is put back after.
function checkHaze(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - LUMINEL_WEST, z + HAZE_SOUTH];
  const end = row + 3;
  const middle = row + 2.5;
  const gamma = must(node, "option gamma").value;
  try {
    must(node, `server fill ${column - 3} ${y - 1} ${row - 2} ${column + 4} ${y + 3} ${end + 2} minecraft:stone; `
      + `server fill ${column - 2} ${y} ${row - 1} ${column + 3} ${y + 2} ${end + 1} minecraft:air; `
      + `server fill ${column - 1} ${y - 1} ${row} ${column - 1} ${y - 1} ${end} minecraft:black_concrete; `
      + `server fill ${column + 1} ${y - 1} ${row} ${column + 1} ${y - 1} ${end} minecraft:white_concrete; `
      + `server fill ${column} ${y} ${row} ${column} ${y} ${end} ${STRIP}[path=0]; `
      + `server setblock ${column + 1} ${y} ${row} `
      + `${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red",glow:"low"}; `
      + `server tp @p ${column + 0.5} ${y} ${end + 6.5} 180 0; server time set 18000; `
      + `option gamma ${MOODY}; wait 40t`);
    const floor = (across) => `@${across},${y + ON_FLOOR},${middle} r=0.1`;
    const pixels = must(node, `camera at ${column + 0.5},${y + 2.5},${middle} look ${column + 0.5},${y},`
      + `${middle - 0.01}; wait 20t; pixels black=${floor(column - 0.5)} white=${floor(column + 1.5)}`);
    expect(pixels.black.r <= HAZE_DARKER * pixels.white.r,
      "with Luminel, a red run at a low glow in a dark room at Moody brightness leaves the floor beside it its "
        + "texture",
      `black concrete a block west of it drawn ${rgb(pixels.black)}, white a block east ${rgb(pixels.white)}`);
  } finally {
    send(node, `?option gamma ${gamma}; ?camera reset; ?server time set 1000`);
  }
}

// How far south of the player the ghost color check's run lies, in blocks, as far west as the Luminel check's room
// and beyond the haze check's room and its run's light; how far east of the run the ghost is shown, in blocks; and how
// much redder, 0-255 of red over green, a warm white ghost may be drawn beside the run lit red than once it is dark,
// for the ghost to keep its own color. Drawn before Luminel laid its light on 26.3, the ghost was lit as the floor
// beneath: 23.7 red over green with the run dark, 92 with it lit red (206.4,182.7,143.5 and 186.1,94.1,124.1 on
// 26.3-neoforge with Luminel 0.1.0-alpha.6, 17 Nov 2026); drawn over that light, 22.3 and 22.9 (201.2,178.9,140.8 and
// 201.6,178.7,140.8). And how bright, 0-255 of green, the ghost must be drawn beside the dark run for it to be drawn
// at all: about 179 where it is, the black concrete beneath about 20 where it is drawn nowhere, as where its drawing
// over the light failed, which drew both readings alike.
const GHOST_COLOR_SOUTH = 72;
const GHOST_ASIDE = 2;
const GHOST_TINTED = 20;
const GHOST_SHOWN = 100;

// With Luminel installed, the laying ghost keeps its own color beside a colored run (docs/plan.md 4.6, decision 15):
// at midnight, on black concrete, a player holding a warm white strip looks at the floor two blocks east of a run that
// its panel lights red, the HUD hidden, and the ghost there is drawn about as red as once the panel is taken away, the
// run then glowing its strips' own warm white, for which Luminel draws no light; and it is drawn then, bright over the
// black floor.
function checkGhostColor(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - LUMINEL_WEST, z + GHOST_COLOR_SOUTH];
  const end = row + 3;
  const ghostAt = column + GHOST_ASIDE;
  const panel = `${column + 1} ${y} ${row}`;
  try {
    must(node, `server fill ${column - 2} ${y - 1} ${row - 1} ${ghostAt + 2} ${y - 1} ${end + 4} `
      + `minecraft:black_concrete; server fill ${column} ${y} ${row} ${column} ${y} ${end} ${STRIP}[path=0]; `
      + `server setblock ${panel} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red"}; `
      + `server give @p ${STRIP} 1; wait 5t; select 0; server tp @p ${ghostAt + 0.5} ${y} ${end + 2.5} 180 45; `
      + `server time set 18000; wait 5t; face ${ghostAt},${y - 1},${row + 2} at 0.5,1,0.5; wait 40t`);
    const spot = `pixels spot=@${ghostAt + 0.5},${y + 0.05},${row + 2.5} r=0.03`;
    const lit = must(node, spot).spot;
    const dark = must(node, `server setblock ${panel} minecraft:air; wait 40t; ${spot}`).spot;
    const redness = (region) => region.r - region.g;
    expect(dark.g >= GHOST_SHOWN, "with Luminel, the laying ghost is drawn",
      `the floor where the ghost is shown drawn ${rgb(dark)} beside the run dark, the bare black floor about 20 green`);
    expect(redness(lit) <= redness(dark) + GHOST_TINTED,
      "with Luminel, a warm white ghost beside a red run keeps its own color, not lit red by the run's light",
      `the ghost drawn ${rgb(lit)} beside the run lit red, ${rgb(dark)} beside it dark`);
  } finally {
    send(node, "?server time set 1000");
  }
}

// How far south of the player the ghost on glass check's floor lies, in blocks, as far west as the Luminel check's room
// and beyond the ghost color check's run and its light; and how much bluer, 0-255 of blue over red, a warm white ghost
// held on light blue stained glass may be drawn than the same ghost held on black concrete beside it, for it to show
// in front of the glass in its own color: written into the quads Luminel draws ahead of translucent blocks, it showed
// behind the glass, tinted by it, 55.6 and 57.4 bluer (139.4,131.7,131.5 on 1.21.11-neoforge and 139.4,131.8,133.3 on
// 26.3-neoforge, against 209.4,186.9,145.9 on the concrete, Luminel 0.1.0-alpha.8, 17 Nov 2026); written into the
// overlay Luminel draws once those blocks are, 5.3, 5.5 and 4.0 (213.8,192.1,155.6 on 1.21.11-neoforge,
// 213.8,192.1,155.8 on 26.3-neoforge, and 214.2,192.7,154.7 against 210.3,186.9,146.8 on 1.21.1-fabric).
const GHOST_GLASS_SOUTH = 92;
const GHOST_GLASS_BLUER = 30;
// How much bluer, 0-255 of blue over red, the chevron of a strip glowing full on light blue stained glass may be drawn
// than that of one on black concrete beside it, for it to show in front of the glass in the strip's own color: in the
// overlay Luminel draws once translucent blocks are, 0 (255,226,176 on both, 1.21.11-neoforge, Luminel 0.1.0-alpha.8,
// 17 Nov 2026), and handed over on purpose as lying on faces, into the quads Luminel draws ahead of those blocks, 60
// (188,182,169 on the glass); and how bright, 0-255 of green, the one on the concrete must be drawn for it to be drawn
// at all.
const CHEVRON_GLASS_BLUER = 30;
const CHEVRON_SHOWN = 100;

// What Luminel's status command answers first: the backend drawing the frame and whether it draws. Its own renderer,
// depth, lays its light on the picture and then calls what mods draw over that light, where Veil, a shader pack or none
// do not. And the lines the log holds once Glowline's drawing over Luminel's light has failed, Glowline's own and
// Luminel's, after which what Glowline draws there is drawn within the frame's pass for the rest of the session: each
// said once, at whichever check first draws what fails, which may be any before this one, so they are read as far back
// as Blockpilot's log keeps them, its last 5,000 entries, every one that matches, and not from a mark this check takes.
const LUMINEL_STATUS = /Backend (\S+)(?: \(held\))?, (drawing|not drawing)/;
const LAYS_LIGHT_ON_PICTURE = "depth";
const OVER_LIGHT_FAILED = ["Drawing over the light renderer's light failed",
  "What a mod draws after Luminel's lights threw"];
const LOG_KEPT = 5000;

/**
 * Whether Luminel draws what Glowline hands it over its light, and what says so: its own renderer lays its light on the
 * picture, by its status command's answer, and no drawing over that light has failed this session, by the log, which
 * says too where it no longer reaches back to the session's start. Where it does not, what waits for Luminel's call is
 * drawn within the frame's pass, which shows the ghost and the chevrons in front of stained glass too.
 */
function drawnOverLuminelsLight(node) {
  const mark = must(node, "log mark").mark;
  const status = must(node, `cmd luminel status; wait 5t; log level=info since=${mark} grep=backend`).rows
    .map((row) => row.message.match(LUMINEL_STATUS)).find(Boolean);
  const log = must(node, `log level=error grep=light limit=${LOG_KEPT}`);
  const failed = log.rows.filter((row) => OVER_LIGHT_FAILED.some((line) => row.message.includes(line)));
  const says = status ? status[0] : "no status from Luminel";
  const reach = log.mark > LOG_KEPT ? ` in the last ${LOG_KEPT} of the session's ${log.mark} log entries` : "";
  return {
    drawn: Boolean(status) && status[1] === LAYS_LIGHT_ON_PICTURE && status[2] === "drawing" && failed.length === 0,
    seen: `${says}; ${failed.length ? `the log: ${failed[0].message}` : `no drawing over its light failed${reach}`}`,
  };
}

// With Luminel installed, the laying ghost held on stained glass, and a chevron lying on it, show in front of it in
// their own colors (docs/plan.md 4.6, decision 15): at midnight, on black concrete, a player holding a warm white
// strip looks at the top of a block of light blue stained glass, then at the top of a block of black concrete beside
// it, the HUD hidden, and the ghost on the glass is drawn about as warm as the one on the concrete, not behind the
// glass, tinted blue by it; and it is drawn on the concrete, bright over the black. Then, holding nothing, a strip
// glowing full lies on each block, carrying a chevron, and seen from above, the chevron on the glass is drawn about as
// warm as the one on the concrete, and that one bright. All the while Luminel draws them over its light, as it says:
// where it does not, they are drawn within the frame, in front of the glass too, so their readings alone would hold.
// The camera is put back after.
function checkGhostGlass(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [glass, row] = [x - LUMINEL_WEST, z + GHOST_GLASS_SOUTH];
  const black = glass + 2;
  try {
    must(node, `server fill ${glass - 3} ${y - 1} ${row - 3} ${black + 3} ${y - 1} ${row + 3} `
      + `minecraft:black_concrete; server setblock ${glass} ${y} ${row} minecraft:light_blue_stained_glass; `
      + `server setblock ${black} ${y} ${row} minecraft:black_concrete; server give @p ${STRIP} 1; wait 5t; select 0; `
      + `server tp @p ${glass + 1.5} ${y} ${row - 2.5} 0 40; server time set 18000; wait 20t`);
    const ghost = (column) => `face ${column},${y},${row} at 0.5,1,0.5; wait 30t; `
      + `pixels spot=@${column + 0.5},${y + 1.04},${row + 0.5} r=0.03`;
    const onGlass = must(node, ghost(glass)).spot;
    const onBlack = must(node, ghost(black)).spot;
    const marked = (column) => `server setblock ${column} ${y + 1} ${row} `
      + `${STRIP}[path=0,glow=full]{chevron:"down:north"}`;
    must(node, `select 8; ${marked(glass)}; ${marked(black)}; wait 20t`);
    const [across, along] = CHEVRON_WING;
    const chevron = (column) => `camera at ${column + 0.5},${y + 2.5},${row - 0.5} look ${column + 0.5},${y + 1},`
      + `${row}; wait 30t; pixels wing=@${column + across},${y + 1 + CHEVRON_WING_HEIGHT},${row + along} r=0.015`;
    const chevronOnGlass = must(node, chevron(glass)).wing;
    const chevronOnBlack = must(node, chevron(black)).wing;
    const over = drawnOverLuminelsLight(node);
    const blueness = (region) => region.b - region.r;
    expect(over.drawn, "with Luminel, what glows of itself is drawn over Luminel's light in the scene", over.seen);
    expect(onBlack.g >= GHOST_SHOWN, "with Luminel, the laying ghost is drawn",
      `the ghost held on black concrete drawn ${rgb(onBlack)}, the bare black floor about 3 green`);
    expect(blueness(onGlass) <= blueness(onBlack) + GHOST_GLASS_BLUER,
      "with Luminel, a warm white ghost held on stained glass shows in front of it in its own color, not behind it",
      `the ghost drawn ${rgb(onGlass)} held on light blue stained glass, ${rgb(onBlack)} held on black concrete`);
    expect(chevronOnBlack.g >= CHEVRON_SHOWN, "with Luminel, a strip's chevron is drawn",
      `a wing of the chevron on black concrete drawn ${rgb(chevronOnBlack)}`);
    expect(blueness(chevronOnGlass) <= blueness(chevronOnBlack) + CHEVRON_GLASS_BLUER,
      "with Luminel, a chevron on stained glass shows in front of it in its strip's own color, not behind it",
      `a wing drawn ${rgb(chevronOnGlass)} on light blue stained glass, ${rgb(chevronOnBlack)} on black concrete`);
  } finally {
    send(node, "?camera reset; ?server time set 1000");
  }
}

// How far south of the player the panel colors check's floor lies, in blocks, as far west as the Luminel check's room
// and beyond every other check's light; the swatches it reads on a panel lying on the floor facing north, each a tile's
// middle as the block's own point, as PanelControls lays the paint drop's page out (light gray fourth along its third
// row, cream second, green fifth along its first), with the name each reading goes by; and how far, 0-255 in any
// channel, a swatch beside the red run the panel lights may be drawn from the same swatch once the run is broken, for
// the face to keep its colors.
const PANEL_COLORS_SOUTH = 160;
const PANEL_SWATCHES = [["gray", "light gray", 0.576, 0.668], ["cream", "cream", 0.274, 0.668],
  ["green", "green", 0.727, 0.172]];
const SWATCH_KEPT = 12;
// How bright, 0-255 of green, each of those swatches must be drawn with the run broken, for the check to read the
// swatches at all: about 190 and more on each, the black casing round the tiles about 20.
const SWATCHES_SEEN = 150;
// How far from the panel's middle the camera stands for the second reading, in blocks: within the 15 at which
// FaceDrawing writes a face over Luminel's light where Luminel keeps no full-bright mark, where Luminel's pull leaves
// the least depth between its layers, so the check reads it there with Luminel's marks switched off as well; and for
// the third, past those 15, where only Luminel's full-bright mark keeps the face's colors (from Luminel
// 1.0.0-alpha.7), the face still some 24 pixels tall at 1280×720.
const PANEL_FAR = 14;
const PANEL_BEYOND = 20;

// With Luminel installed, a panel's face keeps its colors beside the run it lights (docs/plan.md 4.6, decision 15):
// at midnight, on black concrete, the light gray, cream and green swatches of a panel lighting a red run, seen from
// above, from 14 blocks and from 20 blocks up the same line with the HUD hidden and the player looking away, are drawn
// about as they are once the run is broken, with no light round the panel, by Luminel's full-bright mark; and so they
// are from above and from 14 blocks with Luminel's marks switched off (`luminel fullbright off`), by FaceDrawing's
// copy written over its light in their place.
function checkPanelColors(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - LUMINEL_WEST, z + PANEL_COLORS_SOUTH];
  const panel = [column + 1, y, row];
  const look = `look ${column + 1.5},${y},${row + 0.5}`;
  const near = `camera at ${column + 1.5},${y + 1.2},${row + 1.1} ${look}`;
  const seenFrom = (blocks) => `camera at ${column + 1.5},${y + blocks * 2 / Math.sqrt(5)},`
    + `${row + 0.5 + blocks / Math.sqrt(5)} ${look}`;
  const [far, beyond] = [seenFrom(PANEL_FAR), seenFrom(PANEL_BEYOND)];
  try {
    must(node, `server fill ${column - 2} ${y - 1} ${row - 2} ${column + 4} ${y - 1} ${row + 8} `
      + `minecraft:black_concrete; server fill ${column} ${y} ${row} ${column} ${y} ${row + 3} ${STRIP}[path=0]; `
      + `server setblock ${panel.join(" ")} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"red"}; `
      + `server tp @p ${column + 1.5} ${y} ${row + 6.5} 180 0; server time set 18000; wait 5t; ${near}; wait 40t`);
    const lit = { near: swatchColors(node, panel) };
    must(node, `${far}; wait 20t`);
    lit.far = swatchColors(node, panel);
    must(node, `${beyond}; wait 20t`);
    lit.beyond = swatchColors(node, panel);
    must(node, `cmd luminel fullbright off; wait 5t; ${far}; wait 20t`);
    const copied = { far: swatchColors(node, panel) };
    must(node, `${near}; wait 20t`);
    copied.near = swatchColors(node, panel);
    must(node, "cmd luminel fullbright on; wait 5t");
    must(node, `server fill ${column} ${y} ${row} ${column} ${y} ${row + 3} minecraft:air; wait 40t`);
    const dark = { beyond: swatchColors(node, panel) };
    must(node, `${far}; wait 20t`);
    dark.far = swatchColors(node, panel);
    must(node, `${near}; wait 20t`);
    dark.near = swatchColors(node, panel);
    const off = (one, other) => Math.max(...["r", "g", "b"].map((channel) => Math.abs(one[channel] - other[channel])));
    const views = [["near", "from above"], ["far", `from ${PANEL_FAR} blocks`],
      ["beyond", `from ${PANEL_BEYOND} blocks`]];
    const copiedViews = views.slice(0, 2);
    const toldOf = (readings, among) => among.map(([view, from]) => `${from}: ` + PANEL_SWATCHES.map(([key, name]) =>
      `${name} ${rgb(readings[view][key])} then ${rgb(dark[view][key])}`).join(", ")).join("; ");
    const seen = views.map(([view, from]) => `${from}: ` + PANEL_SWATCHES.map(([key, name]) =>
      `${name} ${rgb(dark[view][key])}`).join(", ")).join("; ");
    const every = (test, among = views) => among.every(([view]) => PANEL_SWATCHES.every(([key]) => test(view, key)));
    expect(every((view, key) => dark[view][key].g >= SWATCHES_SEEN), "with Luminel, a panel's swatches are read",
      `with the run broken, ${seen}`);
    expect(every((view, key) => off(lit[view][key], dark[view][key]) <= SWATCH_KEPT),
      "with Luminel, a panel's light gray, cream and green swatches beside the red run it lights keep their colors, "
        + "not relit by the run's light", `beside the run lit red, then with it broken, ${toldOf(lit, views)}`);
    expect(every((view, key) => off(copied[view][key], dark[view][key]) <= SWATCH_KEPT, copiedViews),
      "with Luminel's full-bright marks switched off, a panel's face written over its light keeps those colors near "
        + `and from ${PANEL_FAR} blocks`,
      `beside the run lit red with the marks off, then with it broken, ${toldOf(copied, copiedViews)}`);
  } finally {
    send(node, "?cmd luminel fullbright on; ?camera reset; ?server time set 1000");
  }
}

/** The colors a panel lying on the floor facing north shows at its swatches the check reads, by their names. */
function swatchColors(node, [px, y, pz]) {
  const replies = mustAll(node, PANEL_SWATCHES.map(([key, , across, down]) =>
    `pixels ${key}=@${px + across},${y + 0.07},${pz + down} r=0.02`).join("; "));
  return Object.fromEntries(PANEL_SWATCHES.map(([key]) => [key, replies.find((reply) => reply[key])[key]]));
}

// How far west and south of the player the underwater check's pool lies, in blocks, beyond every other check's light,
// which reaches 12 blocks; and how much redder, 0-255 of red over green, the water over the floor a pixel east of a
// red run's strip must be drawn than beside a white run's, for the red halo to show through it: 18 where it shows,
// 2 where it lay hidden under the water, drawn once the whole level was though no light renderer drew any light
// (26.3-neoforge, 16 Nov 2026). Before 26.3 water hides a halo under it, and always did (1 to 3 on 1.20.1-forge,
// 1.21.11-neoforge and 26.2-neoforge before the halo was ever drawn over a light renderer's light), so the check
// plays on 26.3.
const UNDERWATER_WEST = 40;
const UNDERWATER_SOUTH = 44;
const UNDERWATER_REDDER = 10;

// On 26.3, where no light renderer draws, a run's halo shows through water as it always did (docs/plan.md 4.6): two
// runs laid waterlogged in a pool on gray concrete at midnight, one lit red and one white, seen looking straight down,
// and the water over the floor a pixel east of a strip is drawn redder beside the red run than beside the white one,
// though the light the strips give off is alike.
function checkUnderwater(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [red, row] = [x - UNDERWATER_WEST, z + UNDERWATER_SOUTH];
  const white = red + 3;
  const end = row + 3;
  const run = (column, color) => `server fill ${column} ${y} ${row} ${column} ${y} ${end} `
    + `${STRIP}[path=0,waterlogged=true]; `
    + `server setblock ${column + 1} ${y} ${row} ${MOD_ID}:led_panel[face=floor,facing=north]{colour:"${color}"}`;
  must(node, `server fill ${red - 3} ${y - 1} ${row - 2} ${white + 4} ${y} ${end + 2} minecraft:gray_concrete; `
    + `server fill ${red - 2} ${y} ${row - 1} ${white + 3} ${y} ${end + 1} minecraft:water; `
    + `${run(red, "red")}; ${run(white, "white")}; server time set 18000; wait 40t`);
  const middle = row + 2.5;
  const edge = (column) => `@${column + BESIDE_STRIP[1]},${y + ON_FLOOR},${middle} r=0.01`;
  const pixels = must(node, `camera at ${red + 2},${y + HALO_CAMERA_HEIGHT},${middle} look ${red + 2},${y},`
    + `${middle - 0.01}; wait 20t; pixels red=${edge(red)} white=${edge(white)}`);
  must(node, "camera reset; server time set 1000");
  const redness = (region) => region.r - region.g;
  expect(redness(pixels.red) >= redness(pixels.white) + UNDERWATER_REDDER,
    "a red run laid in water casts its red halo through the water, as a white run beside it does not",
    `water a pixel east of the red run's strip drawn ${rgb(pixels.red)}, of the white run's ${rgb(pixels.white)}`);
}

// How far east of a panel's run the run linked to it lies, in blocks.
const LINKED_EAST = 7;

// A panel's item links a run from afar and copies the panel (docs/plan.md 4.1, decision 13): used sneaking on a red
// panel, it takes its settings; used sneaking on a strip of a run seven blocks off, which no panel touches, it links
// that run, which turns red; placed, the panel it makes is red too.
function checkLink(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x + CONTROLLER_WEST, z + 12];
  const { panel } = layLitRun(node, column, y, panelAt);
  const far = column + LINKED_EAST;
  const copyAt = `${column + 3},${y},${panelAt + 6}`;
  must(node, `use ${panel} at ${RED_SWATCH}; wait 10t; `
    + `server fill ${far - 1} ${y - 1} ${panelAt - 1} ${far + 1} ${y - 1} ${panelAt + 3} minecraft:white_concrete; `
    + `server fill ${column} ${y - 1} ${panelAt + 5} ${column + 4} ${y - 1} ${panelAt + 7} minecraft:white_concrete; `
    + `server fill ${far} ${y} ${panelAt} ${far} ${y} ${panelAt + 2} ${STRIP}[path=0]; wait 5t; select 1; `
    + `use ${panel} at 0.5,0.0625,0.5 sneak; wait ${USE_DELAY}; `
    + `server tp @p ${far + 0.5} ${y} ${panelAt + 3.5} 180 50; wait 5t; `
    + `use ${far},${y},${panelAt + 1} at 0.5,0.03,0.5 sneak; wait 20t; `
    + `server tp @p ${column + 3.5} ${y} ${panelAt + 8.5} 180 50; wait 5t; place ${MOD_ID}:led_panel ${copyAt}; `
    + "wait 10t");
  const strip = `@${far + 0.5},${y + 0.05},${panelAt + 1.5} r=0.04`;
  const pixels = must(node, `camera at ${far + 0.5},${y + 1.5},${panelAt + 2.5} look ${far + 0.5},${y},`
    + `${panelAt + 1.5}; wait 10t; pixels linked=${strip}`);
  must(node, "camera reset");
  const copied = must(node, `nbt ${copyAt} path=colour`).value;
  expect(shows(pixels.linked, "r") && copied === "red",
    "a panel's item links a run seven blocks off to a red panel, and a panel placed from it is red",
    `the linked run drawn ${rgb(pixels.linked)}, the copy's color ${copied}`);
}

// How long a run the far-off check lays, in strips: past the 64 blocks the game draws a block entity's renderer to by
// itself; and how far east of the player it lies, in blocks, beyond the light of every other check's strips.
const FAR_RUN = 80;
const FAR_EAST = 48;

// A panel's moving light shows wherever any of its runs may be seen (docs/plan.md 4.6): at the far end of a straight
// run 80 strips long, looking away from its panel, so the panel is out of view and farther off than the game draws a
// block entity's renderer by itself, a strip still chases, as a player there sees.
function checkFarOff(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + FAR_EAST, z];
  const panel = `${column + 1},${y},${row}`;
  const far = row + FAR_RUN - 1;
  must(node, `server fill ${column - 1} ${y - 1} ${row - 1} ${column + 2} ${y - 1} ${far + 1} `
    + `minecraft:white_concrete; server fill ${column} ${y} ${row} ${column} ${y} ${far} ${STRIP}[path=0]; `
    + `server setblock ${column + 1} ${y} ${row} ${MOD_ID}:led_panel[face=floor,facing=north]; `
    + `server tp @p ${column + 1.5} ${y} ${row + 2.5} 180 50; wait 10t; use ${panel} at ${RED_SWATCH}; `
    + `wait ${USE_DELAY}; use ${panel} at ${SUN_TAB}; wait ${USE_DELAY}; use ${panel} at ${CHASE}; wait 20t`);
  const strip = `@${column + 0.5},${y + 0.05},${far - 1.5} r=0.04`;
  const watch = Array.from({ length: CHASE_FRAMES }, () => `pixels frame=${strip}`)
    .join(`; wait ${CHASE_FRAME_TICKS}t; `);
  const frames = send(node, `camera at ${column + 0.5},${y + 1.5},${far - 3} look ${column + 0.5},${y},${far - 1.5}; `
    + `wait 20t; ${watch}`).filter((reply) => reply.frame).map((reply) => reply.frame.r);
  must(node, "camera reset");
  const changed = frames.length ? Math.max(...frames) - Math.min(...frames) : 0;
  expect(changed >= CHASING,
    `a strip ${FAR_RUN - 3} strips along a chasing run chases, seen looking away from the panel`,
    `chasing red ${frames.join(" ")}`);
}

// How far south of the player the wide panel's run lies, in blocks: in the controller checks' column, far enough from
// their runs and the ghost's site that none of their light reaches another.
const WIDE_SOUTH = 18;

// A wide panel placed from its item stands as two halves, west of a run, so only its right half touches the run; the
// run is its own all the same: the red touched on its left half's colors draws it red, and the chase touched on its
// right half's modes sends light running along it, as a player sees; mined by its right half, both halves go.
function checkWide(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, panelAt] = [x - CONTROLLER_WEST, z + WIDE_SOUTH];
  const { run, panel } = layLitRun(node, column, y, panelAt, { item: `${MOD_ID}:led_panel_wide`,
    panelColumn: column - 2 });
  const right = `${column - 1},${y},${panelAt}`;
  const parts = [panel, right].map((at) => must(node, `block ${at}`).props?.part).join(" and ");
  must(node, `use ${panel} at ${RED_SWATCH}; wait 20t`);
  const strip = `@${column + 0.5},${y + 0.05},${run[1] + 0.5} r=0.04`;
  const pixels = must(node, `camera at ${column + 0.5},${y + 1.5},${run[1] + 1.5} look ${column + 0.5},${y},`
    + `${run[1] + 0.5}; wait 10t; pixels red=${strip}`);
  const watch = Array.from({ length: CHASE_FRAMES }, () => `pixels frame=${strip}`)
    .join(`; wait ${CHASE_FRAME_TICKS}t; `);
  const frames = send(node, `use ${right} at ${CHASE}; wait 10t; ${watch}`).filter((reply) => reply.frame)
    .map((reply) => reply.frame.r);
  const changed = frames.length ? Math.max(...frames) - Math.min(...frames) : 0;
  must(node, `camera reset; mine ${right}; wait 10t`);
  const left = must(node, `block ${panel}`).id;
  expect(parts === "left and right" && shows(pixels.red, "r") && changed >= CHASING && left === "air",
    "a wide panel stands as two halves, lights the run beside its right half red and chasing from either half's "
      + "touch, and goes whole",
    `halves ${parts}, the run drawn ${rgb(pixels.red)}, chasing red ${frames.join(" ")}, its left half after mining `
      + `the right ${left}`);
}

// How much redder, 0-255 of red over green, the floor where a red strip would lie must be drawn while the player holds
// one and looks there than while they hold nothing, for its ghost to show.
const GHOST_REDDER = 30;

// The laying ghost shows where a strip would lie (docs/plan.md 3): a player holding a red strip and looking at white
// concrete beside a laid strip sees a faint red strip where theirs would lie, gone once they hold nothing.
function checkGhost(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - 16, z + 30];
  const spot = `@${column + 0.5},${y + 0.05},${row + 1.5} r=0.03`;
  must(node, `server fill ${column - 1} ${y - 1} ${row - 1} ${column + 1} ${y - 1} ${row + 3} `
    + `minecraft:white_concrete; server give @p ${STRIP} 2; server give @p ${MOD_ID}:red_led_strip 2; wait 5t; `
    + `select 0; server tp @p ${column + 0.5} ${y} ${row + 4.5} 180 45; wait 5t; place ${STRIP} ${column},${y},${row}; `
    + `wait ${USE_DELAY}; select 1; face ${column},${y - 1},${row + 1} at 0.5,1,0.5; wait 10t`);
  const held = must(node, `pixels spot=${spot}`).spot;
  const empty = must(node, `select 8; wait 10t; pixels spot=${spot}`).spot;
  const redness = (region) => region.r - region.g;
  expect(redness(held) >= redness(empty) + GHOST_REDDER,
    "holding a red strip, a player sees a faint red ghost where it would lie, gone holding nothing",
    `the spot drawn ${rgb(held)} holding the strip, ${rgb(empty)} holding nothing`);
}

// How much redder, 0-255 of red over green, the floor under water where a red strip would lie must be drawn while the
// player holds one and looks there than while they hold nothing, for its ghost to show through the water: about half
// the least seen, 46 with Luminel on 1.21.1-fabric, 49 without on 1.21.11-neoforge, where it was none drawn after the
// water (23 Nov 2026).
const GHOST_UNDERWATER_REDDER = 20;

// The laying ghost shows under water too (docs/plan.md 3): a player on the rim of a pool a block deep, holding a red
// strip and looking down through the water at its white concrete floor, the HUD hidden, sees a faint red strip where
// theirs would lie, gone once they hold nothing. Drawn after the water, the ghost lay behind its surface, which hid it
// as a block would. The crosshair, drawn inverted over the spot, would turn any color there gray.
function checkGhostUnderwater(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x - 16, z + 40];
  const spot = `@${column + 0.5},${y + 0.05},${row + 1.5} r=0.03`;
  must(node, `server fill ${column - 2} ${y - 1} ${row - 2} ${column + 2} ${y} ${row + 4} minecraft:white_concrete; `
    + `server fill ${column - 1} ${y} ${row - 1} ${column + 1} ${y} ${row + 3} minecraft:water; `
    + `server give @p ${MOD_ID}:red_led_strip 2; wait 5t; select 0; `
    + `server tp @p ${column + 0.5} ${y + 1} ${row + 4.5} 180 45; wait 20t; `
    + `face ${column},${y - 1},${row + 1} at 0.5,1,0.5; wait 10t`);
  const held = must(node, `pixels spot=${spot}`).spot;
  const empty = must(node, `select 8; wait 10t; pixels spot=${spot}`).spot;
  const redness = (region) => region.r - region.g;
  expect(redness(held) >= redness(empty) + GHOST_UNDERWATER_REDDER,
    "holding a red strip over a pool, a player sees a faint red ghost on its floor under the water, gone holding "
      + "nothing",
    `the spot drawn ${rgb(held)} holding the strip, ${rgb(empty)} holding nothing`);
}

// Where the scenarios' sites lie: in rows of a few, north of every other check's blocks, each far enough from the next
// that a player standing at arm's length from one is clear of the others; in blocks from the player's start.
const SCENARIO_ROW = 4;
const SCENARIO_SPACING = 16;
const SCENARIOS_NORTH = 40;

// Every scenario the unit tests and GameTests play, played by a player on a site of its own: each block set, broken or
// clicked as its steps say, each strip laid from where a player looks as the step says, and the blocks afterwards as
// it expects. A scenario that cannot be played says why, and the rest still play.
function checkScenarios(node) {
  const start = must(node, "status").pos.map(Math.floor);
  readyPlayer(node);
  for (const [number, scenario] of scenarios().entries()) {
    const what = `the scenario ${scenario.name} plays as written`;
    try {
      const missed = playScenario(node, scenario, scenarioCorner(start, number));
      expect(missed.length === 0, what, missed.join("; "));
    } catch (error) {
      if (error instanceof GameGone) {
        throw error;
      }
      expect(false, what, error.message);
    }
  }
}

/** The corner of a scenario's site, by the scenario's number, from the block the player started on. */
function scenarioCorner([x, y, z], number) {
  const column = number % SCENARIO_ROW - SCENARIO_ROW / 2;
  const row = Math.floor(number / SCENARIO_ROW);
  return [x + SCENARIO_SPACING * column, y, z - SCENARIOS_NORTH - SCENARIO_SPACING * row];
}

// Each check: what it plays, whether it is a smoke check (one that says a node starts and the mod works at all), the
// mod it needs beside Glowline, or the mods any one of which will do, where it needs one (it plays on the nodes whose
// development clients run with that mod, those marked deps.<mod>.runs=true: see integrations.gradle.kts, or where
// --mods brings it), the mod it must play without, where one changes what it reads, the first Minecraft version it
// plays on, where what it reads is drawn only from then, the loaders it plays on, where it reads what only they have,
// whether it reads Luminel's light (so skips under a shader pack, which Luminel leaves the light to), the server
// settings it needs in config/glowline.json, which the client it plays in starts with, and what it says held. A check
// that does not play on a node says so, and why.
// Where the icons check hangs its frame, in blocks east and north of the player: on a site of its own.
const ICONS_EAST = 64;
const ICONS_NORTH = 8;
// The band of a panel's item the icons check reads: in the inventory, in GUI pixels from its slot's center (left, top,
// right, bottom), its outer columns, which its icon leaves clear the whole way down and its plain picture fills black
// to the edge (docs/plan.md 2.4); in the frame, the same band either side, in blocks from the frame block's west side,
// the item filling the middle half of its frame and drawn turned in it, a little in front of the wall.
const ICON_EDGE = [-8, -4, -6, 4];
const FRAMED_EDGES = [0.27, 0.73];
const FRAMED_DEPTH = 0.07;
// How bright, 0-255, the band must be drawn where the icon leaves it clear, the slot's gray (139) showing through, and
// how dark at most where the plain picture's black frame is drawn: halfway between the frame's plain panel (12 to 13 on
// every node) and its icon, the frame's backing showing through it (56, 1.21.11-neoforge, 9 Dec 2026).
const CLEAR_EDGE = 100;
const BLACK_EDGE = 35;

// Glowline's items show their inventory icons in the inventory and their plain pictures everywhere else (docs/plan.md
// 2.4): a panel in the player's own inventory is drawn by its icon, clear at its edges, where the slot's gray shows
// through, and the same panel in an item frame by its plain picture, black to its edges. The player's inventory is
// opened in survival, so only that one slot, which the screen's list names with its center, holds an item.
function checkIcons(node) {
  const [x, y, z] = must(node, "status").pos.map(Math.floor);
  const [column, row] = [x + ICONS_EAST, z - ICONS_NORTH];
  const panel = `${MOD_ID}:led_panel`;
  const screen = must(node, `server item replace entity @p hotbar.0 with ${panel}; server gamemode survival @p; `
    + "wait 10t; key press key.inventory; wait 20t; cursor 1,1; wait 5t; screen");
  const [cx, cy] = (screen.rows ?? []).find((slot) => slot.item === panel)?.at ?? [0, 0];
  const [width, height] = screen.size ?? [1, 1];
  const [left, top, right, bottom] = ICON_EDGE;
  const band = [(cx + left) / width, (cy + top) / height, (cx + right) / width, (cy + bottom) / height];
  const inventory = must(node, `pixels edge=${band.map((at) => at.toFixed(4)).join(",")}`).edge;
  must(node, "close; wait 5t; server gamemode creative @p; "
    + `server fill ${column} ${y} ${row} ${column} ${y + 2} ${row} minecraft:white_concrete; `
    + `server summon minecraft:item_frame ${column} ${y + 1} ${row + 1} {Facing:3b}; wait 5t; `
    + `server item replace entity @e[type=minecraft:item_frame,x=${column + 0.5},y=${y + 1.5},z=${row + 1.5},`
    + `distance=..1,limit=1] container.0 with ${panel}; wait 10t`);
  const edge = (side) => `@${column + side},${y + 1.5},${row + 1 + FRAMED_DEPTH} r=0.004`;
  const framed = must(node, `camera at ${column + 0.5},${y + 1.5},${row + 2.6} look ${column + 0.5},${y + 1.5},`
    + `${row + 1}; wait 20t; pixels west=${edge(FRAMED_EDGES[0])} east=${edge(FRAMED_EDGES[1])}`);
  must(node, "camera reset");
  expect(inventory?.luma >= CLEAR_EDGE && framed.west?.luma <= BLACK_EDGE && framed.east?.luma <= BLACK_EDGE,
    "a panel is drawn by its icon in the inventory and by its plain picture in an item frame",
    `the band at its edge drawn ${inventory?.luma} bright in the inventory (its slot at ${cx},${cy} of `
      + `${width}x${height}), ${framed.west?.luma} and ${framed.east?.luma} in the frame`);
}

const CHECKS = {
  loads: { run: checkLoads, smoke: true, about: "the game starts with Glowline loaded on the node's loader" },
  "in-world": { run: checkInWorld, smoke: true, about: "a fresh flat world is made and joined" },
  lays: { run: checkLays, smoke: true, about: "strips laid by a player lie the way they look and join as track does" },
  snaps: { run: checkSnaps, smoke: false, about: "a strip laid to join another snaps and glints; one on its own not" },
  shears: { run: checkShears, smoke: false, about: "shears near a joint cut both strips' ends there, with a snip" },
  mends: { run: checkMends, smoke: false, about: "shears on a cut joint mend it, with a snap and a glint" },
  colors: { run: checkColors, smoke: false, about: "colored strips keep their colors and are drawn in them" },
  glows: { run: checkGlows, smoke: false,
    about: "a strip is drawn at full brightness at midnight, and nearly so glowing mid or low" },
  dimmer: { run: checkDimmer, smoke: false,
    about: "a run a weak redstone signal dims is painted as bright as a low glow, its light dimming further" },
  refused: { run: checkRefused, smoke: false, about: "a strip refused where nothing holds it thunks and puffs smoke" },
  scenarios: { run: checkScenarios, smoke: false, about: "every scenario plays in game as its file says, by a player" },
  dyes: { run: checkDyes, smoke: false, about: "a dye used on a strip lays its whole run in that color" },
  redstone: { run: checkRedstone, smoke: false, about: "a panel set to switch follows a lever beside it" },
  alarm: {
    run: checkAlarm, smoke: false, about: "a panel's armed alarm rings and turns its run orange-red near a monster",
  },
  indicator: {
    run: checkIndicator, smoke: false, about: "a strip dusted with redstone lights while its block is powered",
  },
  crafting: { run: checkCrafting, smoke: false, about: "strips, dyed strips and a panel are crafted from recipes" },
  controller: {
    run: checkController, smoke: false, about: "a controller lights its run in the color and glow touched",
  },
  clock: { run: checkClock, smoke: false, about: "a fast clock on a panel's long run costs next to nothing" },
  fades: {
    run: checkFades, smoke: false, about: "a panel set to switch on a fast clock fades its run, never switching it",
  },
  "corner-fades": {
    run: checkCornerFades, smoke: false,
    about: "a panel set to switch on a fast clock fades a run of corner strips, never switching it",
  },
  perf: {
    run: checkPerf, smoke: false, about: "a moving mode on a long run costs the server nothing and remeshes nothing",
  },
  halo: { run: checkHalo, smoke: false, about: "a run a panel lights casts a soft halo of its color" },
  "loose-halo": {
    run: checkLooseHalo, smoke: false, about: "a run no panel lights casts a soft halo of its own color all the same",
  },
  junction: {
    run: checkJunction, smoke: false,
    about: "a T in a run is drawn with its arms and lit with the run, out along its branch",
  },
  "halo-spread": {
    run: checkHaloSpread, smoke: false, without: "luminel",
    about: "a run's halo spreads past its strip's block and its run's end and round a bend's outer corner, fading "
      + "out, lights the floor inside a bend's corner once, and does not spread over a drop",
  },
  "far-halo": {
    run: checkFarHalo, smoke: false,
    about: "a run's halo seen from far off shows whole, not in stripes against its floor",
  },
  "ghost-underwater": {
    run: checkGhostUnderwater, smoke: false,
    about: "the laying ghost shows on the floor of a pool, under the water",
  },
  underwater: {
    run: checkUnderwater, smoke: false, without: "luminel", since: "26.3",
    about: "a run laid in water casts its halo through the water, where no light renderer draws",
  },
  corner: {
    run: checkCorner, smoke: false,
    about: "clicks from the floor at a ceiling's edge, either face, lay a cove of corner strips, which a panel lights "
      + "and, with Luminel, whose light colors the wall and ceiling beside it",
  },
  "corner-snap": {
    run: checkCornerSnap, smoke: false,
    about: "beside a corner strip a click anywhere shows its ghost and lays the next, with a snap, and on its end too",
  },
  link: { run: checkLink, smoke: false, about: "a panel's item links a run from afar and copies the panel" },
  ghost: { run: checkGhost, smoke: false, about: "a player holding a strip sees a ghost where it would lie" },
  reel: {
    run: checkReel, smoke: false, about: "a light reel lays strips behind a walk and picks them up walking back",
  },
  chevron: {
    run: checkChevron, smoke: false, about: "every eighth strip a light reel lays carries a glowing chevron",
  },
  far: { run: checkFarOff, smoke: false, about: "a run's moving light shows far from its panel, out of its view" },
  wide: { run: checkWide, smoke: false, about: "a wide panel's halves share its pages and its run, and go together" },
  icons: {
    run: checkIcons, smoke: false,
    about: "an item is drawn by its icon in the inventory and by its plain picture in an item frame",
  },
  captions: {
    run: checkCaptions, smoke: false, about: "a panel's tile looked at says what it is and does over the hotbar",
  },
  create: {
    run: checkCreate, smoke: false, needs: "create",
    about: "a strip goes along with a block a Create contraption moves",
  },
  bearing: {
    run: checkBearing, smoke: false, needs: "create",
    about: "a strip and a panel on a wheel a Create bearing turns lie as it turned them",
  },
  wrench: {
    run: checkWrench, smoke: false, needs: "create", about: "Create's wrench picks up a strip and a panel, sneaking",
  },
  jade: {
    run: checkJade, smoke: false, needs: "jade", about: "Jade's tooltip on a lit strip shows its panel's color",
  },
  computer: {
    run: checkComputer, smoke: false, needs: "computercraft",
    about: "a CC:Tweaked computer sets a panel's color, at most once a second",
  },
  sable: {
    run: checkSable, smoke: false, needs: "sable", about: "a chasing run aboard a moved Sable ship is drawn in place",
  },
  display: {
    run: checkDisplay, smoke: false, needs: "create", about: "a Create Display Link's bar lights a gauge's run",
  },
  aboard: {
    run: checkAboard, smoke: false, needs: "create", about: "a chasing run a Create piston pushes goes on chasing",
  },
  power: {
    run: checkPower, smoke: false, needs: Object.keys(ENDLESS_ENERGY), settings: { power: true },
    about: "with power on and an energy mod, a panel with no energy stays dark and blinks red, given energy lights",
  },
  "luminel-gradient": {
    run: checkLuminelGradient, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a piece of red and blue strips lights the wall red by its red end, blue by its blue end",
  },
  "loose-long": {
    run: checkLooseLong, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a long run no panel lights keeps its light as the player walks along it",
  },
  "luminel-walls": {
    run: checkLuminelWalls, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, three runs color the walls nearest them, red and orange, not washed white",
  },
  "loose-luminel": {
    run: checkLooseLuminel, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a red run no panel lights lights the floor below it red",
  },
  luminel: {
    run: checkLuminel, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a red run on a ceiling lights the floor below it red, even with the run out of view",
  },
  capped: {
    run: checkCapped, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a run whose light Luminel leaves out past its cap keeps its halo",
  },
  handover: {
    run: checkHandover, smoke: false,
    about: "a run changing hands, a panel placed beside it or broken, keeps its halo and light, no gap nor flash",
  },
  "handover-border": {
    run: checkHandoverBorder, smoke: false,
    about: "a run laid across a section's border changing hands keeps its halo and light either side, with no seam",
  },
  crossfade: {
    run: checkCrossfade, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a run's halo and its light returning past Luminel's cap cross-fade without a flash or a dip",
  },
  settings: {
    run: checkSettings, smoke: false, on: ["neoforge", "forge"],
    about: "the mod list's Config button opens Glowline's settings, whose light reach slider keeps where it is set",
  },
  reach: {
    run: checkLightReach, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, /glowline reach 6 has three runs' colored light reach shorter, mixing less on the walls",
  },
  haze: {
    run: checkHaze, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a run at a low glow in a dark room at Moody brightness leaves the floor its texture",
  },
  "ghost-color": {
    run: checkGhostColor, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, the laying ghost beside a red run keeps its own color, not lit red by the run's light",
  },
  "ghost-glass": {
    run: checkGhostGlass, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, the laying ghost and a chevron on stained glass show in front of it in their own colors",
  },
  "panel-colors": {
    run: checkPanelColors, smoke: false, readsLuminel: true, needs: "luminel",
    about: "with Luminel, a panel's swatches beside the red run it lights keep their colors, near, from 14 and from "
      + "20 blocks, not relit by its light, and near and from 14 with Luminel's full-bright marks off",
  },
};

/**
 * Why the play tests cannot post their outcome as commit statuses now, or nothing: a status names a commit, so only a
 * full run of a working tree that is that commit as pushed, on clients started from it, says anything about it.
 */
function statusRefusal(args, nodes) {
  if (args.includes("--smoke") || args.some((arg) => CHECKS[arg])) {
    return "only a run of every check posts statuses";
  }
  if (args.includes("--mods")) {
    return "a run with other mods beside Glowline says nothing of Glowline as players get it";
  }
  const running = nodes.filter(answers);
  if (running.length) {
    return `a dev client of ${running.join(", ")} is running, from code that may not be HEAD's: close it first`;
  }
  if (spawnSync("git", ["status", "--porcelain"], { cwd: ROOT, encoding: "utf8" }).stdout.trim()) {
    return "the working tree has changes not committed";
  }
  if (!spawnSync("git", ["branch", "-r", "--contains", "HEAD"], { cwd: ROOT, encoding: "utf8" }).stdout.trim()) {
    return "HEAD is not pushed";
  }
  return undefined;
}

/** Posts a node's outcome as the commit status playtest/<node> on HEAD, which a release needs green on every node. */
function postStatus(node, held) {
  const sha = spawnSync("git", ["rev-parse", "HEAD"], { cwd: ROOT, encoding: "utf8" }).stdout.trim();
  const fields = [`state=${held ? "success" : "failure"}`, `context=playtest/${node}`,
    `description=${held ? "every check held" : "a check failed"}`];
  const posted = spawnSync("gh", ["api", "-X", "POST", `repos/{owner}/{repo}/statuses/${sha}`,
    ...fields.flatMap((field) => ["-f", field])], { cwd: ROOT, encoding: "utf8" });
  console.log(posted.status === 0
    ? `  posted playtest/${node}`
    : `  could not post playtest/${node}: ${posted.stderr.trim()}`);
}

/**
 * Whether a check plays on a node: when the node's client runs with the mod it needs, or one of the mods, where it
 * needs one, or the mods brought beside Glowline, by their ids, hold it.
 */
function playsOn(name, node, brought) {
  return whyNot(name, node, brought) === null;
}

// The mods that bring shader packs, whose light Luminel leaves to the pack.
const SHADER_MODS = ["iris", "oculus"];

/** Whether a node's client runs a mod beside Glowline: its development runs have it, or it is brought, by its id. */
function runsWith(node, mod, brought) {
  return nodeProperties(node)[`deps.${mod}.runs`] === "true" || brought.includes(mod);
}

/**
 * Whether Luminel draws its light in a node's client: the client runs it, and no mod bringing shader packs is brought,
 * under which Luminel leaves the light to the pack.
 */
function luminelDraws(node, brought) {
  return runsWith(node, "luminel", brought) && !SHADER_MODS.some((mod) => brought.includes(mod));
}

/**
 * Why a check does not play on a node, or nothing where it does: the node's Minecraft version comes before the first it
 * plays on, by the nodes' order, or its loader is not one it plays on; the mod it needs is neither in the node's client
 * nor brought, or the mod it must play without is; or it reads Luminel's light and a mod bringing shader packs is
 * brought, under which Luminel leaves the light to the pack.
 */
function whyNot(name, node, brought) {
  const { since, on, needs, without, readsLuminel } = CHECKS[name];
  if (since && nodes().indexOf(node) < nodes().findIndex((other) => other.startsWith(`${since}-`))) {
    return `plays from Minecraft ${since} on, where what it reads is first drawn`;
  }
  if (on && !on.some((loader) => node.endsWith(`-${loader}`))) {
    return `plays on ${on.join(" and ")} only, which alone have what it reads`;
  }
  const present = (mod) => runsWith(node, mod, brought);
  if (needs && ![].concat(needs).some(present)) {
    return `needs ${[].concat(needs).join(" or ")}, which ${node}'s client runs without`;
  }
  if (without && present(without)) {
    return `reads what is drawn without ${without}, which ${node}'s client runs with`;
  }
  const shader = readsLuminel && SHADER_MODS.find((mod) => brought.includes(mod));
  return shader ? `reads Luminel's light, which Luminel leaves to ${shader}'s shader pack` : null;
}

/** The ids of the mods --mods brings: a Modrinth project's name, or a jar's up to its version (luminel-0.1.0.jar). */
function broughtIds(mods) {
  return mods.map((mod) => (mod.endsWith(".jar") ? basename(mod).split("-")[0] : mod.split(":")[0]));
}

/** The server settings the checks playing need in config/glowline.json, as each names them, merged. */
function serverSettings(playing) {
  return Object.assign({}, ...playing.map((name) => CHECKS[name].settings ?? {}));
}

/**
 * Reaches a node's game as reachGame does, its server settings in config/glowline.json, which the game reads as it
 * starts, holding those given beside its own while it starts, and put back as they were once it has: so a client this
 * run starts, as one already running read its own. Whether it started one.
 */
function reachGameWith(node, clientProperties, settings) {
  if (Object.keys(settings).length === 0) {
    return reachGame(node, clientProperties);
  }
  if (answers(node)) {
    throw new GameGone(`${node}'s dev client already runs with its own server settings: close it, so the checks' `
      + `${JSON.stringify(settings)} are read as one starts`);
  }
  const file = join(nodeDir(node), "run", "config", "glowline.json");
  const before = existsSync(file) ? readFileSync(file, "utf8") : null;
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(file, `${JSON.stringify({ ...(before ? JSON.parse(before) : {}), ...settings }, null, 2)}\n`);
  try {
    return reachGame(node, clientProperties);
  } finally {
    if (before === null) {
      rmSync(file);
    } else {
      writeFileSync(file, before);
    }
  }
}

/**
 * Plays the checks chosen on one node, starting its client with so many Gradle properties if need be and closing it
 * again unless kept; those needing a mod only where the node runs it or it is brought, by its id.
 */
function playNode(node, chosen, clientProperties, keep, brought) {
  console.log(`\n${node}`);
  let started = false;
  let reached = true;
  const failedBefore = failures.length;
  const playing = chosen.filter((name) => playsOn(name, node, brought));
  chosen.filter((name) => !playing.includes(name))
    .forEach((name) => console.log(`  skip ${name}: ${whyNot(name, node, brought)}`));
  if (playing.length === 0) {
    return { reached: true, held: true };
  }
  try {
    started = reachGameWith(node, clientProperties, serverSettings(playing));
    const start = freshWorld(node);
    playing.forEach((name) => runCheck(name, node, start, brought));
    leaveWorld(node, failures.length === failedBefore);
  } catch (error) {
    if (!(error instanceof GameGone)) {
      throw error;
    }
    console.error(`  ${error.message}`);
    reached = false;
  }
  for (let failed = failedBefore; failed < failures.length; failed++) {
    failures[failed] = `${node}: ${failures[failed]}`;
  }
  if (started && !keep) {
    closeGame(node);
  }
  return { reached, held: reached && failures.length === failedBefore };
}

function main() {
  const args = process.argv.slice(2);
  if (args.includes("--list")) {
    const row = ([name, check]) => `${name.padEnd(20)}${check.smoke ? "smoke " : "      "}${check.about}`
      + (check.needs ? ` (with ${check.needs})` : "") + (check.settings ? ` ${JSON.stringify(check.settings)}` : "");
    Object.entries(CHECKS).forEach((check) => console.log(row(check)));
    return 0;
  }
  const valueOf = (option) => (args.includes(option) ? args[args.indexOf(option) + 1] : undefined);
  if (args.includes("--nodes") && valueOf("--nodes") !== "all") {
    console.error(`--nodes takes only all, to play every Blockpilot node; --node <node> plays one`);
    return 2;
  }
  const nodes = args.includes("--nodes") ? blockpilotNodes() : [valueOf("--node") ?? checkedIn()];
  // A jar is built for one Minecraft version and loader, named for it (blockpilot-<version>+<node>.jar), so it plays
  // that one node; Gradle would read a relative path from the node's folder, so it goes on whole.
  const blockpilotJar = valueOf("--blockpilot-jar") && resolve(valueOf("--blockpilot-jar"));
  const forNode = blockpilotJar && nodes.length === 1 && basename(blockpilotJar).endsWith(`+${nodes[0]}.jar`);
  if (blockpilotJar && (!existsSync(blockpilotJar) || !forNode || args.includes("--nodes"))) {
    console.error("--blockpilot-jar takes one node and a jar there for it, blockpilot-<version>+<node>.jar: "
      + blockpilotJar);
    return 2;
  }
  const refusal = args.includes("--status") && statusRefusal(args, nodes);
  if (refusal) {
    console.error(`--status cannot post: ${refusal}`);
    return 2;
  }
  const takesValue = ["--node", "--nodes", "--blockpilot-jar", "--mods"];
  const named = args.filter((arg, i) => !arg.startsWith("--") && !takesValue.includes(args[i - 1]));
  const unknown = named.filter((name) => !CHECKS[name]);
  if (unknown.length) {
    console.error(`No such check: ${unknown.join(", ")}. See --list.`);
    return 2;
  }
  const wanted = (name) => (named.length ? named.includes(name) : !args.includes("--smoke") || CHECKS[name].smoke);
  const chosen = Object.keys(CHECKS).filter(wanted);
  const clientProperties = [blockpilotJar ? `-Pglowline.blockpilotJar=${blockpilotJar}`
    : `-Pglowline.blockpilot=${BLOCKPILOT_VERSION}`];
  // A jar is named by its whole path, as Gradle would read a relative one from the node's folder.
  const mods = (valueOf("--mods") ?? "").split(",").filter(Boolean)
    .map((mod) => (mod.endsWith(".jar") ? resolve(mod) : mod));
  if (mods.length) {
    clientProperties.push(`-Pglowline.runMods=${mods.join(",")}`);
  }
  const unreached = [];
  for (const node of nodes) {
    const { reached, held } = playNode(node, chosen, clientProperties, args.includes("--keep"), broughtIds(mods));
    if (!reached) {
      unreached.push(node);
    }
    if (args.includes("--status")) {
      postStatus(node, held);
    }
  }
  if (failures.length) {
    console.log(`\n${failures.length} failed:\n  ${failures.join("\n  ")}`);
  }
  if (unreached.length) {
    console.log(`\nNot played, the game not reached: ${unreached.join(", ")}.`);
    return 2;
  }
  if (failures.length === 0) {
    console.log("\nEvery check held.");
  }
  return failures.length === 0 ? 0 : 1;
}

process.exit(main());

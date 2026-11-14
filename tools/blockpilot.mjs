// Blockpilot (github.com/sparten11740/mc-blockpilot) as the play tests reach it: the launcher each node's dev client
// writes as it starts, a script of commands sent through it and its replies read back, and what the game itself makes
// a script wait for. Apart from tools/playtest.mjs, so every module of the play tests reaches the game the one way.
import { spawnSync } from "node:child_process";
import { existsSync } from "node:fs";
import { join } from "node:path";
import { nodeDir } from "./nodes.mjs";

// How long a reply may take, in seconds, unless a script says otherwise.
export const REPLY_SECONDS = 60;
// How long to wait between two clicks, longer than the game's own delay between uses of the use key (4 ticks), which
// swallows a click that comes sooner.
export const USE_DELAY = "5t";

/** The game could not be started or reached: a node fails as a whole, not check by check. */
export class GameGone extends Error {}

/** The launcher a node's client writes as it starts. */
export function launcher(node) {
  return join(nodeDir(node), "run", "blockpilot", "blockpilot");
}

/** Runs a script of Blockpilot commands on a node's client; its replies, one per command. */
export function send(node, script, seconds = REPLY_SECONDS) {
  const done = spawnSync(launcher(node), ["--json", "--timeout", String(seconds), script],
    { encoding: "utf8", maxBuffer: 1 << 28 });
  if (done.status === 2 || done.error || !done.stdout.trim()) {
    throw new GameGone(`could not reach the game: ${done.stderr || done.error}`);
  }
  return JSON.parse(done.stdout).results;
}

/** Runs a script that must answer ok throughout; the last reply. */
export function must(node, script, seconds) {
  return mustAll(node, script, seconds).at(-1);
}

/** Runs a script that must answer ok throughout; every reply, a step each. */
export function mustAll(node, script, seconds) {
  const replies = send(node, script, seconds);
  const failed = replies.find((reply) => reply.ok === false);
  if (failed) {
    throw new Error(`${script}: ${failed.err} ${failed.arg ?? ""}`);
  }
  return replies;
}

/** Whether a node's client answers now. */
export function answers(node) {
  return existsSync(launcher(node))
    && spawnSync(launcher(node), ["--json", "status"], { encoding: "utf8" }).status !== 2;
}

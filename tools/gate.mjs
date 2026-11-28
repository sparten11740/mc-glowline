#!/usr/bin/env node
// The local checks that gate every push (docs/plan.md 10), run on the commit checked out with nothing beside it
// changed: the generator rerun leaves nothing changed, the lint and the tools' own tests pass, every node builds and
// passes its GameTests, every jar holds up, and where the commits since the remote's touch what is registered, a
// loader's build or its metadata, every jar boots a real server. A commit that passed is remembered in the git
// directory, so pushing it runs nothing again.
//
//   node tools/gate.mjs            gates the commit checked out, booting where it differs so from its upstream
//   node tools/gate.mjs --push     as .githooks/pre-push runs it: gates each commit git's lines on standard input send
//
// git push --no-verify skips the hook. The exit code is 0 when every commit gated passed and 1 when one did not.
import { spawnSync } from "node:child_process";
import { appendFileSync, existsSync, readFileSync, realpathSync } from "node:fs";
import { fileURLToPath } from "node:url";

/** No commit: what git names the far side of a push that creates a ref, or the near side of one that deletes it. */
const NO_COMMIT = /^0+$/;
/** What the jars are booted for: the builds, the nodes' versions, the metadata templates and the loaders' halves. */
const BOOTED_FOR = [/^settings\.gradle\.kts$/, /^build\.gradle\.kts$/, /^gradle\.properties$/, /^gradle\//,
  /^glowline\/[^/]+\.gradle\.kts$/, /^glowline\/gradle\.properties$/, /^glowline\/versions\/[^/]+\/gradle\.properties$/,
  /^glowline\/src\/[^/]+\/templates\//, /\/dev\/glowline\/platform\//];
/** A changed line that registers something with the game, in a Java file. */
const REGISTERS = "register";
/** What may lie untracked beside the commit without changing what it builds: the worktrees of other work. */
const BESIDE = ":(exclude).claude/worktrees";

/** git's output for these arguments, trimmed; null where git fails. */
function git(...args) {
  const run = spawnSync("git", args, { encoding: "utf8", maxBuffer: 1 << 26 });
  return run.status === 0 ? run.stdout.trim() : null;
}

/** The commits a push sends, from git's lines to the pre-push hook: each with the commit the remote had, or null. */
export function pushedCommits(lines) {
  return lines.split("\n").map((line) => line.trim().split(/\s+/)).filter((fields) => fields.length === 4)
    .filter(([, local]) => !NO_COMMIT.test(local))
    .map(([ref, local, , remote]) => ({ ref, local, remote: NO_COMMIT.test(remote) ? null : remote }));
}

/** Whether changes to these files, some with a changed line registering something, need the jars booted. */
export function needsBoot(files, registering) {
  return registering.length > 0 || files.some((file) => BOOTED_FOR.some((pattern) => pattern.test(file)));
}

/** The commit a push or a run gates from, as git names it, or null where git knows no such commit. */
function commitOf(name) {
  return name === null ? null : git("rev-parse", "--verify", "--quiet", `${name}^{commit}`);
}

/** Where the gate remembers the commits that passed: in this checkout's git directory. */
function passedFile() {
  return git("rev-parse", "--git-path", "glowline-gate-passed");
}

function passed(commit) {
  const file = passedFile();
  return existsSync(file) && readFileSync(file, "utf8").split("\n").includes(commit);
}

/** Runs one check, its output shown as it runs; whether it passed. */
function check(what, command, ...args) {
  console.log(`gate: ${what}`);
  return spawnSync(command, args, { stdio: "inherit" }).status === 0;
}

/** What differs from the commit checked out, beside the worktrees of other work; empty when nothing does. */
function changes() {
  return git("status", "--porcelain", "--untracked-files=all", "--", ".", BESIDE);
}

/** Gates the commit checked out against the one it is compared with for the boot; whether it passed. */
function gate(commit, base) {
  if (changes() !== "") {
    console.error("gate: commit or set aside what is changed first, so the checks see the commit alone:\n" + changes());
    return false;
  }
  const regenerated = check("the generator", "node", "tools/generate_resources.mjs") && changes() === "";
  if (!regenerated) {
    console.error("gate: the generator writes other than what is committed:\n" + changes());
    return false;
  }
  const checked = check("lint", "node", "tools/lint.mjs")
    && check("the tools' own tests", "node", "--test", "tools/*.test.mjs")
    && check("every node's build and GameTests", "./gradlew", "build", "--console=plain")
    && check("the jars", "node", "tools/audit.mjs")
    && (!bootFor(commit, base) || check("every jar's boot", "node", "tools/boot.mjs"));
  if (checked) {
    appendFileSync(passedFile(), commit + "\n");
    console.log(`gate: ${commit} passed`);
  }
  return checked;
}

/** Whether the commits from the base to this one need the jars booted; all do with no base to compare with. */
function bootFor(commit, base) {
  if (base === null) {
    return true;
  }
  const files = git("diff", "--name-only", base, commit).split("\n").filter(Boolean);
  const registering = git("diff", "--name-only", "-G", REGISTERS, base, commit, "--", "*.java").split("\n")
    .filter(Boolean);
  return needsBoot(files, registering);
}

/** The commit the checked-out one is compared with for the boot: where it parts from its upstream, or origin/main. */
function baseOf(commit) {
  const upstream = commitOf("@{upstream}") ?? commitOf("origin/main");
  return upstream === null ? null : git("merge-base", upstream, commit);
}

/** Gates each commit a push sends, each checked out to be gated; whether every one passed. */
function gatePush(lines) {
  const head = commitOf("HEAD");
  for (const pushed of pushedCommits(lines)) {
    const commit = commitOf(pushed.local);
    if (passed(commit)) {
      continue;
    }
    if (commit !== head) {
      console.error(`gate: ${pushed.ref} is not checked out; check it out and run node tools/gate.mjs there first`);
      return false;
    }
    const remote = commitOf(pushed.remote);
    if (!gate(commit, remote === null ? baseOf(commit) : git("merge-base", remote, commit))) {
      return false;
    }
  }
  return true;
}

function main(args) {
  if (args.includes("--push")) {
    return gatePush(readFileSync(0, "utf8"));
  }
  const commit = commitOf("HEAD");
  return passed(commit) || gate(commit, baseOf(commit));
}

// Run as a script, its path as the shell named it, through any link (as macOS links /var to /private/var).
if (process.argv[1] !== undefined && realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  process.exit(main(process.argv.slice(2)) ? 0 : 1);
}

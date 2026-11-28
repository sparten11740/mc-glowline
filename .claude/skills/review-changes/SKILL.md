---
name: review-changes
description: Review Glowline's uncommitted changes (staged, unstaged and untracked) against this repo's own rules (docs/plan.md, and what the build, the lint and the git hooks check) for correctness, open/closed design, modular architecture, simplicity, consistency, duplication and hygiene, and report ranked findings. Use before every commit, when asked to check or review the working tree, and when the Stop hook asks for it. Pass "fix" to apply the findings afterwards.
---

# Review changes

Review everything that is not committed yet and report what should change before it is. This is a review, not a
rewrite: do not edit files unless the arguments contain `fix` (see the end).

## 0. Project rules

The rules a machine can check are checked by machine: the build (`BoundariesTest`, the unit tests, the GameTests and
their save fixtures), `node tools/lint.mjs`, and the git hooks in `.githooks/` (each commit linted as it is staged and
its message checked by `tools/commit-msg.mjs`, each push gated by `tools/gate.mjs`). This review is for what they
cannot see. Read the sections of `docs/plan.md` the change touches: what it decides is what the change must do, and a
change that does otherwise must say so in the plan. The checks below apply on top of the general ones; where they are
more specific, they win.

If the directory is not a git repository, or has no commits yet, say so and stop: there is nothing to diff against.

## 1. Collect the change set

From the repo root:

```sh
git status --short
git diff HEAD --stat
git diff HEAD
```

`git diff HEAD` misses untracked files, so read every untracked file in full (`git status --short` lists them with
`??`; expand untracked directories with `git ls-files --others --exclude-standard`). For modified files, read enough
of the surrounding code to judge the change in context, not just the hunks. Skip binary files but note whether a
script wrote them.

## 2. Mechanical checks

Run these and treat any failure as a finding:

- **Build and tests:** `./gradlew build --console=plain` compiles all twelve nodes and runs their unit tests (the
  scenarios among them) and GameTests. Report compiler errors, failing tests and new warnings in changed files. A
  quicker `./gradlew :glowline:<node>:build` helps while fixing, but the verdict needs the full build: a change in
  shared code reaches every node.
- **Jar audit:** after the build, `node tools/audit.mjs` prints `Every jar holds up`.
- **Production boots:** when the change touches a loader's build, a metadata template, an entry point or what is
  registered, `node tools/boot.mjs` (every node, or those touched) boots each jar on a real server.
- **Generated files are reproducible:** if `tools/generate_resources.mjs` or anything it writes changed, rerun it, then
  `git status --short` again. A file that changes means a generated file was edited by hand, or the script and its
  output disagree. Leave the regenerated files in place and report it.
- **The path tables are frozen:** `git diff HEAD -- glowline/src/test/resources/strip_paths.json
  glowline/src/test/resources/corner_paths.json` prints nothing. A path number that changes its ends breaks every
  saved world (the unit tests say so too; never rewrite a table to pass).
- **Java 17 where the 1.20.1 nodes compile:** this prints nothing, or each hit is in a tree only newer nodes compile:
  `git grep -nE 'getFirst\(\)|getLast\(\)|\.reversed\(\)|Math\.clamp|case [A-Z][A-Za-z]* [a-z][A-Za-z]* ->' -- glowline/src/main glowline/src/1.20.1 glowline/src/test glowline/src/gametest`.
- **Boundaries:** the build's `BoundariesTest` fails naming each file and import that crosses a layer: each feature's
  rules know no level, loader or version tree; loaders are reached only from their own halves under `platform/`, and
  from an integration with a mod made for one loader alone, which names that loader's API as the mod does (Team Reborn
  Energy's, on Fabric, in `compat/rebornenergy/`); nothing outside a `client/` folder loads a client class; an
  integration is imported only from its own folder under `compat/`, entered by name everywhere else; and no packet API
  is imported.
- **Lint:** `node tools/lint.mjs` (the tracked files) and `node tools/lint.mjs $(git ls-files --others
  --exclude-standard)` (the untracked ones) print nothing: lines within 120 columns, no tabs, four-space indents, a doc
  comment on every type, loops and ifs at most two deep, no lambda of more than one statement in a call, no enum saved
  by its place, and Stonecutter's active node the one `settings.gradle.kts` checks in. Where the tools, the hooks or
  the lint's fixtures changed, `node --test tools/*.test.mjs` passes too.
- **Stonecutter:** every `//? if` block is closed, and a version tree holds no condition for versions outside its
  range.
- **Lang keys:** every block, item and translatable key in the diff has its lang entry, written by the generator for
  every data format, and no key in the diff is left unused.
- **Save format:** block state properties and block entity keys keep their names; data is read exactly as it is
  written, a missing key gets a sensible default, and enums go by name with a fallback, never by ordinal.
- **Network:** no custom packets (plan 2.3; `BoundariesTest` catches their APIs' imports). A payload would be a design
  change for the plan first.
- **Version bump:** code or assets changed means `mod_version` goes up before a build is handed out, in its own
  `chore(release)` commit straight after the change: a note for the commit split, not a defect.
- **Checks:** a bug found in play gets a check with its fix (a scenario, a GameTest or a play test in
  `tools/playtest.mjs`), seen failing without the fix on the node where it was found; a ported feature is shown failing
  with the rule it guards broken on purpose. Say what guards the change. Run `node tools/playtest.mjs --node <node>
  <checks>` for the checks touching it; before a build is handed out, `--nodes all`.
- **Docs:** `README.md` (players, short) and `docs/plan.md` still say what the code does.

## 3. Review

Go through the diff for each area below. Report only real problems with a concrete reason, not preferences the
surrounding code does not share.

### Correctness
- Logic errors, off-by-one, wrong sign or axis (Minecraft's yaw 0 faces south, +z; `Direction`'s order is part of the
  frozen path numbering), `@Nullable` results used unchecked.
- **Sides:** game logic runs on the server (`level instanceof ServerLevel`); the client only draws. Shared and server
  code never loads a client class; the dedicated-server boots and the GameTest servers prove it.
- **Every node:** shared code means twelve nodes. Behaviour a version tree implements agrees across its siblings
  (`src/1.20.1`, `src/1.21.1`, `src/1.21.11`); a fix in one tree is checked in the others.
- **Removal reaches every way a block goes:** players, commands, explosions, pistons (`onRemove` up to 1.21.4,
  `affectNeighborsAfterRemoval` from 1.21.5), and what the plan names besides.
- **Cost:** nothing scans the world every tick without a bound; runs are walked lazily and bounded (plan 4.1); a
  renderer does no work for what does not change.
- **Players:** every cue also has a picture, a colour or a sound, never text alone (plan section 7).

### Architecture and modularity
- **Layers, dependencies pointing inward:** each feature's rules (`dev.glowline.<feature>.rules`) touch only
  positions, directions, block states and their small world interfaces, and are unit-tested;
  Minecraft-facing code that is the same on every version is shared; `dev.glowline.mc` in a version tree holds only
  what differs between Minecraft versions, thin and delegating to shared code; `dev.glowline.platform.<loader>` holds
  only what differs between loaders, reached through `Platform`; `dev.glowline.compat.<mod>` one integration each.
- **Features stand alone:** each feature lives in its own package with its rules, blocks, renderer and tests together,
  can be switched off and removed without touching another, and reaches others only through what they offer, never
  their internals.
- **Thin edges:** a version-tree or loader class that holds rules a sibling would need too is a finding: the rule
  belongs in shared code.
- Tests sit with what they test: rules in unit tests and scenarios, game behaviour in GameTests, what only a client
  shows in play tests.

### Open/closed
- Adding a colour, a mode, a redstone setting, a scenario, a node or an integration extends a table, a registry or a
  file, and edits no chain of `if`/`switch` over kinds. Such a chain, or a growing set of boolean flag parameters, is a
  finding: suggest the table, enum with data, or interface that takes the new kind without touching the old.
- Loader and version differences sit behind `Platform` or a version-tree class. `//? if` in shared code only adapts a
  name or an import, never branches a rule; an `if (fabric)` in shared code is a finding.

### Simplicity
- The fewest concepts that do the job: no abstraction with one user "for later", no unused parameters or options, no
  indirection that does not pay for itself. Prefer deleting code to adding it.

### Consistency
- Names say what things are in the game (strip, run, joint, end, path, controller), and the same thing has the same
  name everywhere: Java, scenarios, the generator, lang, docs.
- New code follows the patterns already here: how builds wire a source set, how a tool script starts a game and reads
  its replies, how a version tree overrides a method. A second way of doing what the codebase already does one way is
  a finding.

### Duplication
- Before calling something new, grep for it. The same logic in two version trees or two loader halves belongs in
  shared code; a helper repeated across `tools/` scripts belongs in a module they share; the same constant in two
  places is one constant.

### Quality and hygiene
- Every member whose purpose is not obvious has javadoc, as every type must (the lint checks types): plain English
  with British spelling, saying what the thing is in the game and why. No comments narrating the next line.
- A tunable number is a named constant with its meaning and unit.
- No unused imports, fields, methods, keys or files; no debug output, commented-out code, TODOs without an owner, or
  stray files (logs, jars, worlds).

## 4. Report

Lead with a one-line verdict: ready to commit, or not and why. Then list findings ranked by severity:

1. **Blocking**: wrong behaviour, crashes, data loss, a node that does not build, a side or save breakage.
2. **Should fix**: open/closed, architecture, duplication, consistency and quality problems that will cost later.
3. **Nits**: hygiene and small polish.

Each finding gives `path:line`, what is wrong, why it matters and the suggested fix, in a sentence or two. Finish with
what was checked mechanically (build and tests, audit, boots, regeneration, the frozen table, Java 17, boundaries,
lint, lang keys, version bump, docs) and the result of each. If nothing is wrong in an area, say so in one line.

Then say what the change still needs checked in game that the build cannot show (the look of a strip, the ghost, the
controller, sounds), or that it needs none.

If the change set splits naturally into several commits, suggest the split (one atomic commit per fix or feature,
Conventional Commits subjects, the version bump in its own `chore(release)` commit after them), but do not commit.

## Fix mode

If the arguments contain `fix`, apply the Blocking and Should fix findings after reporting them, plus nits that are
unambiguous. Then rebuild and repeat the mechanical checks. Report what was changed and anything left undone. Never
commit.

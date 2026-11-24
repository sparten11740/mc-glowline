# Glowline: notes for coding agents

Glowline is a small Minecraft mod of LED strips that lie on any face, join up like train track and light up in colours
and moving patterns, set from a controller or by redstone. One source tree builds it with Stonecutter, the setup of
Blockpilot (github.com/sparten11740/mc-blockpilot), for twelve nodes: Minecraft 1.20.1 on Fabric and Forge (whose jar
also runs on NeoForge 47.1), and 1.21.1, 1.21.11, 26.1.2, 26.2 and 26.3 on Fabric and NeoForge. `docs/plan.md` is the
plan and its milestones; `README.md` is for players and stays short.

## Build and run

- `./gradlew build` builds every node (`<minecraft>-<loader>`) and runs its GameTests;
  `./gradlew :glowline:<node>:build` does one, as `:glowline:1.21.1-neoforge:build`, and `assemble` only builds. Jars
  land in `build/libs` as `glowline-<version>+<minecraft>-<loader>.jar`. A node's GameTests alone: `runGameTestServer`
  on NeoForge and Forge, `runGameTest` on Fabric.
- `node tools/boot.mjs [node...]` boots each built jar on a real dedicated server of its loader, as players run it,
  and the 1.20.1 Forge jar also on NeoForge 47.1.106: remapping and refmap faults show only there. Run it on the jars
  of a build before handing it out; servers are kept in `build/boot/`.
- `node tools/audit.mjs` audits the jars in `build/libs`: one for every node, each with only its own loader's metadata
  and classes, that metadata pinning its node's Minecraft versions, and no GameTests or Blockpilot in it.
- `node tools/fixtures.mjs` freezes the save fixtures every node's GameTests record (its strips as the build saves
  them, in `glowline/versions/<node>/build/fixture/`) into `glowline/src/test/resources/fixtures/<version>/<node>/`,
  once per version, for every later build's GameTests to load.
- `./gradlew :glowline:<node>:runClient` starts a dev client of that node. The active node, the one the sources are
  checked in for, is `1.21.1-neoforge`; switch it with the "Set active project to ..." tasks and switch back before
  committing.
- Assets come from `node tools/generate_resources.mjs` (blockstates, models, textures, loot tables, recipes, tags,
  lang, and the GameTests' empty site, for each data format), each feature's from its own
  `tools/resources/<feature>.mjs`. Change the generator, never what it writes; rerunning it leaves `git status` clean.
- Java 17 for 1.20.1, 21 for 1.21.1 and 1.21.11, 25 for 26.x; Gradle's toolchains fetch them.

## Layout

- `settings.gradle.kts`: the nodes. `glowline/stonecutter.gradle.kts`: the loader constants and the rename rules
  between Minecraft versions. `glowline/build.<loader>.gradle.kts`: each loader's build. `glowline/versions/<node>/`:
  each node's versions.
- Each feature has its own package, `dev/glowline/<feature>/`, holding everything it is: its rules in `rules/`, the
  same on every version, touching only `BlockPos`, `Direction`, `BlockState` and its own small world interface (the
  strip's `StripWorld`), and unit-tested; and beside them, in `glowline/src/main`, its game-facing code that is the same
  on every version (the strip's states, shapes, behaviour and registration in `Strips`), with what only a client runs
  in its `client/` (the strip's tint, its laying ghost, its chevrons). The strip comes in two kinds, the strip on a
  face and the corner strip tucked into an edge, each a block with its own state, shapes and rules (`StripKind`:
  `FaceKind` and `CornerKind`, `CornerStripBlock` extending each tree's `LedStripBlock`), sharing what joins, walks
  runs, cuts and holds through `rules/Laid`, so no code outside a kind branches on kinds; which kind a click lays is
  `rules/HandLaying`, read by placing, the ghost and the unit tests alike. A feature's tables that the generator reads
  too sit in `glowline/src/main/resources/glowline/` (the strip's colours, `strip_colours.json`). `Glowline.FEATURES`
  lists the features; each registers what it brings through `Platform`, and its client half what it draws by through
  `dev/glowline/client/ClientPlatform`, listed in `GlowlineClient.FEATURES`. The features are the strip (`strip/`)
  and the controller (`controller/`: the LED panel, `PanelControls` laying out its face, `PanelBlockEntity` lighting
  its runs, `PanelRuns` keeping which controller lights which strip, `PanelPower` paying for its light where the
  server's `PowerSwitch` has panels take energy (`rules/PowerStore`), `rules/Mode` the modes as pure functions, and in
  `client/` the face's art drawn through `Shapes`, `RunLights`, a moving mode drawn over the run's bars,
  `PanelCaptions`, the words for the tile the crosshair rests on said over the hotbar (each control's `caption`),
  `GlowLights`, the one sink a panel's client tick hands its runs' light to, as straight pieces (`RunStretches`), its
  renderer handing its runs to `HaloDrawing`, which hands every panel's halos to `client/OverLight` each frame (within
  the frame's pass, `ClientPlatform.worldDrawingInPass`, where no light renderer draws over its light), each as
  strongly as the sink does not show its piece's light, and `LooseRuns`, the runs no panel lights, walked from the
  strips the strip feature says nothing lights (`StripLights.loose`) as they change, each casting its light and halo as
  a still run in its own colours would), and the
  light reel (`reel/`: `rules/ReelTrail` the trail as its player
  walks, `Reeling` laying each strip through the strip item's own placing and picking it up through the player's own
  breaking, so claims refuse it as they refuse a hand, and `LightReelItem` in each version tree). What
  moves on a client goes by `client/DrawingClock`, never the level's time; `client/CalmLights` is the player's
  calm-lights setting, and `client/LightReach` how far they have a run's coloured light reach, set on their own settings
  screen's slider (`client/GlowlineSettingsScreen`, handed to the game by `ClientPlatform.settingsScreen`) or by their
  own client's command `/glowline reach` (`client/GlowlineCommand`, by `ClientPlatform.clientCommand`), both kept in
  `client/ClientSettings`; to `client/OverLight` a feature's client half hands what glows of itself (the halos, the
  laying ghost, the chevrons), written as corners into the quads a light renderer draws over the light it lays on the
  picture once it has laid it (`OverLight.Renderer`, which `LuminelSink` is: the one drawing handed to Luminel's
  `drawAfterLights`, while the handle it gave says Luminel calls it), into the batch it is handed over for
  (`OverLight.Batches`: the halos, and the ghost where it lies in water, by `OverLight.onFaces`, into Luminel's frame's
  `quads()`, drawn ahead of translucent blocks; the rest of the ghost and the chevrons, by `OverLight.overlay`, into its
  `overlayQuads()`, drawn once those are), boxes by their faces turned to the camera (`Boxes`), else drawn within the
  frame where that batch belongs (the frame's pass, `ClientPlatform.worldDrawingInPass`, for what lies on faces; after
  translucent blocks for what stands over the world), a hair nearer the camera than it lies (`client/DrawnNearer`, by
  the numbers Luminel pulls its quads by, so a halo seen from far off does not stripe against its face), each helper
  registering both together. A feature reaches
  another
  only through what it offers: the controller lights strips through `strip/StripLights` and hears of strips changing
  through its watchers, so the strip knows nothing of controllers.
  Server settings are in `config/GlowlineConfig`, a JSON file of Glowline's own read as the game starts.
- `glowline/src/<range>` (1.20.1, 1.21.1, 1.21.11, the last serving up to 26.3): what differs between Minecraft
  versions, each tree serving the versions from its own up to the next. A feature's class that overrides Minecraft's
  (the strip's `LedStripBlock`) sits in that feature's package in every tree, keeping only its version's signatures and
  handing the work to shared code; `dev/glowline/mc/Mc` names things and sets up properties as the version wants. A
  plain rename between versions goes in the rename rules instead.
- `dev/glowline/platform/`: one loader each in `fabric/`, `neoforge/` and `forge/` (entry points, the energy
  capability, `NeoForgeEnergy` and `ForgeEnergy`, and GameTest glue), and `forgelike/` for what NeoForge and Forge do
  alike (`ForgelikePlatform`), whose imports `//? if neoforge` switches; each with what only a client runs in its own
  `client/`, which the entry point starts only on a client. Nothing outside these names a loader, but an integration
  with a mod made for one loader alone, which names that loader's API as the mod does (Team Reborn Energy's, Fabric
  API's transactions). `dev/glowline/compat/<mod>/` holds the optional integrations (Create's `CreateCompat`,
  CC:Tweaked's `PanelPeripheral`, on a client only Luminel's `LuminelSink`, and on Fabric, entered with each energy
  store offered, Team Reborn Energy's `RebornEnergy`), each entered by name from `compat/Compat`'s tables only when its
  mod is loaded, or found by the mod itself where it looks for plugins (Jade's `JadePlugin`, by its annotation and the
  `jade` entry point; Mod Menu's `ModMenuPlugin`, by the `modmenu` entry point, opening the player's own settings), and
  left out of a node whose `gradle.properties` names no build of it (`deps.<mod>=<Modrinth project>:<version>`, or a
  whole Maven coordinate from a repository `integrations.gradle.kts` names, which it compiles against;
  `deps.<mod>.runs=true` runs it beside Glowline in development too). Luminel's API
  is in no public repository yet: a node saying `luminel=true` compiles against `dev.luminel:luminel-api` from the
  local Maven repository where it is there (`./gradlew :luminel-api:publishToMavenLocal` in Luminel's repository),
  else leaves the integration out, as CI does. Its unit tests run against Luminel's test kit,
  `dev.luminel:luminel-api-testkit`, where that is there too (`:luminel-api-testkit:publishToMavenLocal`), and are
  left out without it. `-Pglowline.requireLuminel` makes a missing API or test kit fail the build.
- `glowline/src/gametest`: the GameTests, a source set every node runs in development and none puts in its jar. The
  tests are in `dev/glowline/gametest/`, the same on every node: `GlowlineTests.TESTS` lists them (the scenarios, played
  through the game, among them), and each loader's `GlowlineGameTests` hands the game one GameTest, `all`, that plays
  them on a cleared site, as that loader and version runs GameTests (annotations up to 1.21.4, a registered test
  function and instance from 1.21.5). On Fabric they are a mod of their own, `glowline-gametest`.
- `glowline/src/generated/<format>/` and `glowline/src/gametest/generated/<format>/`: what the generator writes, by data
  format (each node's `data_format`). `src/test/resources/scenarios/`: the test scenarios that the unit tests, the
  GameTests and the play tests (`tools/scenarios.mjs`) all play. Each lay's look must be one a player can have: within
  reach of the point clicked, standing clear of every block, or the play test refuses it.

## Rules the code keeps

- **Sides.** Game logic runs on the server. Client-only classes live in `client/` and are never loaded by shared or
  server code.
- **Saves.** What the last release saved still loads: a missing key gets a sensible default, enums go by name with a
  fallback, a block state property is never removed or renamed, and the path tables (`strip_paths.json`,
  `corner_paths.json`) are frozen, a number never changing its ends. Each release's save fixture
  (`src/test/resources/fixtures/<version>/<node>/`, never recorded over) loads as it was saved on its node and on every
  newer Minecraft version's, as the GameTest `SaveFixtures` checks.
- **Network.** No custom packets: the controller is a touch panel worked in the world, as Skyliners' LED panel is (a
  touch is a block's use, its hit point a tile by the layout the client draws, checked on the server), and the world
  learns of changes through block entities' update packets.
- **Other mods.** Every integration is optional: compiled against, loaded only behind a mod-list check, and left out
  of a node where the other mod has no build. A play test that needs one names it (`needs`) and plays only where the
  node's client runs with it.
- **Cost.** Nothing scans the world every tick without a bound; runs are walked when they change, not every tick; a
  setting is sent when it changes, not every tick; animated modes never remesh or relight.
- **Players.** Some players are young children who cannot read yet: every control and cue also has a picture, a colour
  or a sound, never text alone.
- **Flashing.** Every mode, colour and cause keeps the limits in `docs/plan.md` 4.5: at most two brightness cycles a
  second, a red change at most once a second, no one-tick switches, and a calm form of each mode; the flash-budget test
  that comes with M2's modes checks them. The one exception is a strip that is its own redstone indicator, which
  follows its signal at once as a redstone lamp does (decision 18).
- **Versions.** A rename between Minecraft versions goes in the rename rules; anything more in a `//? if` block or the
  range's own tree. Every node builds in CI from the start.

## Code style

- Java 17 in everything the 1.20.1 nodes compile (`src/main`, the platform trees): no pattern-matching `switch`, record
  patterns, `getFirst`, `reversed` or `Math.clamp`. Four-space indents, comments wrapped at 120 columns.
- Every class has javadoc, and so does every member whose purpose is not obvious: plain English saying what the thing
  is in the game and why. No comments narrating the next line.
- Names say what things are in the game. A tunable number is a named constant with its meaning and unit.
- Methods nest loops and ifs at most two deep; no multi-statement lambdas inside calls.

## Workflow

- **Commits** are atomic, one change each, with Conventional Commits subjects (`feat(strip): ...`,
  `fix(controller): ...`, `chore(release): ...`). The body says what changed for the player and why.
- **Review before every commit** with the review-changes skill (`.claude/skills/review-changes/SKILL.md`; agents
  without skills follow that file as a checklist), and fix what it finds first: open/closed, the layers, simplicity,
  consistency and no duplication as much as correctness. In Claude Code, a Stop hook (`.claude/settings.json`) asks for
  the review whenever a session stops with changes not yet reviewed.
- **CI.** Local checks gate every push: the generator rerun leaves nothing changed, `./gradlew build` with every
  node's GameTests passes, and `node tools/audit.mjs` holds, with `node tools/boot.mjs` too where a change touches what
  is registered, a loader's build or metadata. GitHub Actions (`.github/workflows/build.yml`, the same checks with a
  boot of each jar, one job per node) runs only when Jan asks for it (`gh workflow run build.yml`), as its minutes cost
  money; the release workflow still runs on a release tag. A red build is fixed before anything else lands.
- **Test in game with Blockpilot** on the nodes it runs on: `node tools/playtest.mjs --node <node> --smoke` checks a
  node starts and the mod works at all; `node tools/playtest.mjs --node <node> [checks...]` plays what has gone wrong
  before, and `--nodes all` every Blockpilot node. With no client of the node running, the script starts one with
  Blockpilot's release jar (`runClient -Pglowline.blockpilot=<version>`), or with `--blockpilot-jar <jar>` one built
  locally and not yet released, and closes it at the end unless `--keep`; it plays in a fresh flat world,
  `glowline-test`, which stays to be looked at when a check fails. A check needing another mod plays where the node's
  client runs it, or where `--mods` brings it from Modrinth or as a local jar: `luminel` takes Luminel's jar for the
  node (`--mods <luminel>/build/libs/luminel-<version>+<node>.jar`), as Luminel draws on every node it has a jar for.
  Close a dev client with Blockpilot's `quit`, which saves its world. GameTests run the same scenarios headless on all
  twelve nodes. A bug
  found in play gets a check with its fix, seen to fail without it on the node where it was found (the commit body says
  so). Say plainly what was not checked in game.
- **Versions.** Semantic versions; a build handed out for testing gets its own `-alpha.N`, in its own
  `chore(release)` commit. Two jars never share a version.
- **Releases.** Pushing the tag `v<mod_version>` releases that build (`.github/workflows/release.yml`) as a GitHub
  release, a prerelease for an alpha or beta, with the `feat` and `fix` subjects since the last tag as its notes, so
  those subjects are written for players. It refuses unless every Blockpilot node was played green on the tagged
  commit: run `node tools/playtest.mjs --nodes all --status` on it first, once it is pushed. Before tagging a release,
  freeze its save fixtures: `node tools/fixtures.mjs` straight after `./gradlew build` on its commit, committed with it.

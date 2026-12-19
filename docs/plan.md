# Glowline: plan

Glowline is the useful LED strip: strips that lie on any face, join up any way they are laid, without any tool, and glow
in colors and moving patterns, set by pictures on a controller or by redstone; and strips that do work in survival,
showing a redstone level, a chest's fill or nearby monsters, and leading the way home through a cave. It grows out of
Skyliners' hand-laid LED strips (`LedStripLineBlock`, `StripPath`) and its LED panel (`LedSetting`, `LedLights`).

This is the second version of the plan, after review by a panel of six (build engineering, rendering and performance,
gameplay, other mods, testing and releases, young players and safety). Each milestone ends in a release that works on
its own. Jan's decisions on it are in section 13.

## 1. Goals, non-goals and where it stands

Goals:

- Strips that are a joy to build with: on floors, walls and ceilings, joining straight on, round turns, round the
  outside of a block and into inside corners, the strip already down turning to meet a new one.
- A controller worked by pictures, colors and sounds alone, for children who cannot read.
- Useful in survival: crafted cheaply without the Nether, showing redstone, levels and danger, lighting the way home.
- Works with the mods people build with: Create, CC:Tweaked, Jade, Sodium and Iris.
- On the versions people play: Minecraft 1.20.1, 1.21.1, 1.21.11, 26.1, 26.1.1, 26.1.2, 26.2, 26.3, 26.4 and 26.4.1.
- Safe to look at: nothing flashes faster than photosensitive guidance allows, and a calm setting takes the motion out.
- Cheap: no world scans every tick, nothing remeshed or relit while a pattern runs, no packets per tick.

Non-goals: light shows to rival RGBCraft's (moving heads, show consoles), per-block real colored light in the first
releases (see 4.6), and Quilt-specific builds (Quilt runs the Fabric jar).

Others in the niche, from their listings (13 Nov 2026): Ledz (NeoForge only, 1.21.1 and 26.x, edge strips, gradients
and a color wash, a few hundred downloads), RGBCraft (NeoForge and Forge, alpha, cables, 18 effects, light shows),
Smart LEDs (Forge 1.19.2). None ships on Fabric; only RGBCraft on 1.20.1. Glowline sets itself apart by its
tool-free joining, its survival uses, its picture-only controller, and Fabric and 1.20.1.

## 2. Targets and build

### 2.1 The matrix

The rule: each modding era's anchor version and the newest drops.

| Minecraft | Java | Fabric | NeoForge | Forge |
|---|---|---|---|---|
| 1.20.1 | 17 | yes (Fabric API 0.92.x) | the Forge jar, which NeoForge 47.1 loads | yes (47.4.x) |
| 1.21.1 | 21 | yes | yes (21.1.x) | M7 (52.1.x) |
| 1.21.11 | 21 | yes | yes | M7 (61.2.x) |
| 26.1, 26.1.1 | 25 | 26.1.2 jar | 26.1.2 jar (beta) | no |
| 26.1.2 | 25 | yes | yes | M7 (64.1.x) |
| 26.2 | 25 | yes | yes | M7 (65.1.x) |
| 26.3 | 25 | yes | yes | M7 (66.1.x) |
| 26.4 | 25 | yes | yes (beta) | M7 |
| 26.4.1 | 25 | yes | no build yet | M7 |

Twelve nodes from the start: 1.20.1 on Fabric and Forge, and 1.21.1, 1.21.11, 26.1.2, 26.2 and 26.3 on Fabric and
NeoForge. 26.4 on both and 26.4.1 on Fabric joined them in 1.2.0 (Jan, 18 Dec 2026): fifteen. 1.21.11 is there for
its players: it has the most Modrinth modpacks on Fabric (about 2,950) after 1.20.1 and 1.21.1.
Forge after 1.20.1 needs ForgeGradle 7 as a third build plugin beside ModDevGradle and Loom, for very few players (at
most 24 Modrinth modpacks per version, against thousands on Fabric and NeoForge), and none of the mods in section 8 has
a Forge build after 1.20.1; it is milestone M7, taken when players ask.

The 1.20.1 Forge jar runs on NeoForge 47.1 only if: its mod constructor takes no arguments and uses
`FMLJavaModLoadingContext.get()` (Forge 47.3.10's constructor injection crashes NeoForge 47.1); `loaderVersion` is
`[47,)` and the `forge` dependency `[47.1,)`; and CI boots it on a NeoForge 47.1.106 server, which `tools/boot.mjs`
installs. It is published tagged `forge` and `neoforge`.

### 2.2 Layout (Blockpilot's, extended)

- `settings.gradle.kts`: Stonecutter 0.9.8 (as Blockpilot; upgrade both together), one node per
  `<minecraft>-<loader>`, each built by `build.<loader>.gradle.kts`; `vcsVersion` is `1.21.1-neoforge`. A
  `-Pglowline.nodes=...` filter to build only some nodes locally is still to come; `:glowline:<node>:build` builds one.
- Root `build.gradle.kts`: ModDevGradle (`moddev` and `legacyforge`, 2.0.148), Fabric Loom (`fabric-loom-remap` up to
  1.21.x, `fabric-loom` from 26.1, through `loom-back-compat`).
- `glowline/stonecutter.gradle.kts`: constants `fabric`, `neoforge`, `forge` and the derived `forgelike`; rename rules
  only upward from the checked-in node (Blockpilot's list to start); differences below it go into the version trees,
  not into renames.
- `glowline/build.forge.gradle.kts` (legacyforge, 1.20.1): the production jar is `reobfJar`'s output, sent to the root
  `build/libs`; a `META-INF/mods.toml` template (`mandatory=true`); `pack.mcmeta` with `pack_format` 15; no mixins in
  phase 1 (if ever needed: `MixinConfigs` manifest attribute, refmap, the 0.8.5 processor).
- `glowline/versions/<node>/gradle.properties`: exact versions, matching what Blockpilot's jars pin; `data_format`
  (section 2.4); `deps.<mod>=<version>` for each integration, blank where the mod has no build.
- Code:
  - `src/main` (shared, compiled by every node, so Java 17 language and API: no pattern-matching `switch`, record
    patterns, `getFirst`, `reversed` or `Math.clamp`), one package per feature: its rules in `<feature>/rules`, which
    touch only `BlockPos`, `Direction`, `BlockState` and a small world interface (`StripPath`, joining, run walking,
    modes and their timing, the flash limits, redstone mapping), and beside them its game-facing code that is the same
    on every version.
  - `src/1.20.1`, `src/1.21.1` and `src/1.21.11` (serving 1.21.11 to 26.4.1, as M0 confirmed to 26.3): what differs
    between versions. A feature's classes that override Minecraft's (blocks, block entities, renderers) sit in its
    package in every tree, keeping only their version's signatures; `dev/glowline/mc/Mc` names things (`Mc.id(path)`)
    and sets up properties as each version wants.
  - `dev/glowline/platform/<loader>/`: entry points, registration, events and the GameTest glue; reached only through
    `Platform`, whose `block(name, factory, properties)` takes a factory, so 1.21.2's `Properties.setId` fits.
    NeoForge and Forge share `platform/forgelike`, switching only their imports.
  - `dev/glowline/compat/<mod>/`: integrations, excluded from a node whose `deps.<mod>` is blank.
- Version differences to plan for: `MapCodec` and `useWithoutItem` (1.20.5); `HolderLookup.Provider` in block entity
  data (1.20.5); `Properties.setId` and the new `updateShape` and `neighborChanged` signatures (1.21.2);
  `affectNeighborsAfterRemoval` replacing `onRemove` (1.21.5); `ValueInput` and `ValueOutput` (1.21.6); render states
  for block entity renderers (1.21.9); `VertexConsumer.addVertex` (1.21); `ResourceLocation` to `Identifier`
  (1.21.11); the 26.x renderer (`renderpearl`, Vulkan as an option from 26.2).

### 2.3 Networking without custom packets

The controller is touched in the world, as Skyliners' LED panel is (section 4.3): a touch is the vanilla use of a block,
whose hit point the server turns into a tile by the same layout the client draws, and checks there; the world sees
changes through the block entities' update packets. No menu, no `SimpleChannel`, no Fabric packets, no
`CustomPacketPayload`.

### 2.4 Generated resources

`tools/generate_resources.mjs` writes blockstates, models, recipes, loot tables, tags and lang by data format, into
`glowline/src/generated/<format>/`, added to each node by its `data_format`. Formats: 1.20.1 (plural folders, item
results); 1.21.1 (singular folders `recipe`, `loot_table`, `tags/block`, result `id`); 1.21.4 and later (string
ingredients from 1.21.2, item model definitions in `assets/<id>/items/`). The strips' paths come from a table Java
writes (`strip_paths.json`), so the generator never re-derives them. Recipes name vanilla items only, plus Glowline's
own tags. Rerunning the generator leaves `git status` clean; CI checks that.

Each item is drawn by its inventory icon (decision 20), drawn by hand as a 32 px PNG in `tools/resources/icons/`: a
strip everywhere; a panel in the inventory, the hotbar and the creative tab, and elsewhere, in hand,
dropped and in a frame, by the plain texture their feature's generator draws. From 1.21.4 such an item's definition
chooses by where it is drawn (`minecraft:display_context`). Before, the game cannot be told so in data, and each
loader's client half wraps the item's baked model (`ClientPlatform.inventoryIcon`, asked for by the item's feature):
NeoForge and Forge hand the game the icon as it asks the model how a screen draws it; Fabric draws the icon's quads in a
screen through the Fabric Rendering API, so under Sodium without Indium the item is drawn plain there too. Every pixel
of an icon is solid or clear, or the generator refuses it (`tools/resources/icons.mjs`): a strip's item is drawn in its
block's cutout layer, where a pixel part see-through is drawn solid, so a soft glow round an icon would come out a hard
band.

## 3. The strip (milestone M1)

- One `led_strip` block, waterloggable as rails are (pools, aquariums, flooded caves). Its way through its block is one
  of 144 paths (two ends, each lying on a face at the middle of one of its edges; through the middle of one face,
  straight or bending round, or round the inside corner across two faces). Each end is plain, round (filling the
  corner where it goes on round the outside of a block) or cut, in the state properties `first_end` and `second_end`
  (panel, 14 Nov 2026). The path is an integer state whose meaning is frozen: Java writes `strip_paths.json` (number to
  ends), committed, and a unit test fails if any number's ends change.
- Bars 1 px thick and 2 px wide, outlined as drawn for aiming and breaking, and walked over and through as rails are:
  no collision (Jan, 14 Nov 2026).
- Laid by hand it joins as track does: strips already running toward it first, then those with an end free to turn; with
  none, the way the player looks, up a wall when they look steeply. A strip beside it is met along the face it is laid
  against before round a corner onto another, so at a room's corner under its ceiling or along its floor a run along one
  wall turns onto the other, rather than the two meeting on the ceiling or the floor (Jan, 23 Nov 2026). A joint forming
  plays a snap and a brief glint, and each strip it joins glints too, so a player sees what turned. A translucent ghost
  shows how it will lie and which neighbors will turn (M2): the strip in the color held, the strips it turns in faint
  white, worked out on the client by the rule laying keeps and drawn after the level's translucent blocks, through each
  loader's own hook, or over a light renderer's light while one draws over it (`OverLight`, section 4.6), so it keeps
  its own color. What of it lies in water is drawn before translucent blocks instead, as the halos are, so the water
  over it shows it through: drawn after them, it lay behind the water's surface, which hid it as a block would (Jan,
  23 Nov 2026).
- Sneaking while laying gives a strip that joins and turns nothing. Shears on a strip's end cut that joint, saved in its
  block state (so structures, contraptions and schematics turn it with the strip) and drawn as an end cap, so two runs
  can meet end to end in different colors; shears on a cut end mend it, with a snap.
- Held by any face with a sturdy center (glass, slabs, copycats and framed blocks included), and by
  `#glowline:holds_strips` for pack makers. Refused, or where its space is taken: no item used, a dull thunk and a
  puff of gray smoke.
- Goes when what holds it goes, and gives one strip back; registered with Create as attached to each face it lies on
  (`compat/create/CreateCompat`, Create 6 on its three nodes) and tagged `#create:brittle`, so a contraption carries it
  with its block and sets it down after it, turned as the contraption turned it round any axis (Create's own turning
  knows a strip's path only round the upright one, so its transformer for strips and panels is registered too: a
  bearing's wheel stopped sideways otherwise left them lying as they lay). `PushReaction.DESTROY`, so pistons are not
  blocked.
- A glow in its block state: dark, low, mid or full, giving light 0, 5, 9 or 12 (full keeps mobs from spawning along
  a path, even in the Nether); laid, a strip glows full. The controller picks it for its run, in M2 (Jan, 14 Nov 2026;
  decision 9). Its face shows a share of its color by its glow (`Glow.looks`): dark 0.16, faintly, as an LED switched
  off does; low 0.75 and mid 0.875, most of it, so a dim strip still looks lit beside the wall it lights, which the
  game's brightness setting may draw nearly as bright as at full. At half its color, low looked a dark bar under the
  wall its own light lit (Jan, 23 Nov 2026).
- 17 items, one per color: undyed warm white and the 16 dyes (white dye cool white, black dye UV violet). One item per
  color keeps recipes and item models plain JSON on every version, with no item data.
- **The corner strip** (asked for by Jan, 16 Nov 2026; decision 17): a second kind of strip, tucked into the edge where
  two faces of its block meet (a ceiling and a wall, a floor and a wall, two walls), for coves, where a strip on a face
  lies half a block from the corner at best. No item of its own (named "Corner LED Strip" in lang): a strip's item
  lays one, in this order (`HandLaying`, the one rule placing and the laying ghost both read, so the ghost shows
  exactly what a click places, and nothing where a click is refused): where a corner strip beside the block has a free
  end running into it, along an edge something holds there, wherever the click aims, so a cove is laid on clicking
  anywhere on the next block's ceiling or wall; else where the click lands within 3 pixels of an edge of the face
  clicked whose other face holds a strip too, on either face at the line, so a player three blocks off looking up at
  where a ceiling meets a wall has about 4.4 degrees of view to hit (3.0 on the wall, 1.4 on the ceiling) and one
  aiming at a face's middle quarter never does; else a strip on the face, as before. A click on a corner strip itself
  lays the next one past its free end nearest the click, where the block past that end is free itself
  (`HandLaying.pastCornerEnd`, which the item's own placing, the ghost and the unit tests all read; the scenario
  `corner-end-against-a-wall`), so a player clicking ahead along a wall lays a whole cove without precise aim, and an
  end against a wall lays nothing past it, never a strip beyond the wall. Sneaking lays by look and
  aim alone, turning nothing, so it still gives a strip on the face beside a corner run. Of the ways a corner strip
  could run it takes one along the edge aimed at, then one whose ends both lead on rather than into what holds it, so
  in a room's corner it turns round the corner by itself, then straight, then as the frozen table lists them, which
  keeps a cove on its ceiling or floor unless aimed down the corner between two walls. A click whose space is taken
  is refused with the thunk and puff of a strip nothing holds, for strips too. Its own block, `corner_led_strip`, and
  its own frozen table, `corner_paths.json` (`CornerPath`): 36 paths, 12 straight along a whole edge and 24 turning
  along two edges that meet at a corner of the block, each end at a corner of the block, so corner strips join only
  each other, as track does by the strip's own rules (`CornerLaying`), with a snap and a glint; ends plain or cut,
  never round, by shears as on strips; waterlogged and glowing as a strip, by the same properties: 1,152 states,
  pinned by a GameTest. Held while either face at each edge it lies along holds it, popping off with its strip
  otherwise; broken, it goes alone, its neighbors staying. A square bar 2 px each way tucked into the edge, its two
  faces against the block's lit as a strip's; no diagonal diffuser, as a panel's moving light covers each bar with a
  box of its own, which would show round one. Everything else is a strip's: the block entity, drops, dyes, redstone
  indicators, Create and structures turning it, its tags, Jade, and being lit by panels in runs of its own kind,
  walked as one with strips' (`Laid`, `StripRuns`), its halo on both faces at its edge and the light Luminel casts
  facing out of the corner between them, from a quarter block out of it (4.6). Play tests `corner`, `corner-snap` and `corner-fades`; screenshots of a cove, a
  skirting and a room's corner turning down, lit red at midnight, were taken on 1.21.11 NeoForge (16 Nov 2026).
- **Junctions** (asked for by Jan, 6 Dec 2026, with a third strip lying loose beside a run's bend; decision 19): a T, or
  a cross where four strips meet, flat on one face. A strip laid by hand whose end meets the side of a strip lying flat
  beside it on that end's face, whose ends both join strips already, plain at both (no end free to turn, none cut, none
  going round a corner), turns that strip into a junction, with an arm to each strip it joins: the two of the strip it
  was and one to the new strip, which runs straight out from it unless it joins another strip too; a strip laid against
  a T's free side makes it a cross. Laying joins strips already running toward the new one first, then those with an
  end free to turn, and only then such a side, so a strip laid by a run's end still bends that end round to it, and a
  junction forms only by a run's middle or a bend, where a strip used to lie loose. Sneaking still lays a strip that
  joins and turns nothing. Its arms are plain, never cut nor round, and join strips beside it on its face as a strip's
  ends do; shears near an arm cut it off, the junction a strip again along its other two arms (a T, from a cross) and
  the strip it joined there cut and capped, so a branch can be lit apart, and shears on that cut end mend it, the
  junction taking its arm back. Once an arm joins no strip, as when the strip there is broken, the junction goes back
  the same way, keeping the arms that join strips. Its own block, `led_strip_junction` ("LED Strip Junction" in lang),
  with its shape as an integer state frozen as a strip's path is (`junction_shapes.json`, `JunctionShape`): 30 shapes,
  each a face and the edge of it with no arm, or none for a cross; with the glow and waterlogging, 240 states, drawn
  from one model per shape, its bars a strip's, from its face's middle out to each arm's edge. Everything else is a
  strip's, as for the corner strip: the block entity, drops (one strip), dyes, indicators, Create and structures
  turning it, its tags, Jade, its halo, laid out round its middle as any strip's (4.6), and the light it casts.

## 4. Color, the controller and modes (milestone M2)

### 4.1 Runs and who owns them

- A run is the strips joined end to end, branching at junctions (section 3), found by walking the joints out from one
  strip, each strip known by its fewest joints from it, bounded (256 strips, in the server config) and never into
  unloaded chunks. Walking happens lazily, at most once a tick, after a strip in it is placed or removed by
  any means (`onPlace` and removal, which commands, explosions, pistons, Create and WorldEdit all reach).
- A per-level index from strip to controller lets a change find its run without scanning every controller.
- A run has one controller: the first placed. A second controller touching it blinks its lamp gray, buzzes and controls
  nothing. When a new strip joins two runs, the controller placed first takes both. A broken controller hands its runs
  back to their strips' own dyes. Strips past the bound keep their own dye, and the boundary strip blinks gray while a
  player looks at the controller.
- Sneak-using a controller's item on strips links up to 8 runs within 32 blocks to it, so it can be hidden and drive a
  whole facade. Sneak-using a controller with another controller item copies its settings (decision 13).

### 4.2 Color

- Each strip's block entity holds its dye and one effective tint, written by the server: its dye, or its controller's
  color at the mode's base level. A controller's change sets the tint along its run; the color provider reads only
  the block entity of the position it is handed, null-safe, so it works the same in vanilla, Sodium, Embeddium, Create
  contraptions, Sable ships, Ponder and schematics. A strip whose tint changes on the client marks only its own section
  dirty, without forcing an immediate rebuild.
- A dye used on an uncontrolled strip dyes its whole run (sneak: just that strip). A dye used on a controlled strip sets
  the controller's color, and a wave of the new color flows out along the run from the strip clicked.
- The controller's colors are the same 17 as the dyes, in rainbow order (red to pink, then brown, then the neutrals),
  each with a familiar item as its picture (a poppy, a carrot, a sunflower, slime, lapis, amethyst), plus "own colors":
  the run keeps its hand-dyed pattern (a candy cane, a flag) and the controller only dims, switches and animates it.

### 4.3 The controller: Skyliners' LED panel

The controller is the LED panel that sets the strips round each story of Skyliners' rocket (`LedPanelBlock`,
`LedControls`, `LedControlsArt`, `TouchPanel`, `TouchPanelArt`, drawn by `LedPanelRenderer`), ported with its look and
feel: a slim panel of dark glass in a black casing, one block square, on any face, touching a run; a touch panel worked
in the world, with no screen opening, every control a picture.

- Touching a tile changes the run at once, with a note or a click. The tile under the crosshair brightens and stands a
  hair larger; what is picked now has a white border inside its edge; a tile that can do nothing now is dimmed; the
  game's block outline is left off, the tile looked at lighting up in its place. Server and client work out the tile
  from the same layout, so what lights up is what a touch does.
- Its face has pages, chosen by three tabs along its bottom, each a picture: a paint drop (colors: the 17 swatches and
  "own colors", six by three), a sun (brightness and pattern: four suns from a dark ring struck through to blazing,
  giving light levels 0, 5, 9 and 12, capped by the server config, and a little strip for each mode doing what it
  does), and redstone dust (the redstone settings of section 5 and the alarm).
- Each kind of tile has its own sound: swatches chime pitched by their place in the rainbow, suns rise in pitch, modes
  each have a short sound (a whoosh, a twinkle, a beat), redstone tiles click like a lever, tabs turn a page.
- Looking at a swatch or a mode for a moment previews it on the run, on the looking player's client only; touching
  commits it.
- A wide panel, two blocks wide (as Skyliners' wide screens are, `WideScreenBlock`), its own item crafted from two
  panels, shows two pages side by side for those who want every control at hand; panels placed side by side stay
  separate controllers. Its left half always shows the paint drop's page, without tabs, and its right half the sun's
  and redstone's pages, with a tab for each and the lamp, so no tab shows twice (decision 14).
- A wave flows along each run the controller drives when it is placed and after every change, with a rising chime.
- The panel's lamp, a corner of its face, says why a run is dark, by picture and sound: an unlit redstone torch (Switch
  with no signal), a strip with a gap (touching no run), a gray blink (another controller owns it), a slower red blink
  (it cannot pay for its light, where the server has panels take energy, section 8).
- The setting lives in the controller's block entity and reaches clients through its update packet.
- A contraption that turns a panel round turns its face with it, and sets it down so: on a wall, by quarter turns from
  upright kept in its block state (`turn`, which nothing else sets), so a wheel stopped sideways leaves its face as it
  was drawn turning, not snapped upright.
- A panel lies in water as a sign does (Jan, 17 Nov 2026: panels should not block water): hung in water, or with water
  poured on it, it is waterlogged, each half of a wide panel by its own block, and its water stays when it goes; water
  flowing beside a dry panel goes round it, as it did before. Before, hanging one took its block's water away.
- Built so far (14 Nov 2026): the panel a block square on a wall, floor or ceiling; the paint drop's page (the
  swatches round the color wheel, then brown, the whites and grays, and own colors, ordered from the color table)
  and the sun's page (four suns setting the glow, the dark one with two eyes in its ring); its tiles lit under the
  crosshair and set ones bordered; runs walked and kept by the first panel placed, as 4.1 says, but not yet linked,
  copied or bounded per strip; a strip shows the panel's color from its block entity, not saved. The nine modes,
  each a pure function (`controller/rules/Mode`) held to 4.5's limits by a unit test sampling every mode in every
  color, with a tile each under the suns, a little strip doing what its mode does; a moving mode is drawn by the
  panel's renderer as an opaque box a hair over each bar, in the mode's color at full brightness (my call, 14 Nov
  2026: exact colors on any strip, the mesh never changed, where light added over a dimmed mesh could not show a
  pure color over the dim base; whether shader packs draw it glowing is for M5). The wave, brightening toward white
  as it passes each strip over at least 4 ticks, on placing (with a beacon's rising chime) and on every change (with
  the control's own note); the lamp at the bottom row's end (a dot in the run's color, a strip with a gap, a slow gray
  blink), a touch on a dark panel answered by a low note as well; a swatch, sun or mode looked at for half a second
  previewed on the run for that player. Dyes on strips as 4.2 says, the panel taking the color of a dye used on a
  strip it lights (its wave flowing from the panel, not from the strip dyed). Calm lights: a client setting in
  config/glowline-client.json (auto, on, off), the server's calmWorld in config/glowline.json sent with each panel; each
  mode's calm form never swings one way and back within a second, which the unit test checks too. Fullbright strips
  on Fabric 1.20.1 and 1.21.1 through the Fabric Rendering API's emissive material (4.6). The wide panel (decision
  14). M2 is done.

### 4.4 Modes

Still, Breathe, Chase (soft-tailed comets), Rainbow (colors flowing along the run), Sparkle (twinkles), Club (pulses
to a beat), Flicker (a candle), Fill and Alternate (two colors). Chase and Gauge count from the strip the controller
touches, both ways when it touches mid-run or a ring, and out along every branch at a junction at once, each strip by
its fewest joints from the controller, so a chase splits at a T (Jan, 6 Dec 2026). Each run's phase is offset by its controller's position, so
parallel runs never form moving stripes.

### 4.5 Flashing limits and calm lights

At 20 ticks a second, for every mode, color and cause (controller, redstone or a computer), but a strip that is its
own redstone indicator (section 5), which follows its signal as a redstone lamp does (decision 18):

- A brightness cycle takes at least 10 ticks (at most two a second); a change to or from a saturated red at most once a
  second; every rise and fall at least 3 ticks, never a one-tick switch; a whole-run change fades over at least 3 ticks.
- Club, Sparkle, Chase and the alarm never drop below 35% of their peak. Club at most 120 beats a minute, changing
  color every two beats. Sparkle: each strip twinkles at most once in 40 ticks, at most one in eight at once, offset by
  position. Rainbow and Breathe take at least 60 ticks a cycle. The alarm pulses smoothly over 30 ticks between 45% and
  100%, in orange-red, which red-weak eyes see better.
- These hold across the whole screen: every run keeps time with one clock, so all Club runs in view pulse together.
- **Calm lights**, a client setting (Auto, On, Off; Auto follows vanilla's "Hide Lightning Flashes"): Breathe at least
  120 ticks, Chase one slow comet, Rainbow a slow drift of the whole run, Sparkle still glints, Club a slow color
  cross-fade, the alarm steady with its sound and picture, panel tiles still. A server setting, "calm world", forces it
  for everyone, so a parent sets it once.
- A unit test samples every mode in every color each tick and between ticks for 1,200 ticks, counts flashes (and red
  flashes) in every 20-tick window by relative luminance, and fails above the limits; the calm forms count none.

### 4.6 How it is drawn

- Strips are meshed once with their effective tint. Faces are fullbright by each node's own means: `forge_data` on
  Forge 1.20.1, `neoforge_data` on NeoForge 1.21.1, the element's `light_emission` from 1.21.2 on every loader, and a
  Fabric Rendering API emissive material on Fabric 1.20.1 and 1.21.1 (Sodium 0.5 on 1.20.1 needs Indium). Not
  `emissiveRendering`, which makes the wall under a dim strip fullbright at night. The bars are unshaded too, as bright
  whichever way they face: `shade: false`, and from 26.3, which ignores that and shades every face, the face whose
  shade they take, `shade_direction_override: up`, shaded least (both written from 1.21.4; the play check `corner`).
- Animated modes mesh the run dimmed (single-color modes at their color's 30%, multi-color ones a neutral dim white) and
  the controller's block entity renderer adds the moving light on top, in vanilla's eyes render type (which Iris and
  Oculus draw glowing). Its quads are built from `StripPath.arms()` and the corner pieces (left out until 16 Dec 2026,
  so at an outward edge the corner kept the panel's set color in a Rainbow or a preview; the play check `outward-edge`),
  clipped so arms meeting at a block's middle or a corner never overlap (additive overlap shows as a bright dot), built
  once per walk, with only colors set each frame. The client walks the run itself on the renderer's own level, which on
  a contraption is Create's virtual world, again whenever the controller's run stamp changes. On the client's own level
  it keeps the strips whose server named this controller as lighting them; in such a copy of the world, whose blocks
  keep their places in the contraption while each strip names its controller by its place in the world, every strip its
  runs reach.
- The renderer draws over the whole run: its render bounds are the run's box, `shouldRenderOffScreen` is true, its
  distance is measured to the run's box, its view distance is the client's render distance (`PanelSight`); Forge 1.20.1
  takes the box from the block entity, NeoForge from the renderer, and Fabric culls global block entities by distance
  alone. It skips quads with nothing to add; culling the run in segments itself waits until a measurement asks for it
  (vanilla's own global renderers, beacons and end gateways, do not).
- Timing goes by a smoothed client clock of Glowline's own (the server corrects the client's game time about once a
  second, and a mode drawn from it would snap back), never the level's time, which on a contraption is the virtual one.
- Each version range's tree writes the vertices (`vertex().endVertex()` on 1.20.1, `addVertex` on 1.21.1, render
  states and the submit collector on 26.x); the quads and colors come from shared code.
- A soft halo: a faint wash of the run's color on the face each strip lies on (both faces at a corner strip's edge),
  in a translucent layer of its own, for most of the look of colored light at almost no cost and on a Mac (decision
  12). It spreads wide and fades out softly (Jan, 6 Dec 2026, from stills; it reached three pixels beside each bar
  before): laid out once for each face a strip lies on, in the four quarters of the face round its middle, each whole at
  the middle and along the bars bounding it and 30% at the block's edge away from them, so a bend's outer corner is lit
  as softly as its inner one and a branch adds no quad over another; then a block further past each edge where the face
  goes on (the block beside showing no whole face to the strip, no wall, holding no strip, whose own halo covers it, and
  the one behind it a whole face, no drop), fading to nothing, and a block and a half past a run's end, but where
  strips of a run reach a block from two sides or more, each only the part of it nearer its own block, so the block
  shows each spot once, as its nearest strip lights it, and no brighter square: inside a bend's corner, between two
  strips across a block from each other, round a block a run turns about or between a T's and a cross's branches (a
  dark wedge showed there, the strips' halves over each other, 7 Dec 2026); and past a corner of the block where the
  face goes on both ways and past it (`Halos.around`, `HalosTest`, the play check `halo-spread`). A
  corner strip's lies beside its bars along its block's edge, spreading the same way across the face and onto the next
  block (`Halos.spread`). Where the face goes on is read as the run is walked, so a block placed or broken beside a run
  shows in its halo within a second. Four to sixteen quads a strip face where four were, all in Luminel's one frame of
  8,192 with Luminel present. The panel's renderer hands over its runs each frame with the pose
  it draws the panel in (`HaloDrawing`), and every panel's halos are written together, as the corners of quads,
  into the quads a light renderer draws over the light it lays on the picture once that light is laid (`OverLight`,
  shared client code any feature's client half hands what it draws to, naming the batch it goes into: the drawing
  Glowline hands Luminel's `drawAfterLights`, the halos into its frame's `quads()`, `OverLight.Batches.onFaces`, which
  Luminel draws ahead of translucent terrain, so water and stained glass in front of a halo show it through, as they
  show the face it lies on), each faded then by how
  strongly that light showed in the frame. Luminel reads each surface's color off the picture as it stands when its
  pass runs, so a halo drawn before it was taken for the floor's own color and lit as well; and Luminel knows how
  strongly it draws a light only once it has chosen the frame's lights, so a halo faded as the panel was drawn lagged a
  frame behind a light coming back past Luminel's cap, which at a low frame rate is most of its fade. Either way, as the
  light faded in and the halo out, the floor at a strip's edge read 104 red with the halo alone, 175 with the light
  alone and up to 194 a tick as they crossed, a flash (the play test `crossfade`, on 1.21.11- and 26.3-neoforge, and
  1.21.1-fabric, where the renderer's halo was often drawn after Luminel's pass already but faded a frame late, 16 Nov
  2026); now it rises smoothly, seen never 3 above the light alone nor 1 under the halo alone (the check fails 6 over
  and 2.5 under the darker end, as a Luminel build caught dimming the edge 2 to 6 for a tick showed, 27 Nov 2026).
  Spread wide (6 Dec 2026), the halo shows brighter than the light at a strip's edge, 116.6 against 112.1, and as one
  hands over to the other the floor there dips 2.5 to 3.0 under the light for a tick, the halo's blend dimming the light
  under it while both are half faded; so the check reads a quarter block past the strip's block, in the halo's spread,
  where the two show about alike and the floor never dipped nor flashed more than 0.8 (Luminel 0.2.0-alpha.1, four
  nodes, 7 Dec 2026).
  Luminel calls that moment every frame its own renderer lays its light, whether or not a light is placed, on the
  client's main thread, and then draws the quads every mod added: blended by their opacity, as the halos are within the
  frame's pass, against the level's depth without writing it, seen from both sides, faded by the game's fog, and at
  most 8,192 a frame, every mod's together, the rest left out.
  Past that cap the panels' halos written last went, in the order the game drew the panels, which changes as the camera
  turns, so they could flicker; now the nearest panel's halos are written first, and none once Luminel's frame has no
  room (`VertexSink.room`), so it is the farthest panels' halos that are left out, the same ones frame after frame.
  What is written over the light goes in the order the features handed it over, the laying ghost's,
  the halos and then the panels' faces, as `GlowlineClient` starts the features, whichever of Luminel's batches each
  goes into, as since 0.1.0-alpha.8 they share its 8,192 quads a frame (alpha.9's `LitQuads.room` counts both), so
  past the cap the faces are left out first, a face left out still drawn beneath, then the halos, all but the last
  quad or two: a box of the ghost's is left out whole where the
  frame has no room for all its faces turned to the camera, at most three, and what comes after it may take the room it
  leaves.
  Each halo's corners are placed from the camera by the pose its panel's renderer drew the panel in, and moved back to
  their places in the world by what takes the level's pose off and by where the frame's camera is, which Luminel takes
  off again. From 1.21.1 the level's pose holds no turn of the view; on 1.20.1, which Luminel draws on since 1.1.0 (17
  Dec 2026), it is the whole view (`Mc.levelPose`), with the game's bobbing in it under a shader pack, so it is the
  frame's own view, as Luminel gives it (`LitFrame.view`), that is taken off, not the camera's turn alone, and only
  there: within the frame's pass the halos are drawn by the pose as it is. The directions the game's light falls from
  turn with the camera on 1.20.1 as well, so what glows is drawn there with the level's up turned alike
  (`LitDrawing.up`, by the normal matrix of the pose each renderer is handed): with a fixed one, a panel's light gray
  swatch read 187,191,200 from above against 205,210,220 as it is colored (the play test `panel-colors`, 1.20.1-forge,
  17 Dec 2026), and a halo beside a red run read 73.4 of red from straight above against 86.6 aslant, where with it
  turned it reads 86.7 and 86 (the play test `halo-steady`, 1.20.1-forge, 17 Dec 2026); the laying ghost is drawn by the
  same code. Up to Luminel 1.2.1, its drawing of the halos over its light on 1.20.1 left a blend behind that had the
  game's vignette drawn opaque, so the picture went black for about a tenth of a second each time a strip was placed,
  as its light faded in; Luminel 1.2.2 ends it, and the play test `placed-steady` reads the whole picture each tick
  after a strip is placed by day with the HUD shown, which every other check hides (18 Dec 2026). Until Luminel
  0.1.0-alpha.6 took quads (17 Nov 2026), Glowline drew the halos at that moment itself, once for each of the game's
  ways: through the game's buffers up to 26.1, staged and drawn by the layer's own pipeline on
  26.2, and in a pass of their own on 26.3. On 26.3 Luminel lays its light only once the whole level is drawn, so there
  the halos are drawn after translucent terrain, against the level's depth, where water and stained glass in front of
  them hide them. Glowline first found that moment itself, on each loader and
  version, in the game's drawing events just after Luminel's own listener (by a lower priority or a later phase), as
  Luminel's guide listed them; since Luminel 0.1.0-alpha.2 names the moment itself (16 Nov 2026), that table is gone
  from Glowline. Glowline hands Luminel its drawing once, as the client starts, and the moment is taken only while
  Luminel says it calls that drawing in the frame drawn (Luminel's `LitDrawing.called`, on the handle
  `drawAfterLights` gave, asked each frame through `OverLight.Renderer.drawsOverLight`, since 0.1.0-alpha.7): while
  its own renderer lays its light, the frame's own answer from its start (not with no backend, under Veil, or where a
  shader pack draws its lights or none are drawn), and never again once Luminel has stopped calling it. Luminel stops
  for good, and logs it, once the drawing throws in its call, as only Glowline's reading of Luminel's frame can (a
  Luminel missing what Glowline calls, say): `OverLight` catches what the features hand over failing as it is written,
  says so once in the log and has Luminel stop calling the drawing (`OverLight.Renderer.stopDrawingOverLight`, the
  handle's `remove`), which would write nothing more, rather than ready a frame for it every frame. Before, Glowline
  asked Luminel's status alone (`LightStatus.afterLights`), which went on saying Luminel drew over its light once it
  had stopped calling a drawing that threw, so a failure in reading Luminel's frame, outside `OverLight`'s catch, hid
  every halo for the rest of the session. Now everything goes back to the frame's pass from then on. The frame a
  failure comes in may show some of it twice or not at all, that once: what was written over the light before the
  failure shows there, and within the frame's pass as well where the pass asks after Luminel's call; where it asks
  before, what was not written shows nowhere. Otherwise, and
  without Luminel, the halos are drawn within the frame's pass
  (`ClientPlatform.worldDrawingInPass`: before translucent terrain, once the block entities are drawn, up to 1.21.11;
  with the frame's collector from 26.1, as the panel's own were), through each tree's `LitDrawing`, which draws the
  laying ghost too, and look as they always did: on 26.3 water and stained glass show them through (the
  play test `underwater`); before 26.3, water hides a halo under it, and always did. With Luminel 0.1.0-alpha.7, a run
  on the floor of a pool three blocks deep, seen from above at midnight, lights the floor round it through the water
  before 26.3, and the water's surface over it too, its halo gone as its light shows: a pixel beside a red run's strip
  read 141.2,72.9,114.0 on 1.21.1-fabric and 142.0,73.0,113.7 on 1.21.11-neoforge, beside a white run's
  132.9,143.3,176.4 and 133.0,142.8,175.0. On 26.3, where Luminel lays its light once the water is drawn, on its
  surface, which that light lies behind, neither the light nor the halo shows from above (36.0,42.0,100.0 beside the red
  run, 36.4,42.6,102.0 beside the white); from under the water the floor beside the red run is lit alike on every
  version (115.8,31.1,61.1 on 26.3-neoforge, 116.5,31.7,62.4 on 1.21.11-neoforge, 126.6,34.3,61.7 on 1.21.1-fabric,
  17 Nov 2026).
- The panel's face is written over a light renderer's light as well, near the camera (`FaceDrawing`). Luminel reads
  each surface's color off the picture and takes a face no brighter than the game's light could make it for a lit
  one: it had no mark of what the game drew at full brightness until 1.0.0-alpha.7 (below). Drawn within the frame's
  pass alone, the face's tiles
  were relit by the light of the runs round them, so beside a red run at midnight the green swatch read
  62,109,82 against 63,205,94 without Luminel, cream 251,132,150 against 251,222,173, light gray 201,115,188
  against 202,207,217, gray and brown purple and dark red, and orange, yellow, cyan, red, magenta and pink lost 11 to
  53 green; only the six with a full green or blue (lime, light blue, blue, purple, violet, white) kept their colors,
  11 of 17 changed (the scratch panel bursts, 1.21.11-neoforge and 26.3-fabric, Luminel d71987d2 and d1b6293b, 1 Dec
  2026; Luminel's still-drift fix steadied them, not their color; on 1.21.1-fabric the light gray, cream and green
  swatches kept theirs, 2 Dec 2026). The renderer still draws the face within the frame's pass, as it always has, and
  hands it over as well, with the frame it draws it in, which places it from the camera; `OverLight.copyOnFaces` writes
  it into `OverLight.Batches.onFaces` while Luminel draws over its light and nowhere else, exactly on the face beneath.
  Luminel draws those quads back to front by their middles, which put the face's layers in any order: written 0.005
  blocks out, over the face's own depth, the glass hid the swatches whose middles lay farther off than its own: seen
  from the panel's south side, the top two rows of the colors page (26.3-fabric and 1.21.11-neoforge, 2 Dec 2026).
  Lying exactly on the face, each layer's copy shows only where that layer is the face's topmost, as Luminel draws a
  quad against the depth the face's renderer wrote, two steps of a 24-bit depth nearer than it lies; with a step more
  for the depth's rounding, that stays under the 0.001 blocks between layers to 16.7 blocks. Faces whose middles lie
  nearer than 15 blocks are written, their far corners at most 1.1 blocks farther, where a face is about 34 pixels tall
  at 1280×720; the nearest first, each whole or not at all, and no more once the faces have taken 4,096 quads, half of
  Luminel's 8,192 a frame, nine faces on the redstone page (424 quads each), or the frame has no room. Handed over after
  the halos, they give up the room first, and a face left out is the face beneath, tinted, never gone nor drawn in part.
  From Luminel 1.0.0-alpha.7 (Jan, 10 Dec 2026) the face is drawn marked full-bright instead wherever Luminel keeps
  that mark (`LightStatus.keepsFullBright`: its own renderer outside a shader pack, unless the player turned it off):
  each opaque corner the renderer draws at full brightness within the frame's pass takes Luminel's alpha
  (`OverLight.markedFullBright`, `LuminelApi.FULL_BRIGHT_ALPHA`, 253), Glowline having said it marks as the client
  starts, and Luminel leaves those pixels as drawn, at any distance and with no quads of its own; the copy above is
  written only where Luminel draws over its light but keeps no mark. The moving light the renderer adds over a run's
  strips is marked the same way (Jan, 10 Dec 2026); before, it was drawn within the frame's pass alone and lay in its
  run's own light, which relit it in its own color.
- A run no panel lights glows all the same (Jan, 19 Nov 2026, overturning decision 12's "a strip no panel lights casts
  none"): laid, a strip glows full in its own color, and its run casts the halo and, with Luminel, the colored light a
  panel's still run in its strips' own colors would (`RunLights.still`), so nothing in it moves and the flashing limits
  hold. A client keeps the strips nothing lights (`strip/LooseStrips`, offered as `StripLights.loose`) as their block
  entities arrive, change color, are taken over by a panel or handed back, and leave, a strip that is its own redstone
  indicator left out, as it follows its signal alone. `controller/client/LooseRuns` walks those within 64 blocks of the
  player into runs again in the first frame after they change, so a run a panel takes over is dark in the light
  renderer before a frame shows it lit by both, and once a second besides, so a strip turned to join one (which tells
  its block entity nothing) and a run the player walks up to come in; block entities tell their changes only as the
  client ticks, so at most once a tick, never each frame. A run with a strip that near is walked whole, its strips far
  off among it, and is known by its first strip in block order, so the player walking along a long run leaves it the
  same run: known by its first strip near the player, a run of 90 strips became another as its far end was left behind,
  its light cast anew over the old, and the floor beside it flashed from 116 red to 151 for three ticks (the play test
  `loose-long`, found by the Luminel session reading the code, 20 Nov 2026). Each hands its light to the sink once a
  tick and as it is walked, owned by the run itself, and its halos join the
  panels' in the frame (`HaloDrawing`), placed from the camera, nearest first among them all; a run broken, taken over
  by a panel or left past 64 blocks has its light taken away. Four red strips with no panel, at midnight on gray
  concrete, drew the floor beside them as past the run's end, 48.7,46.7,48.7; now 102.7,47.0,52.8 beside them and
  41.9,39.9,43.0 past the end, a panel's red run reading 101.9,46.3,52.8, and a blue panel put beside them turns the
  halo blue, broken leaving it red again (the play test `loose-halo`, 26.3-neoforge; held too on 1.20.1-forge, as faint
  as a panel's halo there, 67.8 red beside against 40.8 past, 1.21.1-fabric, 1.21.11-neoforge and 26.1.2-fabric, 19 Nov
  2026). With Luminel 0.1.0-alpha.10 the
  same run on a ceiling lights the floor three blocks below 234.4,75.8,108.4, where in white it lights it 215,229,254,
  and with no light cast 149.8,135.8,114.4 (`loose-luminel`). From 1.21.5, `/setblock` and `/fill` replacing a panel
  skip what a block does as it goes, so its strips stay named as its and glow on unlit by it, casting nothing; broken as
  a player breaks it, the panel hands them back, and they glow and cast as any run nothing lights.
- A run changing hands keeps its halo and light (Jan, 27 Nov 2026). A panel placed beside a run nothing lit is told
  which strips it lights only a moment after it is placed, while `LooseRuns` lets the run go at once; it walked its runs
  once at once, found none, and not again for a second, so the run drew neither halo nor light for 19 to 22 ticks, the
  floor beside it 103.7 red with the halo alone (111 with Luminel's light) falling to 48.7, with Luminel and without
  (the play test `handover`, 1.21.11-neoforge and 1.21.1-fabric). Now strips count each change to what lights them as
  their block entities tell it (`strip/StripOwners`, offered as `StripLights.litByChanges`), and a panel walks its runs
  again the frame the count moves. And with Luminel each light is kept by where it lies (Luminel's `LightKey`, from
  0.1.0-alpha.25), every owner's group sharing keys, so a light an owner lets go (`LuminelSink.gone`: a panel broken or
  leaving the level, a run broken, taken over or left behind) waits under its place, fading out, for what casts over the
  same strips next, which takes it on as it was, laid out from its own corner and either way round: Luminel keeps a
  piece handed over the other way round as it lay, its colors with it. A panel taking over a run casts in the frame the
  run is let go in (`LooseRuns.takersOf`), as Luminel's guide asks a key be dropped and set in the same place: cast at
  its own tick, a frame or more later, it found the light faded that far, the floor beside the run dipping 2.6 to 3.4 of
  red for a tick (1.21.1-fabric and 1.21.11-neoforge, 30 Nov 2026). Until Glowline 0.1.0-alpha.6 a group given up was
  kept a few ticks for a taker to find by index (`GivenUpGroups`, `PieceOrder`): given up and cast anew in the same
  tick, the panel's light fading out over the loose run's fading in, the floor had flashed 22 to 35 redder for a tick or
  two as a panel was broken and its run left loose, and pieces in the new owner's own order slid each light along the
  run for a tick and set it standing in afresh (Luminel's review). And until the new owner's first cast its halo is
  faded by the light let go over its strips, still lit: drawn whole meanwhile, the run a panel took over flashed to 148
  to 150 red for a tick. An owner still there casting none (its run switched dark, Luminel drawing nothing) lets its
  lights go as an owner gone does, each fading out at once and waiting under its place only while it fades; until
  Glowline 0.1.0-alpha.6 only an owner gone gave its group up, as a run switched dark whose group was held kept its
  dimmed light at 33 red for six ticks before it faded on. The game draws each section of the world (16 blocks a side)
  from a picture of its own, built again as its blocks or light change, so a run across a section's border could be
  taken on or let go a frame apart either side of it; `handover-border` plays the same hand-overs on a run with two
  strips each side of a border and reads the floor either side, each step bounded on both. The two sides kept step to
  the tick through every hand-over, with Luminel 1615cf49 and without, on 1.21.11-neoforge and 1.21.1-fabric (29 Nov
  2026); there 1.21.1-fabric with Luminel flashed to 158 red from 108 on both sides alike as the panel was switched
  dark, `handover` too: Luminel's textures of the game's light leading the picture by a frame. Luminel 0.1.0-alpha.23
  (8da0b636) takes each change of the game's light as the section showing it is drawn anew, or a frame later where it
  sees none drawn, as under Sodium, and the flash is gone: with these lights, in every play of both checks on both
  nodes, quiet, under eleven busy threads and with Sodium, the floor's first frame dark is drawn darker than lit, either
  side of the border alike, and every other step held as before (29 Nov 2026).
- The laying ghost glows of itself too, and is handed to `OverLight` the same way: written over
  Luminel's light while it draws over it, else drawn after the level's translucent blocks as before. On 26.3 Luminel
  lays its light only once the whole level is drawn, so drawn after translucent blocks it was in the picture as it
  was laid and was lit as the floor beneath: a warm white ghost two blocks from a red run read 186.1,94.1,124.1 where
  it read 206.4,182.7,143.5 with the run dark; over the
  light, 201.6,178.7,140.8 and 201.2,178.9,140.8 (26.3-neoforge with Luminel 0.1.0-alpha.6, the play
  test `ghost-color`, 17 Nov 2026). Before 26.3 Luminel lays its light before translucent terrain, and up to
  0.1.0-alpha.6 that was all it lit, so drawn after translucent blocks the ghost was never lit there.
  Since 0.1.0-alpha.7 it lights the translucent surfaces that write depth as well (water, stained glass, ice), in a
  second pass after translucent terrain, so drawn after those blocks a ghost held over one would lie in the picture that
  pass lights, as on 26.3. Written over the light it is not lit. Written into the quads Luminel draws ahead of
  translucent terrain, writing no depth, a ghost over stained glass, ice or water showed behind it, tinted
  by it, where drawn after translucent blocks it showed in front: a warm white ghost held on light blue stained glass at
  midnight read 91.3,91.3,111.2 on 1.21.11-neoforge, against 209.4,186.9,145.9 held on black concrete, and
  211.6,190.3,155.9 on 26.3-neoforge, where those quads went in after translucent terrain until Luminel 0.1.0-alpha.8
  (Luminel 0.1.0-alpha.7, 17 Nov 2026); with alpha.8, which draws them ahead of it there too, seen as the play test
  `ghost-glass` sees it, 139.4,131.7,131.5 on 1.21.11-neoforge and 139.4,131.8,133.3 on 26.3-neoforge. So since alpha.8
  the ghost goes into Luminel's overlay (`LitFrame.overlayQuads`, `OverLight.Batches.overlay`), drawn once translucent
  blocks are, against their depth, as it is drawn without Luminel: in front of the stained glass and water behind it in
  its own color, the ghost on the glass reading 213.8,192.1,155.6 on 1.21.11-neoforge,
  213.8,192.1,155.8 on 26.3-neoforge and 214.2,192.7,154.7 on 1.21.1-fabric (210.3,186.9,146.8 on the concrete there),
  and hidden behind glass nearer than it, as behind any block. Where Luminel lays its light only once translucent
  blocks are drawn, on 26.3 should Luminel's mixin there not apply, and over a shader pack's finished picture, it draws
  both its `quads()` and its overlay after those blocks too, so there the ghost still shows in front of
  the stained glass and water behind it, while the halos, hidden behind the water and glass in front of them, stop
  showing through water (`OverLight.Batches`; by Luminel's word, in its guide, where its `LitFrame.overlayQuads` javadoc
  up to 0.1.0-alpha.8 has the overlay go ahead of translucent blocks there; not seen in play). The play test
  `ghost-glass` holds only while Luminel says it draws over its light and no drawing there has failed, as drawn within
  the frame's pass instead the ghost looks the same. With Fabulous graphics on 1.21.11-neoforge, where Luminel draws the overlay once the level is drawn, against
  the depth of its translucent blocks, the ghost on the glass read 213.8,192.0,155.3; seen through a wall of light blue
  stained glass panes nearer the camera it did not show, the floor there reading 10.5,16.0,38.5 as with nothing held,
  where from a camera beside the panes it read 162.1,144.7,114.3; and a red run's halo past Luminel's cap still showed
  through the water a block deep over it, 19.3 redder (red over green) than a white run's beside it (59.5,63.0,107.0
  against 57.1,79.9,129.0; 19.1 with Fancy graphics, 17 Nov 2026), as the halos stay in `quads()`. On 1.21.1-fabric,
  where Luminel draws its overlay under Fabulous graphics into a framebuffer of its own over the translucent target the
  game keeps, they look alike (Luminel 0.1.0-alpha.8, 17 Nov 2026): the ghost on the glass read 214.3,192.8,154.7,
  against 210.3,186.9,146.8 on the concrete; through the panes it did not show, the floor reading 11.5,16.0,35.3 as with
  nothing held, where from beside them it read 162.7,144.7,114.4; and the red run's halo past the cap showed through the
  water 19.0 redder than the white run's (58.3,62.0,106.0 against 55.9,78.6,125.1). Luminel draws both sides of a quad
  alike, so a translucent box written whole would show its far faces through its near ones as strongly as them, where
  the game, from 1.21.11, dims a face turned away to the ambient share of an entity's light (before 1.21.11 it draws it
  whole); so a box is written over the light by its faces turned to the camera only (`Boxes.drawFacingCamera`), which
  looks as the ghost does without Luminel bar the faint far edges, the nearest box first, each whole while Luminel's
  frame has room for all its faces, else none: a box checked only for room for one more quad wrote up to three, Luminel
  dropping those past its cap, so a box could show with a face missing. What of the ghost lies in water goes as the
  halos do (`OverLight.onFaces`): drawn after translucent blocks, or into Luminel's overlay, it lay behind the water's
  surface, hidden as behind any block, the floor of a pool a block deep where a red strip would lie reading
  62.8,83.5,135.9 holding one and 63.5,85.0,139.1 holding nothing on 1.21.1-fabric with Luminel, and 64.5,86.1,150.5
  against 64.0,85.0,146.0 on 1.21.11-neoforge without; ahead of them, the water over it shows it through,
  90.5,64.4,118.0 against 61.5,81.0,130.5 with Luminel, 88.5,60.6,118.8 against 63.8,84.4,146.9 on 1.21.11-neoforge
  and 92.1,60.9,113.4 against 63.5,85.0,139.1 on 1.21.1-fabric without (Luminel 0.1.0-alpha.17's release candidate,
  the play test `ghost-underwater`, 23 Nov 2026). Before 26.3 water hides a halo drawn within the frame's pass, yet the
  ghost, drawn more strongly than a halo, shows through it there all the same.
- Real colored light (light spreading in color) comes through one sink on the client, `GlowLights` (decisions 12 and
  15): each client tick of a panel, whether or not it is drawn, the sink is handed the light its runs give, and each
  frame the panel is drawn, the halo is drawn round each piece of it as strongly as the sink did not show its
  light, so the halo fades out as the light fades in, and back. That light is the straight pieces of the runs, worked
  out once a walk (`RunStretches`: each straight stretch of bars on one face, or in one corner for corner strips, cut
  into pieces of at most four strips where the runs are lit strip by strip, no more than 32 a panel), each in its
  light at that tick running from its light at one end to its light at the other: its end bar's at a stretch's end,
  and at a join the two bars' either side of it together, so pieces meet in one light and a rainbow or two colors
  side by side light the wall beside them without steps where the pieces meet (Luminel's `SegmentLight.colors`, from
  0.1.0-alpha.12; pieces joined past 32 keep their bars' average at either end); facing out of its face, or out of
  its corner, half out of each face there.
  A piece of corner strips is cast from a quarter block out of their corner that way (`RunStretches.OUT_OF_CORNER`),
  still within their blocks (decision 17). Cast from the middle of their bars, a sixteenth of a block out of each face,
  its light lit the wall and the ceiling beside a cove brightest against the bars and reached the rest at a grazing
  angle, coloring it weakly: by day, with Luminel, the stone a block under a red cove and a block out from it read 78
  and 81 redder (red over green), saturated (chroma over the brightest channel) 0.49 and 0.58; cast a quarter block out,
  115 to 120 and 122 to 124 redder, saturated 0.53 to 0.58 and 0.62 to 0.65 by the hour (the play test `corner`,
  26.3-fabric and 1.21.11-neoforge, Luminel 0.1.0-alpha.4, 16 Nov 2026), and a cyan cove's alike. In a dark white room,
  where nothing else lights the walls and every spot lit takes the light's own hue, its brightest band moves from
  against the bars to half a block out, and it lights farther: red on the wall a fifth, a half and a whole block under
  the ceiling 246, 182 and 149 before, 154, 237 and 166 after; on the ceiling as far out, 222, 181 and 110, then 145,
  231 and 162. From 3/16 to 5/16 of a block out the wall and the ceiling read alike, their mean saturation over the
  first block and a half by day within 0.01; nearer, less of them gains, and from 3/8 a dark line opens along the
  corner.
  Glowline's own sink casts none; Luminel's, an optional integration (section 8), casts Luminel's segment lights.
  Glowline draws no light of its own: Luminel, a library mod of its own, is that renderer, as one in Glowline would cost
  weeks per version. With Luminel, a dim room lit by a run at a low glow keeps its textures under the run's light: at
  the Moody brightness, the black concrete a block beside a red run giving off light of level 5 reads 5 of red against
  the white's 58 with Luminel 0.1.0-alpha.5, where alpha.4 drew it 50, a flat red fog (the play test `haze`, 16 Nov
  2026).
- What glows of itself and is drawn within the frame, where no light renderer draws it over its light, is drawn a hair
  nearer the camera than it lies (`DrawnNearer`): each corner moved toward the camera along its own line of sight, so it
  stays where it was on the screen, by two steps of a 24-bit depth at its distance, up to a 32nd of a block, reached at
  about 115 blocks; the numbers Luminel pulls the quads it draws for Glowline by, so a glow looks alike with Luminel and
  without it. A halo lies 0.002 blocks off its face, which the depth tells apart only near by: it steps every
  2^-24 d² / 0.05 blocks at a distance d, 0.012 at 100 blocks. Seen from 100 blocks off and 60 degrees above the floor
  (where Luminel's sweep found that lift fight its face worst; straight down, the face and the halo meet at one depth
  across the screen and tie alike everywhere), a red run's halo showed at 65 of 80 pixels read along it on
  1.21.11-neoforge and 54 of 80 on 26.3-neoforge, the rest the bare floor in stripes, and at 80 of 80 on both drawn
  nearer (the play test `far-halo`, 22 Nov 2026). Past the 32nd's distance four steps no longer fit in a 16th, so a
  glow under a carpet seen square-on there may show through it, the price of a glow that never stripes.

## 5. Redstone (milestone M3)

Built (14 Nov 2026): the redstone page and its eight settings with their pictures, the four scenes (touching a scene's
tile saves the panel's color, glow and mode as it), the redstone-wire overlay and locked click on driven tiles, the
comparator (the gauge's signal, else the brightness), the cost rules (the signal heard each tick, clients told at most
four times a second, the light following at once after a quiet spell and then at most every two seconds, 64 strips a
tick); the play test `redstone`
pulls a lever. Per-strip indicators, which a controller colors but leaves the glow of, with the play test
`indicator`. The alarm (M4), a tile beside the scenes, with the play test `alarm`. The play test `clock` (15 Nov
2026), on a run of 256 strips.

The controller's redstone page, each setting a picture:

- **Off** (redstone dust struck through): redstone does nothing.
- **Switch** (a lever and a lamp): powered, the run lights; a second picture inverts it. **Toggle** (a copper bulb):
  each pulse flips it, so buttons at both ends of a hall work.
- **Dimmer** (a torch beside a growing sun): signal 0 to 15 sets the visible brightness in 16 steps. Its strips are
  painted no dimmer while lit than the panel's low glow looks, nor at no signal than a dark strip, so a weak signal
  still looks lit; the light round them and cast follows the signal all the way down (Jan, 23 Nov 2026).
- **Scenes** (four numbered bars): four saved scenes of color, mode and brightness, picked by signal bands 1 to 4, 5 to
  8, 9 to 12 and 13 to 15, so a traffic-light indicator takes one controller.
- **Gauge** (a bar filling up): the signal lights that share of the run from the controller out, the unlit share dim
  rather than dark; optionally green to amber to red as it fills.
- **Pulse** (a dot running along a line): each rising edge sends one bright pulse along the run, for doorbells, note
  blocks and observers beside item pipes.

While redstone drives brightness or the scene, those tiles show a redstone-wire overlay and give a locked click when
pressed. A comparator reading the controller gives 15 while its alarm sees a monster, the lit share in Gauge, else its
brightness.

Per strip: redstone dust used on a strip makes that one strip light only while the block it lies on is powered, as
bright as the signal, a strip that is its own indicator. It reads only its own support and passes nothing along.

Cost rules: what redstone changes is the tint and the overlay, clients told at most four times a second, the latest
winning, and each client fading what it draws from one look to the next over four ticks, a fade beginning at most every
half second, so with a moving mode's own rise and fall a run still flashes at most twice a second (4.5; `LookFade`, the
flash-budget test playing a switch on a clock, a dimmer's jumps, power lost and back and the alarm through it, and the
play test `fades`); Gauge is drawn by the overlay alone. The brightness state, which sets the light the strips give
off, follows at once after a quiet spell and then at most once every two seconds, the latest asked winning, applied at
most 64 strips a tick, so a lever answers at once and a fast clock on a long run never relights the area each tick; a
client draws the overlay over the strips until then, so their meshes' change is never seen. A play test, `clock`, runs
an observer clock on a 256-strip run: no strip relit more often than every two seconds, the panel telling clients at
most four times a second, and the tick time measured.

## 6. Survival and play (milestone M4)

- **Crafting** (built 14 Nov 2026, ahead of M3; the play test `crafting` crafts each). LED strip ×12, shaped: three
  glass panes over a copper ingot, redstone dust and a glow source (`#glowline:glow_sources`: glow lichen, glow ink
  sac, glowstone dust), so it needs no Nether trip and does not clash with Ledz's recipe. Dyed strips: eight round a
  dye. Controller: redstone, comparator, glass pane, copper ingot. Shown in JEI, REI and EMI through vanilla recipe
  types.
- **Alarm** (a zombie head with a bell): the run turns orange-red and pulses while an enemy mob is within 6 blocks of
  the run sideways and 3 up or down, checked once a second on a scheduled tick; a bell rings from the controller when it
  starts and at most every 5 seconds after, heard about 16 blocks off; the lamp shows a monster's face.
- Strips show levels through Gauge, and redstone through per-strip indicators (section 5).

- **The light reel**, which laid a strip behind the player as they walked and picked the strips up again as they walked
  back, every eighth carrying a chevron that pointed back along the trail (built 15 Nov 2026), was removed with its
  chevrons (Jan, 11 Dec 2026: "It doesn't help with anything"). A reel already made is gone from inventories and chests
  as a world loads, as the game drops an item it no longer knows; a strip saved with a chevron keeps the key
  (`chevron`) until it is next saved, read by nothing.

## 7. Children, discovery and feedback

Every cue is a picture, a color or a sound; words only add to them, for those who read: a panel's tile the crosshair
rests on is named over the hotbar with what touching it does (`PanelCaptions`, each control's `caption`), and Jade's
tooltip names a panel's mode and redstone setting. A child learns by doing: the ghost shows where a strip goes, joints
snap, a refused strip thunks, the controller's wave shows what it drives, and a dark run's lamp says why. Color pairs that red-green color-blind players confuse are never used for
Club's partner colors or the gauge's ends.

## 8. Other mods

Every integration is optional: compiled against an API jar where one exists (`modCompileOnly` on 1.20.1 Forge and the
obfuscated Fabric nodes, `compileOnly` elsewhere), excluded from a node whose `deps.<mod>` is blank, reached through one
`Compat` table that names classes as strings and enters one only when `Platform.isModLoaded` and its version is in
range, each init wrapped in `catch (LinkageError e)`. Client-only parts are never reachable from server code. Declared
optional in the metadata (`type="optional"`, `mandatory=false`, `suggests`), never with a hard version range, but for
Luminel's, whose API may break from one major to the next (decision 15).

| Integration | What | Where it exists | Milestone |
|---|---|---|---|
| Tags (no code) | `#create:wrench_pickup`, for strips and panels (`#create:safe_nbt`, so the schematicannon keeps colors and settings, and `#create:brittle`, so contraptions set strips down after their blocks, came in M1); convention dye tags, so modded dyes work (`forge:dyes/*` and `c:*_dyes` beside vanilla's dye on 1.20.1, whose one recipe both loaders read; `c:dyes/*` beside it on 1.21.1; `c:dyes/*` alone from 1.21.2, whose lists name only items) | all nodes | M5, done |
| Jade | Looking at a strip or a panel: how many strips its run has, beside a strip; the color as a swatch and the mode's name, beside the panel; the redstone setting, beside redstone dust; the alarm, beside a bell (decision 10) | every node | M5, done |
| Sodium, Embeddium, Iris, Oculus | Tested, not compiled against: every Fabric node with Sodium and Iris, NeoForge with Sodium (Embeddium and Oculus on 1.20.1 Forge), with Complementary, BSL and one more pack | all | from M1; checked 14 Nov 2026 (docs/checks.md) |
| CC:Tweaked | One `GenericPeripheral` from common code: color, mode, brightness, scenes, and a bulk `setPixels` for the run; a program's changes show at most once a second and keep the flash limits (decision 11) | every node but 26.4's, which CC:Tweaked has no build for yet (alpha and beta builds on some) | M6, done |
| Create | Display Link target: Create's progress-bar sources send a bar of `█` and `▒` as long as the run, which lights that share; most gauges need no code at all (Threshold Switch, the analog Redstone Link, the Smart Observer feed Dimmer and Gauge) | 1.20.1 Forge and Fabric, 1.21.1 NeoForge; nothing official on 26.x | M6, done |
| Create contraptions | Strips carried keep their color, and a panel carried with its runs keeps them moving in its mode (15 Nov 2026, the play test `aboard`): Create draws a carried block entity's renderer in a copy of the world where blocks keep their places in the contraption, while each strip names its controller by its place in the world, so there the panel's renderer lights every strip its runs reach | as Create | done |
| Energy | A server switch, `power` in config/glowline.json, off by default (Jan's call, 15 Nov 2026): turned on (`true`), panels take energy where an energy mod is installed to give it, found once as the game starts and logged with why, and stay free where none is: on NeoForge and Forge one of `powerMods` (Mekanism Generators, not Mekanism alone, which makes none, Thermal Expansion, Powah, Immersive Engineering, Create Crafts & Additions, Industrial Foregoing, Ender IO, Extreme Reactors, RFTools Power, Solar Flux, Actually Additions, by the ids their jars declare, checked 15 Nov 2026), as Forge Energy itself is always there; on Fabric Team Reborn Energy, its energy API. A panel taking energy keeps a store of a minute of a full 256-strip run (saved as `energy`; none saved means empty) and pays once a second `powerPerStrip` (default 4, so a full run costs 1,024 a second, about 51 a tick, under one early generator's output) for each strip it lights while its run's glow is not dark. Unable to pay, it is unpowered: its runs go dark as the dark sun makes them, their light following as redstone's does (at most every two seconds), its lamp blinks slow red and a touch gets the low note; it lights again only with two seconds' cost in store, and while its run is dark, its lever off or its sun dark, it counts as powered only while it holds that much, paying nothing, so neither a trickle nor a lever ever has its run light for a moment only to go dark. The store is filled through Forge Energy (`ForgeCapabilities.ENERGY` attached on Forge 1.20.1, `Capabilities.EnergyStorage.BLOCK` on NeoForge 1.21.1, the transfer API's `Capabilities.Energy.BLOCK` from NeoForge 1.21.11) or Team Reborn Energy's `EnergyStorage.SIDED` on Fabric, offered through `Platform` and answering nothing where power is off. Redstone is never power; with power off nothing about a panel changes. The play test `power` sees it in game with an energy mod brought (`--mods`): Create Crafts & Additions' creative energy block on 1.21.1 NeoForge and Tech Reborn's creative solar panel on 1.21.1 Fabric light a panel that stood dark, its lamp blinking red | all, by loader | done (asked for, 15 Nov 2026; decision 16) |
| Luminel | Real colored light cast by a panel's runs and by runs no panel lights, in place of their halo, while Luminel draws (section 4.6, decision 15); compiled against `dev.luminel:luminel-api` from Maven Central | every node (Luminel draws on each; on 1.20.1 from its 1.2.2, on NeoForge 47.1 too; on 26.1 through 26.1.2 from 1.2.5; on 26.4 from its 1.2.0) | done |
| Mod Menu | Its Config button for Glowline opens the player's own settings (`GlowlineSettingsScreen`, the light reach's slider), as NeoForge's and Forge's mod list do with no other mod (Jan, 23 Nov 2026); found by Mod Menu through Glowline's `modmenu` entry point (`compat/modmenu/client/ModMenuPlugin`), compiled against it, never run in development | every Fabric node | M6 |
| Sable | One play test: a run aboard a ship, moved off, its chase drawn in place | 1.21.1 NeoForge | M6, done |

Each integration starts on 1.21.1 NeoForge, the one node with Create, CC:Tweaked, Jade, Iris, Veil and Blockpilot
together. Create Fly (an unofficial 26.x Fabric fork) is not targeted until official Create reaches 26.x.

## 9. Testing

- **Unit tests** (no game): `StripPath`'s frozen table, joints and turning, run walking and ownership, mode timing and
  the flash budget, redstone mapping; the rename rules (Blockpilot's `RenameRulesTest`: each is read, has a use,
  renames only for versions newer than the checked-in node, and puts its new text in none of the code that switching
  the active node would rename back); and the layers (`BoundariesTest`: a feature's rules import no level, loader or
  version tree, nothing outside `platform/` imports a loader, and nothing outside a `client/` folder a client class,
  each crossing named by its file and import). Run on every node, as part of `./gradlew build`: a second each.
- **One source of scenarios**: `src/test/resources/scenarios/*.json`, each step setting a block or laying a strip (the
  block clicked, its face, the hit point, the player's yaw and pitch, so nothing is left to aiming), each expectation a
  position and a path by its ends (`down:north down:south`). JUnit, the GameTest adapter and the play tests'
  `scenarios` check read the same files. The play test puts the player where their eye looks as the step says onto the
  point clicked and clicks for real, so a step's look must be one a player standing clear within reach can have.
- **GameTests on every node**, headless, before every push: joining, drops, losing support, run walking and
  ownership, every redstone setting, the comparator, the alarm, power (each test requiring it or not itself, the
  development runs taking none) and the energy capability on NeoForge and Forge, recipes, and each integration on the
  node whose development runs carry its mod (1.21.1 NeoForge; elsewhere the production boots load it, below). They also
  prove no client class loads on a server. Annotation-style glue for 1.20.1 and 1.21.1, data-driven for 26.x, in a
  `gametest` source set that never reaches the jar.
- **Production jars**: every built jar boots a dedicated server (a client, through `mc-runtime-test` under xvfb, is
  still to come) bare and with every integration its node has; the 1.20.1 Forge jar also on NeoForge 47.1.106.
  Remapping, refmap and access-transformer faults only show here.
- **Blockpilot**, Jan's choice for testing in game, on every node (1.20.1 since Blockpilot 1.2.0, 13 Nov 2026,
  where `tick freeze` runs on Blockpilot's own port of 1.20.3's tick manager; 1.21.11 since 1.3.0, 14 Nov 2026; 26.4
  and 26.4.1 since 1.10.0, 18 Dec 2026):
  `tools/playtest.mjs --node <n> | --nodes all [--smoke] [checks...]` starts each dev client, runs the smoke checks (the
  game starts with Glowline loaded, a world is joined, strips are laid and read back) and the
  play tests of what only a client shows: laying by where the player looks, the ghost, the panel's tiles and sounds, the
  renderer by `tick freeze` and `pixels @pos` per mode, no packets and no section rebuilds while a mode runs (`perf`,
  below). A check that needs another mod plays only on the nodes whose client runs with it, or that `--mods` brings
  it to (from Modrinth, or a jar built locally, as Luminel's for `luminel`), and the summary names each check skipped
  and why. Strips are read with `block`, so no extra Blockpilot command is needed.
- **The release checklist**, `docs/release.md`, with `docs/checks.md` for what no
  play test reaches: a Create contraption on 1.20.1 (Create runs in development on 1.21.1 NeoForge only), shader
  packs, screenshots attached to each release.
- **A check fails without its fix**: before committing, run the new check with the fix stashed on the node where the
  fault was seen; the commit body says `Seen failing on <node> without the fix`. A ported feature with no earlier fault
  is shown to fail with the rule it guards deliberately broken in one uncommitted line.
- **Budgets**: a 256-strip Rainbow run adds under 1 ms to the 99th-percentile tick time, which the play test `perf`
  measures against the same view before the run is laid, seeing too that the server sends no change to its strips or
  its panel and the client remeshes no more sections than before.

## 10. CI and releases

- Run by hand (`gh workflow run build.yml`), not on every push or pull request. On GitHub's Ubuntu runners: a generator
  check; one build job with JDK 17, 21 and 25 (`-Porg.gradle.java.installations.fromEnv=...`) building every node with
  unit tests, the jar audit (only its own loader's classes, metadata pins its game version), and every node's GameTest
  server; the production-boot matrix, with the lint and the tools' own tests beside the generator check. A run on
  `main` writes the Gradle cache. The pre-push hook gates every push (`tools/gate.mjs`): the generator check, the lint
  and the tools' tests, `./gradlew build` and the jar audit, and the production boots where a change touches what they
  start.
- Nightly, not blocking at first, and not set up yet: headless clients and the Blockpilot smoke on its nodes
  under xvfb (26.x under xvfb is an M0 spike).
- Release on a tag, by the flow Blockpilot and Luminel release by (Jan, 16 Dec 2026): checks the tag equals
  `mod_version`, that `CHANGELOG.md` has that version's section, which is the notes, and that a release's save fixtures
  are frozen; builds every node with all tests and audits the jars; uploads one row per jar (`fail-fast: false`)
  to CurseForge (environment both; the 1.20.1 Forge row tagged `forge,neoforge`; Fabric rows require Fabric API;
  integrations as optional dependencies on their rows, but Luminel as a required one on every row it has a build for,
  decision 15), but none of an alpha; creates the GitHub release last. The CurseForge token and project
  id are in GitHub's `release` environment. Every `uses:` is pinned to a full commit SHA.
- Modrinth comes later: mod-publish-actions uploads only to CurseForge on its `main` branch, and Jan chose CurseForge
  only for now (13 Nov 2026). When Modrinth is added, its version numbers are the jars' names.
- Versions: one `mod_version` for every node; 0.N.0 per milestone, 1.0.0 at M4, `-alpha.N` per build handed out; jars
  `glowline-<version>+<minecraft>-<loader>.jar`.
- Saves: block and item ids frozen from the first upload; enums saved by name with a fallback; block entity keys
  stable; the path table frozen. Each release records a structure per node (every path, color, mode and controller
  setting); a GameTest (`SaveFixtures`) loads it on the same node and on every newer Minecraft version's, through
  vanilla's data upgrade. Every GameTest run records its node's; `node tools/fixtures.mjs` freezes a version's into
  `glowline/src/test/resources/fixtures/<version>/<node>/`, the first at 0.1.0-alpha.0 (14 Nov 2026). Downgrading a
  world is not supported.
- Network: no custom packets (section 2.3); a protocol version would come with the first one.
- License: Apache-2.0 OR MIT.

## 11. Docs and conventions

`README.md` is short and for players. `docs/` holds building notes, the release checklist and this plan. The
conventions a machine can check are checked: by the build, by `tools/lint.mjs`, and by the git hooks in `.githooks/`
(each commit linted as it is staged and its message held to atomic Conventional Commits, each push gated by
`tools/gate.mjs`), which any build turns on. Each commit is reviewed with the review-changes skill too.

Glowline is written in American English, in what players read and in its code, comments and docs alike (Jan, 8 Dec 2026;
British until then), and the lint holds it to that (`spelling`). British spellings stay only in names that are not
Glowline's to change: Minecraft's and Create's own (`BlockBehaviour`, `updateNeighbourForOutputSignal`, Create's
`create.api.behaviour` package), the key a strip's and a panel's color is saved under (`colour`, which saved worlds
hold, and the save fixtures that record it), and the British names the ComputerCraft functions answer to as well
(`getColour`, `setColour`, `getColours`), which players' scripts may call.

## 12. Milestones

| Milestone | Contents | Done when |
|---|---|---|
| M0 Scaffold | Twelve nodes building an empty mod; platform layer; generator by data format; CI tiers; GameTest skeleton (`glowline:loads`) per node; production boots incl. NeoForge 47.1.106; release workflow tried as a GitHub prerelease only | all of that green; Blockpilot smoke on ten nodes |
| M1 Strip | Strip, joining, snap and glints, sneak and shears, waterlogging, 17 colors, drops, frozen path table, scenarios | scenarios green as JUnit and GameTests on twelve nodes and play tests on ten (all twelve since Blockpilot 1.3.0); first save fixture |
| M2 Color and controller | Runs and ownership, tint, the LED panel ported from Skyliners with its tiles and sounds, light levels, modes, flash limits and calm lights, renderer, the laying ghost, the halo (worked out by the panel's renderer where no real light is cast and drawn over any that is, decision 12), emissive faces | flash budget test; pixel, perf and no-rebuild checks; Sodium and Iris checked; 1.20.1 checklist |
| M3 Redstone | The settings of section 5, comparator output, per-strip indicators, cost rules | GameTests per setting on twelve nodes; clock-on-a-long-run perf test |
| M4 Survival | Recipes, alarm; **1.0.0**, the first public release | GameTests; play tests of the panel's tiles and sounds |
| M5 Light interop | Tags, Jade, shader-pack checks | Jade and Iris checklists with screenshots |
| M6 Mod interop | CC:Tweaked, Create Display Link, Sable play test | GameTests with each mod present |
| M7 Forge after 1.20.1 | ForgeGradle 7 nodes, no integrations there | when players ask |
| Later | Colored light on contraptions and ships (animation aboard Create and power came early, sections 6 and 8, decision 16) | each its own milestone |

Every milestone: docs updated, version bumped, save fixture recorded, released on CurseForge from 1.0.0. M0 stands but
for its nightly tier, not set up yet; its trial prerelease was made and, at Jan's word, deleted again.

## 13. Decisions

Jan's answers (13 Nov 2026):

1. Forge after 1.20.1 waits until players ask (M7).
2. 1.21.11 joins, on Fabric and NeoForge: twelve nodes.
3. The Blockpilot session adds 1.20.1 to Blockpilot, Fabric first and then Forge.
4. Releases go to CurseForge only for now; Modrinth later.
5. Real colored light plugs in later through `GlowLightSink` (section 4.6); Glowline starts without it.

Jan's answers (14 Nov 2026): strips have no collision, as rails have none; the strip looks like Skyliners' LED strip.

A panel of three agents (architecture, players, risk), asked during the night of 14 Nov 2026 while Jan slept, for him
to confirm or overturn:

6. Cut ends live in the block state, one plain/round/cut property per end in place of the two corner booleans: drawn
   by the block's own model wherever block models are drawn, turned with structures and contraptions, which never turn
   block entity data; 2,592 states with waterlogging.
7. Color lives in the block entity, as section 4.2 has it: as a state it would be 19,584 states (about 210 MB of state
   tables on 1.20.1 and 1.21.1 without FerriteCore). Its dye is saved by name with a fallback through one shared
   reader; the update tag, middle click, the colored drop and `#create:safe_nbt` come with it in M1.
8. The drawn ghost moves from M1 to M2, built on the renderer's quads: the world-render hooks it needs change on nearly
   every node, and M2 builds them anyway. M1 shows the snap and glints instead.

Jan's answers (14 Nov 2026, morning): the controller picks colors and the light level; the 17 colored items stay
beside it; the ghost stays in M2; no release until everything on the list is done. Then he asked for every milestone
to be built without stopping for him, decisions going to a panel of agents.

A panel of three agents (architecture, players, risk), 14 Nov 2026, for Jan to confirm or overturn:

9. The light a strip gives off is a block-state property, `glow` (dark, low, mid, full: light 0, 5, 9, 12), which the
   controller writes, capped by the server's brightest; not read from the block entity, which the light engine reads
   off the main thread, which Fabric's lighting mods ignore and which a chunk lit before its block entities would miss.
   Two panelists chose four steps, so a dim strip really dims a room; one chose on and off only, for memory. Measured
   on 1.21.1 NeoForge, the glow costs 78 MB of state tables without FerriteCore. Measuring it showed the strip's
   multipart blockstate cost about 385 MB, every state baking its own copy of 1,080 conditioned parts, so the strip is
   now drawn from one model per path and pair of end kinds; with the glow it costs about 300 MB less than before.
   The strip's state is now full: anything more it keeps goes in its block entity.

Decided alone, unattended, 14 Nov 2026, for Jan to confirm or overturn:

10. Jade's lines are worked out on the client from the blocks it already has, not sent by Jade's server data, which
    would need Jade on the server too and differs between Jade's versions. The run is walked from the block looked at,
    at most once a second, and the panel lighting it is one beside any of its strips: where two panels touch one run,
    the tooltip may name the one that does not light it. Each line has a picture beside it, an item's, as Jade draws
    them on every version, so the mode's own picture from the panel's face gives way to the panel's item beside a
    swatch of the color and the mode's name.

A panel of three agents (players, architecture, risk), 14 Nov 2026, for Jan to confirm or overturn:

11. CC:Tweaked: one peripheral, type `led_panel`, a thin adapter over what the controller offers any cause (a touch,
    a dye, a computer). Anything a touch on the face can do, a method can do, with names as strings (or CC's own
    `colors` numbers, which are the dyes), scenes counted 1 to 4, and an error naming the valid names for a wrong
    one; a setter for what redstone drives now returns false, as the face's locked click. A computer's changes are
    paced per panel, the latest winning, and come at most once a second, so no program can flash a run, nor change
    its color from red faster than plan 4.5 allows; getters say what was last asked. They play no chime and send no
    wave. `setPixels` is in, as the run's own colors: a palette color for each strip by its joints from the panel,
    saved with the panel, which the modes move as they do a hand-dyed run; a touch on a swatch clears them, the
    player at the panel always winning. Left for later: events sent to computers, and a picture on the lamp while a
    computer drives it. The panel also found that scenes could switch the run's color four times a second (now once
    a second) and that a dye changed the color of a panel in scenes (now refused).

Decided alone, unattended, 14 Nov 2026, for Jan to confirm or overturn:

12. The halo is drawn by the panel's renderer, over the runs it lights, beside each bar in a translucent layer of its
    own, and not baked into the strip's model nor drawn by a renderer of the strip's: either of those would move every
    strip into the translucent layer, with its sorting and its own look under each shader pack, on twelve nodes, or
    draw every strip each frame. So a strip no panel lights casts none: the halo comes with a panel, as the modes do.
    `GlowLights` waits for real colored light, its first sink, rather than being built now for the halo alone. Since
    16 Nov 2026 the renderer works the halo out and hands it over, and it is drawn once the frame's real light is, at
    the moment the light renderer names (section 4.6), not with the panel, which put it in the picture that light is
    laid over. Overturned by Jan on 19 Nov 2026: a run no panel lights casts its halo and light too, drawn by the
    controller's client half for the strips nothing lights (`LooseRuns`, section 4.6), the strip's model untouched.
13. Linking and copying share one gesture: sneak-using a placed panel with a panel's item takes that panel's
    settings (its setting, its runs' own colors and its scenes) onto the item, which glints, and has the item
    remember the panel. Placed, the item makes a panel with those settings; sneak-used on a strip, it links that
    strip's run to the panel it remembers, or hands it back if linked, within 32 blocks and up to 8 runs, a refusal
    thunking with a puff of smoke. Settings are not pasted onto a panel already placed: placing is the copy. A linked
    run is lit and drawn as the panel's own, counted from the strip it was linked by, and its link is dropped once no
    strip lies there.

14. The wide panel is one block, the panel's, with a `part` state (single, left, right), not a block of its own: the
    left half is the controller and draws both halves, the right half has no block entity and hands its touches,
    comparator readings and the panel item's copying to the left. Its runs are those beside either half. Each half
    shows only its own pages: the left always the paint drop's, stretched down over the tabs' row it does without,
    the right the sun's and redstone's with their two tabs and the lamp; two rows of the same three tabs side by side
    (as first built) read as one row twice, and a child could not tell which changed which half (Jan asked why they
    were repeated). Either half gone, the other goes, dropping the wide panel once; broken in creative mode, nothing
    drops, as a door's halves. Jade reads either half; computers and Display Links find the panel by its left half
    only, as their lookups go by block entity.

Jan's decisions on Luminel, his colored-light library (14 Nov 2026), and what was chosen within them:

15. Glowline uses Luminel when it is installed and keeps its halo otherwise: Luminel is decision 12's sink. It is
    optional in the metadata and required on CurseForge, on every row Luminel has a build for (1.20.1's two since its
    1.1.0, 17 Dec 2026, so every row). Its range is Luminel's 1.x from the version Glowline compiles against
    (`luminel_api_version`), as Luminel's guide asks and Jan ruled on 16 Dec 2026 ("no more pinning"), since within a
    major Luminel's API only grows: NeoForge's `[1.0.0,2-alpha)`, as Maven counts a version's alphas before it; Fabric
    `suggests` `>=1.0.0 <2.0.0-` and `breaks` it below and from `2.0.0-` (either breaks), as Fabric enforces no
    `suggests`. On 1.20.1 the range starts at 1.2.2 (Jan, 18 Dec 2026): from 1.2.0, the first whose Forge jar loads on
    Forge 47.1 and NeoForge 47.1, where 1.1.0 wanted Forge 47.4.28 (Glowline 1.1.0); from 1.2.1 (Glowline 1.1.1), the
    first to see Oculus's shader packs on Forge, without which Luminel took no pack to be on and Glowline handed it
    halos and the laying ghost a pack then drew over; and from 1.2.2, whose drawing of the halos over its light no
    longer leaves the game's vignette drawn opaque (section 4.6): the node's `luminel_min_version`, which the metadata
    templates take where a node has one. So a player may update Luminel within 1.x without a new Glowline, and Glowline
    raises the version only to call something newer. Before 1.0.0 the range was narrower. On Fabric, breaking only
    from `0.2.0-` until 17 Nov 2026, Glowline loaded beside 0.1.0-alpha.2 to alpha.5, whose frames take no quads, and
    every halo vanished for the session. During 0.x, whose minors might change the API, the range was the minor,
    `[0.2.0-alpha.1,0.3-alpha)` last, and for
    1.0.0-alpha.1 at first the major from it, `[1.0.0-alpha.1,2-alpha)`, while Luminel said its alphas only added to the
    API; from 8 Dec 2026, when Jan ruled that any alpha may break it, the very alpha Glowline compiled against, exactly,
    up to 1.0.0-alpha.12. Luminel raises its
    version with every change to its API (from 0.1.0-alpha.1, 16 Nov 2026), and Glowline raises both with it: to
    0.1.0-alpha.4 the same day, the API Luminel settled on, whose groups take their lights as a list (`set(List)`, the
    `set(Collection)` before it to be removed); to 0.1.0-alpha.5 the same day, whose API adds only what mods never call
    (`LightEngine.hasLights`), for what its renderer now does that Glowline's light needs: a light standing in leaves
    every face of its own block alone (Luminel's 0c8e081), a light standing in for the blocks a segment reaches stands
    in for none past its end, and a dim room keeps its textures at every brightness setting, a surface Luminel cannot
    read taken for mid gray, never white; to 0.1.0-alpha.6 on 17 Nov 2026, whose frame, handed to what is drawn over
    its light, takes flat colored quads (`LitFrame.quads`, at most 8,192 a frame, every mod's together, past which
    the farthest panels' halos are left out, section 4.6) and draws them
    itself once every mod has added its own, against the level's depth and in the game's fog, so the halos need no
    drawing of Glowline's own there; which says from the start of a frame whether it will call that moment
    (`LightStatus.afterLights`), so a halo is drawn within the frame's pass or over the light, never both but in the
    one frame a drawing over the light fails in, and, once one has, within the frame's pass for good (section 4.6);
    and whose renderer leaves a
    light standing in alone on its own block from its first frame, not only once it has settled (Luminel's 555e832);
    and to 0.1.0-alpha.7 the same day, whose `drawAfterLights` hands back a handle saying whether Luminel calls the
    drawing in the frame being drawn (`LitDrawing.called`): while it draws over its light, as `LightStatus.afterLights`
    says, and never again once the drawing has thrown, where the status went on saying it would, so a halo goes back to
    the frame's pass rather than nowhere by Luminel's own word (section 4.6), the old way in (`LuminelApi.afterLights`)
    deprecated for removal; whose light falls on translucent surfaces on 1.21.1 to 26.2 as well, as it already did on
    26.3 (water, stained glass, ice and translucent entity layers that write depth), in a second pass after translucent
    terrain at 0.4 of its strength; and which adds up the lights falling on a surface and eases each color channel off
    above 0.75; and to 0.1.0-alpha.8 the same day, whose frame takes a second batch of quads (`LitFrame.overlayQuads`),
    drawn as the first is, blended, against the level's depth without writing it and in the game's fog, but once
    translucent blocks are: after translucent terrain on 1.21.1 to 26.2 with Fast or Fancy graphics and on 26.3, at the
    moment Luminel's mixin there gives, so stained glass or water nearer than a quad hides it as any block does; with
    Fabulous graphics before 26.3, once the level is drawn, against the depth of its translucent blocks; and right after
    the first batch where the game gives no such moment (26.3 should that mixin not apply, or a shader pack's frame).
    Glowline writes the laying ghost into this second batch, so held on stained glass or water it shows in front of it
    in its own color, as without Luminel, where in the first batch it showed behind it, tinted;
    the halos, which lie on faces, stay in the first, so water in front of them shows them through (section 4.6, the
    play test `ghost-glass`). Both batches come out of the one 8,192 quads a frame (`LitQuads.size` counts them
    together), so what is added first still keeps its quads past the cap, and each is drawn back to front; the first
    goes ahead of translucent terrain on 26.3 as well now, as it did on every other version, where with alpha.7 it went
    after it there (section 4.6). And to 0.1.0-alpha.9 the same day, whose batches say whether so many more whole quads
    fit in the frame, every mod's and every batch's together, a quad begun among them (`LitQuads.room`), which
    Glowline's batches over its light ask in place of counting whole quads against `LitQuads.max` themselves; which
    drops every quad a drawing that throws has added, in both batches, where before it kept those added before the throw
    (Glowline catches a feature failing as it writes there itself, so this reaches only a failure in Glowline's own
    reading of Luminel's frame); and whose test kit drops the drawings handed to it (`TestLuminel.dropAfterLights`), as
    Luminel drops one that throws, so each of Glowline's unit tests of its sink starts with Luminel calling none of the
    drawings the tests before it handed over. And to 0.1.0-alpha.10 the same day, whose API is alpha.9's and whose test
    kit reads a frame's quads back as corners in the world (`TestLuminel.corners`, `overlayCorners`), which those tests
    read in place of decoding Luminel's bytes themselves; and the first version sure to hold the fixes of alpha.9's last
    jars: the game's particles beside a light standing in take its color, where they came out gray as the game's light
    of the blocks it stands in for filled them (Glowline's puff of smoke beside a lit run), and items in frames, dropped
    or on display take it on 1.21.1 and 1.21.11 as on 26.x. Luminel 0.1.0-alpha.11 (20 Nov 2026), within the range,
    draws every light at 0.6 and fading fast (falloff 16), the look Jan chose from nine in a room with three runs, red,
    cyan and orange, on its floor, where alpha.10's light, fading little and three times the game light's brightness,
    drew every wall cream; and recolors the game light a light stands in for by whose blocks give it there. Glowline
    needed no change for it but its checks: the play test `luminel-walls`, the room's west wall red and east orange
    (90,55,53 and 90,73,46, where alpha.10 drew 229,206,179 and 229,219,168), and a lower bar for a cove's light on the
    wall and ceiling beside it (`corner`). And to 0.1.0-alpha.12 the same day, whose API Glowline asked for: a
    segment's color running from one end to the other (`SegmentLight.colors`), each piece of a run handed its light
    at either end, so a piece of two red strips and two blue lights the wall beside its red end red and beside its blue
    end blue (127,62,106 against 72,81,161, where one light of the piece's average drew 101,71,134 beside both; the play
    test `luminel-gradient`); standing in by level (`standingInFor`), which sets the reach Glowline worked out itself,
    though each piece's light is still handed as a share of its glow's look (`LuminelSink.ofItsGlow`), as the glow's own
    scale is Glowline's; and groups made for a level (`group(level)`), cleared by Luminel as the client leaves it, which
    Glowline makes only for the client's own level, its check kept, so a contraption's world never makes one and every
    player's log keeps clear of Luminel's warning for a group made for another level. And to 0.1.0-alpha.25 (30 Nov
    2026), whose lights kept by where they lie (`LightKey`, `LightGroup.setByPlace`) carry a run's light across a change
    of hands (see 4.6), in place of Glowline's own keys. And to 0.2.0-alpha.1 (Jan, 6 Dec 2026), Luminel's API in
    American spelling, released as a new minor so a Glowline built for 0.1 refuses it at start instead of failing as a
    run first lights: of its renames Glowline calls only `SegmentLight.colors`; Glowline's own names stayed British
    then (section 11). And to 1.0.0-alpha.1 (Jan, 8 Dec 2026), the first alpha of Luminel's 1.0, whose API is 0.2's but
    for `keptGroup`, renamed `existingGroup`, and two lights' options left as they were (`Light.smooth`,
    `Light.standInShare`), none of which Glowline calls; its range the major from it at first, pinned to it the same day
    once Jan ruled that any alpha may break the API. And to 1.0.0-alpha.2 (Jan, 8 Dec 2026), which adds only
    `LightGroup.inSightFor`, which Glowline does not call; and to 1.0.0-alpha.3 the same day (Jan), which adds only the
    stand-in box (`Light.standInBox`, `BlockBox`), which Glowline does not use. And to 1.0.0-alpha.4 (Jan, 9 Dec 2026),
    which splits Luminel's group in two, `LightGroup` asked after by index and `KeyedLightGroup` by key (`keyedGroup`):
    Glowline keeps its lights by where they lie, so its groups are keyed ones, still sharing keys (off by default), and
    ask `shown` where they asked `shownFor`. And to 1.0.0-alpha.5 (Jan, 9 Dec 2026), which adds only `Light.countsAs`,
    which Glowline does not call, so Glowline loads beside Neon Art, which takes alpha.5. And to 1.0.0-alpha.6 (Jan,
    9 Dec 2026), Luminel's API reworked after a review Glowline joined: its groups made by kind (`newKeyedGroup`), the
    keyed one typed and set by place through `LightKey.byPlace`; `visibility` for `shown`, `standsInFor` for
    `standingInFor`, which sets the reach too, so Glowline gives its own reach after it, and `calledThisFrame` for
    `called`; Glowline's light and halos are as they were. And to 1.0.0-alpha.7 (Jan, 10 Dec 2026), which adds the
    full-bright mark (`LuminelApi.FULL_BRIGHT_ALPHA`, `LightOwner.marksFullBright`, `LightStatus.keepsFullBright`),
    which Glowline asked for: the panel's face and the lit bars it shows on its runs are drawn marked (see 4.6). And
    to 1.0.0-alpha.10 (Jan, 11 Dec 2026), past alpha.8, which adds textured quads (`LitQuads.textured`), which Glowline
    does not draw, and refuses a quad mixing textures, or blended and additive corners, which Glowline's never do: each
    of its quads goes whole into one batch, blended; alpha.9 and alpha.10 change nothing Glowline calls. And to
    1.0.0-alpha.12 (Jan, 14 Dec 2026), the API Luminel's release panel settled: `LitFrame`'s constructor left the
    API, so Glowline's test makes its frame with the test kit's `TestLuminel.newFrame`; what may be absent now comes
    as an `Optional`, and `LightKey.byPlace` keeps its list's order, none of which Glowline reads or relies on. And to
    1.0.0 (Jan, 16 Dec 2026), its first release, whose API is alpha.12's. The first range, Jan's
    `[0.1,1)` started at an alpha, took every 0.x; it
    was narrowed to the minor on 16 Nov 2026, as Luminel's guide now asks, and to the alpha Glowline is built against
    the same day, once Luminel's versions said its API. Each panel keeps one Luminel group, leased, its
    lights given whole each client tick of the panel (`set`, by where each lies from 0.1.0-alpha.25, through
    `LightKey.byPlace`), whether or not it is drawn, which renews the lease, so its light goes
    soon after the panel stops ticking, and cleared once the panel leaves the client's level; one segment light per
    straight piece of its runs, facing out of the face its strips lie on. The lights were first given from the panel's
    renderer, as the modes move them frame by frame with the drawing clock and from a tick they would have stepped
    twenty times a second; but the game skips a renderer whose box is out of view, and the light falling on what was in
    view went out with it. Since Luminel eases each light's color and brightness from one tick to the next, frame by
    frame (16 Nov 2026), they are given from the client tick, as Luminel asks. Runs lit strip by strip are cut into
    pieces of at most four strips: those in a mode whose light differs strip to strip (`Mode.stripByStrip`: chase,
    rainbow, sparkle, flicker, fill and alternate), in their own colors where those differ, or showing a gauge; so a
    comet moves in the light as well, which Luminel's plan's "multi-color modes" would leave out. At most 32 lights a
    panel; beyond that, pieces lying near each other are joined in ever larger cells. Each piece's color is the average
    of its bars' light at that tick, so the flashing limits and calm lights hold in the light it casts, given as a
    share of how bright its glow looks (`LuminelSink.ofItsGlow`), by whose brightness Luminel ranks it at its cap and
    gives back its strips' game light (Luminel's stand-in strength, 17 Nov 2026), so a mode's rise and fall and a
    dimmer's step within its glow show in the light; its reach is the glow's light level, which carries the glow's own
    brightness, unless the player has set it shorter, on a slider like the render distance's on their own settings
    screen (`GlowlineSettingsScreen`, from the mod list's Config button, Mod Menu's on Fabric) or by their own client's
    command, `/glowline reach <blocks>` (1 to 12 for a full glow, a dimmer glow shorter in proportion; 6 by default and
    by `default`, half as far as that light, Jan's word of 24 Nov 2026 after a test at 4K on Windows, where 16 runs drew
    66 frames a second at 12 and 83 at 6, and 256 single-block lights 31 and 64; the file keeps `default` until the
    player sets a number, so a later default reaches them too), kept in config/glowline-client.json (`LightReach`, Jan,
    23 Nov 2026), so runs lying near each other mix their colors less on what lies between them: each piece still
    stands in for its strips' game light at their glow's level, which keeps monsters away as far as ever, and past the
    shorter reach that light shows as the blocks' warm glow, as a plain lamp's would. Jan weighed a hue there (Luminel's
    `luminel:standinhue level`) on 24 Nov 2026: in the three runs' room, every wall within 6 blocks of a run, the two
    looked alike, the back wall's saturation 0.41, 0.58 and 0.64 at 12, 8 and 6 blocks; a hall 9 blocks from a cyan run
    reaching 8 read 31,58,64 hued against 62,49,38 warm. But the hue cost nearly what the shorter reach saved: 64 strips
    at reach 6 took 8.41 ms hued against 4.22 left white and 9.06 at reach 12, 256 lights 13.71 against 6.65 and 14.63
    (1.21.11, Luminel's dev window), so Jan kept the warm glow, and Luminel's hue stays on an unpushed branch. Answered
    by the client alone, the command works on any server and sends it nothing; at a shorter reach Luminel has fewer
    pixels to light. Given as its color drawn, with the glow's looks in it, a still red run glowing mid was dimmed
    twice: the floor a block off read 131 of red against 141 to 145 with Luminel held to none, its own face 160 against
    189; now 156, as Luminel lights any light of that level, and 189 (26.3 NeoForge, Luminel efddeaa). Each piece stands
    in for the game light its strips give off (`Light.standingIn`, 16 Nov 2026): that warm white light, which keeps
    monsters away, washed the colored light pale (a light-blue run's white floor a block off read 192,214,227), so
    Luminel takes it out of the picture where the piece's own light is as strong and turns the rest to the piece's hue,
    the world's light untouched (106,161,215).
    Every piece stands in, as a run casts light only while it glows and Luminel passes over a block giving none; each
    reaches right to its strips' ends, as Luminel stands a segment in for none of the blocks it only ends against, so a
    torch just past a run's end keeps its own light. Each stopped half a pixel short of its ends before, as Luminel
    counted a block a light touched; dropped once Glowline took Luminel from 0.1.0-alpha.5 (16 Nov 2026), it changed
    the floor just past a red run's end by at most 3.4 of 255, and the floor beside a torch there by at most 2.4.
    A piece keeps its halo as strongly as Luminel did not draw its light in
    each frame (`visibility`, 0 to 1 by the light's fade: 0 past its cap, or waiting for its shadow), so every strip
    shows its light one way or the other, the halo cross-fading with the light as Luminel fades it in and out over three
    ticks, with no dark gap and no pop; where Luminel draws nothing at all, every piece keeps its whole halo. The halo
    is drawn over Luminel's light, as quads Luminel draws once it has laid that light (`LitFrame.quads`, while Luminel
    says it calls Glowline's drawing, Luminel's `LitDrawing.calledThisFrame`), as Luminel's guide asks, and faded by
    `visibility` asked then (16 Nov 2026): drawn before it, as the panel's renderer drew it, it was taken for the color
    of the floor beneath and lit; and faded by `visibility` asked as the panel was drawn, before Luminel chose the
    frame's lights, it
    lagged a frame behind a light coming back past the cap, which at a low frame rate is most of its fade; either way
    the floor at a strip's edge flashed brighter than either as they crossed (the play test `crossfade`; section 4.6). A
    dark run casts none and keeps its faint halo, as do runs on a Create contraption, whose world is not the player's.
    Glowline compiles the integration against `dev.luminel:luminel-api` from Maven Central, and runs its unit tests
    against Luminel's test kit from there, on CI as on any machine. Until Luminel 1.0.0 both came from the local Maven
    repository alone, and CI's jars left the integration out.

Jan's ask on power (15 Nov 2026): "Can we enable power automatically when the energy mod is detected? Should be off
switchable via config". What was chosen within it, for him to confirm or overturn:

16. Power is off by default, in the server's config/glowline.json (`"power": false`), and panels take energy only where
    it is turned on and an energy mod is installed to give it, found once as the game starts (first `auto` by default,
    taking energy wherever an energy mod was installed; off by default from 15 Nov 2026, at Jan's word, so no pack finds
    its panels needing energy it did not ask for, and turning it on where nothing makes energy leaves them free). As
    Forge Energy is part of NeoForge and Forge, "an energy mod is installed" there means one of a curated list of mods
    that make energy (`powerMods`, which a server can edit), none of those the development runs load, so the GameTests
    and play tests run unpowered; on Fabric it means Team Reborn Energy, the energy API mods share there, an optional
    integration compiled against its jar from Fabric's Maven (so `integrations.gradle.kts` takes a whole Maven
    coordinate beside a Modrinth one), declared in `suggests`. Unlike the other integrations it names its loader's API
    (Fabric API's transfer transactions), as that mod is Fabric's alone. A strip lit costs `powerPerStrip`, 4 a second
    by default, whatever its glow, and none while the run is dark; a store holds a minute of a full run. An unpowered
    panel's runs go dark as the dark sun makes them, the alarm still showing over them as it does over a dark run; it
    lights again only with two seconds' cost in store, and its light follows as redstone's does, so it never flashes.
    The store is offered to every loader's energy API always, answering nothing while power is off, so the GameTests can
    require power without the file and check each loader's capability (NeoForge and Forge; Team Reborn Energy is not in
    the Fabric development runs, so its adapter is compiled and loaded beside the mod by the production boots, which
    take a Maven coordinate too, but not played).

Jan's ask for corner strips (16 Nov 2026), "build it fully", and what was chosen within it:

17. The corner strip is a block of its own (`corner_led_strip`), not a property of the strip's: the strip's 10,368
    states are already as many as memory allows on 1.20.1 and 1.21.1 (decision 9), and a kind property would multiply
    them. Its 1,152 states keep their own frozen path table, as the strip's does. The strip's item lays either, by where
    a click lands and what lies beside it (section 3; Jan asked that it snap on from a corner run wherever aimed, and
    that placing feel effortless), so a player learns no new item, and the corner strip's block drops the strip's.
    Which kind a click lays is one rule, `HandLaying`, which the item's placing, the laying ghost and the unit tests
    all read; where a click on a corner strip lays the next is the item's placing context, shared by every version
    (`StripItem`). Its block extends each version's LED strip block, handing what differs (its state, outline, bars and
    joining) to its kind (`StripKind`: `FaceKind`, `CornerKind`), so its version trees gain no class. What both kinds
    share is in the rules' `Laid` (ends, joints, cuts, held-ness), through which runs are walked, shears cut and panels
    light, with no branch on kinds; a kind joins only its own, since its ends lie elsewhere in the block. Named "Corner
    LED Strip" in lang, its own name rather than the strip's, so Jade tells a player which kind they look at. Its bars
    carry both faces they lie against, so its halo washes both, and the light a sink casts for it faces out of the
    corner, half out of each (as Luminel asked, 16 Nov 2026), coming from a quarter block out of the corner that way
    rather than from the middle of its bars, so the wall and the ceiling either side take its color more fully
    (section 4.6). There the light still lies within the strip's block, so Luminel still stands it in for the strip's
    own game light; and Luminel says that since its 0c8e081 a light standing in leaves every face of its own block
    alone, telling them by stepping each pixel a sixteenth of a block back into its surface, so the bar's faces turned
    to the room, two pixels out, which the light now lies in front of, are not lit by it, while the wall and the
    ceiling are. Luminel 0.1.0-alpha.4, older, lit them: a lit corner strip's underside read 140,25,35 by day from
    the corner and 203,25,36 from a quarter block out on 26.3-fabric, and 250,14,28 and 162,11,21 in a dark room on
    1.21.11-neoforge. Glowline took Luminel from 0.1.0-alpha.5 (decision 15), with which the bar's face turned to the
    room reads as with the light in the corner, by day and in a dark room alike (202,38,51 on 26.3-fabric, 250,48,63
    on 1.21.11-neoforge). With Luminel 0.1.0-alpha.6, whose light standing in leaves its own block alone from its first
    frame (Luminel's 555e832), a run switched on and off faster than a second, by a fast clock, fades its bars as it
    does without that light: a corner run's fade read at most 60 a tick on 26.3-neoforge and 59 on 1.21.11-neoforge, its
    light a quarter block out, well within the half of its swing of 211 to 214 allowed (the play test `corner-fades`),
    and a cyan corner run switched on once rose straight to 48,221,206 lit on 1.21.11-neoforge (17 Nov 2026). Before it,
    each light Luminel placed anew, each time the run lit, stood in for nothing until it settled, and lit the bars as
    they faded: the fade read 66 to 92 a tick a quarter block out, against 55 to 63 with the light in the corner, on
    26.3-fabric and 1.21.11-neoforge with alpha.4 or alpha.5, and the cyan run read 53,250,241 a moment at the end of
    its fade in, against 48,224,208 lit (16 Nov 2026).
18. A strip that is its own redstone indicator (redstone dust used on it, section 5) follows its signal at once, as a
    redstone lamp does, however fast the signal changes, outside the limits of 4.5 (Jan's call, 16 Nov 2026: "Someone
    who's doing that, empowering, utilizing Redstone in that way, wants it to flash that way"). A player builds the
    clock that flashes it on purpose; what a controller draws, and every mode, keeps the limits.
19. A junction is a block of its own (`led_strip_junction`), not a property of the strip's: the strip's state is full
    (decision 9) and a property of four values, no branch, either or both, would have made its 10,368 states 41,472,
    as decision 17 kept a kind property off it. Kept in the strip's block entity, its arms would not turn with a
    structure, which turns states only (a strip's cut ends are in its state for that, section 3), nor be drawn by its
    block's model. Its own block's 240 states turn with everything a strip's do, with one model per shape. Its arms are
    plain: shears take an arm off rather than cap it, so its state needs no end kinds, and a strip with an end cut or
    going round a corner is never made one, as its arm there would lose what the end did. It forms only by laying
    against a strip's side, after every way laying joined strips before, so a click that joined or turned a strip
    before does the same now, and forms a junction only where its strip used to lie loose. It is walked, lit and cut
    through the rules' `Laid` as the other two kinds are, its arms its ends, so a run's walk, its modes counting joints
    out from the controller, and the halo's quarters take three and four arms as they take two.
20. Glowline's items are drawn by detailed icons (Jan, 9 Dec 2026: the flat icons "look a bit simple"; section 2.4),
    in the style of the store's mod icons (Identity's renders): a strip as LED tape at 45°, dark tape with four big
    chips of its color turned with it and a one-pixel edge in its color (gray's and amber's lightened to show on the
    slot), which Jan picked over the tape running up a stone step, rising from the floor, bending flat or lying on a
    tile; the panels as Identity drew them first. A strip shows its icon everywhere, in hand, dropped
    and in a frame too, which Jan liked better than the plain strip once seen held; the panels show theirs
    in the inventory, the hotbar and the creative tab only, and their plain pictures elsewhere (Jan, 9 Dec 2026).

## 14. Risks

- Fifteen nodes multiply every change: logic stays in `src/main`, version trees stay small, every node builds in CI.
- Remapping faults show only in production jars; they are booted in CI.
- The renderer is the most version-sensitive code, rewritten per range; it is checked by pixels on every
  node.
- Other mods' APIs change within a Minecraft version (Create 6.0.x patches, Jade per minor version); with about forty
  integration-by-node cells to rebuild on every update, integrations stay few and small.
- Others move fast (Ledz updates almost daily); Glowline goes public with 1.0.0 (Jan, 16 Dec 2026), not after M7.

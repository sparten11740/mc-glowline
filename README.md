# Glowline

LED strips for Minecraft that lie on floors, walls and ceilings and join up like train track. Lay them round a house,
up a wall or along a cave path, in warm white or any dye colour.

For Minecraft 1.20.1 (Fabric, Forge and NeoForge), and 1.21.1, 1.21.11, 26.1.2, 26.2 and 26.3 (Fabric and NeoForge).

<table>
  <tr>
    <td width="33%"><img src="docs/images/01-room-at-night.jpg" alt="A living room lit from its edges, with Luminel"><br>A living room lit from its edges, with Luminel</td>
    <td width="33%"><img src="docs/images/02-joins-like-track.jpg" alt="Strips join up like train track, round corners and up walls"><br>Strips join up like train track, round corners and up walls</td>
    <td width="33%"><img src="docs/images/03-every-colour.jpg" alt="Every colour, each in its own glow"><br>Every colour, each in its own glow</td>
  </tr>
  <tr>
    <td width="33%"><img src="docs/images/04-led-panel.jpg" alt="Pick a colour on an LED Panel"><br>Pick a colour on an LED Panel</td>
    <td width="33%"><img src="docs/images/05-wide-led-panel.jpg" alt="A Wide LED Panel, every control a touch away"><br>A Wide LED Panel, every control a touch away</td>
    <td width="33%"><img src="docs/images/06-rainbow-pier.jpg" alt="A rainbow running down the pier"><br>A rainbow running down the pier</td>
  </tr>
  <tr>
    <td width="33%"><img src="docs/images/07-garden-path.jpg" alt="Amber light along a garden path"><br>Amber light along a garden path</td>
    <td width="33%"><img src="docs/images/08-create-turntable.jpg" alt="Strips ride along on Create contraptions"><br>Strips ride along on Create contraptions</td>
    <td width="33%"><img src="docs/images/09-computer-paints-the-run.jpg" alt="A CC:Tweaked computer paints the run"><br>A CC:Tweaked computer paints the run</td>
  </tr>
</table>

## Install

Put the jar for your Minecraft version and loader into the game's `mods` folder. Fabric also needs Fabric API. On
1.20.1 and 1.21.1, FerriteCore keeps the memory the strip's many shapes take down.

## Use

- **Craft strips**: twelve from three glass panes over a copper ingot, redstone dust and something that glows (glow
  lichen, a glow ink sac or glowstone dust); eight strips round a dye make eight of its colour, other mods' dyes of
  that colour too. An **LED Panel** is redstone, a comparator, a glass pane and a copper ingot; two LED Panels make
  a **Wide LED Panel**. A **Light Reel** is four sticks round a copper ingot.

- **Lay strips** on any face. A new strip joins the strips beside it, straight on, round a turn, round a block's
  corner or up a wall, with a snap and a spark. Lay one against the side of a run and the strip there becomes a T; a
  fourth makes a cross, and a panel's patterns run out along every branch. Sneak to lay one without turning or joining
  the strips beside it. Holding a strip, a faint ghost shows how it would lie and which strips beside it would turn.
  Laid, a strip glows in its own colour and casts a soft glow round it; a panel beside its run adds patterns,
  brightness and colour picking.
- **Lay a cove**: aim right at the line where a ceiling meets a wall (or a floor meets a wall, or two walls meet) and a
  **corner strip** tucks into that edge instead. Then click anywhere on the next block, or on the last corner strip's
  end, and the next one follows on; in a room's corner it turns round by itself, and it goes down into a corner
  between walls when you aim there. Sneak to lay an ordinary strip beside one. A panel lights them as any run.
- **Lay a trail** with a Light Reel: use it (it glints) and walk, and a strip from your inventory goes down behind
  each step, joined to the last, up and down steps too; every eighth carries a glowing arrow pointing back the way
  you came. Walk back along the trail to pick the strips up again. Use it again, sneak or put it away to stop. In
  creative it never runs out.
- **Pick a colour**: each colour is a strip of its own, in Glowline's own creative tab: warm white, cool white, amber,
  UV and every other dye colour. A dye used on a strip colours its whole run, or, sneaking, just that strip; on a run an
  LED Panel lights, it sets the panel's colour.
- **Cut a joint** with shears, so two runs meet end to end; shears on a cut end join it again.
- **Light a run** with an LED Panel: hang it beside a strip and touch its face. A colour colours the whole run, which
  casts a soft halo of it on the floor or wall round it; the striped swatch keeps each strip's own colour. The sun tab's
  suns dim the run, or switch it off, so its light goes too, and its little moving strips set the run breathing,
  chasing, sparkling, flickering, filling, pulsing to a beat, in a rainbow, or alternating with a second colour. Rest
  your crosshair on a tile to see it on the run before you touch it, and to read over the hotbar what the tile is and
  what it does. The little lamp in the corner says why a run stays dark: a strip with a gap means the panel touches no
  strip, a grey blink that another panel already lights it, a slow red blink that it has run out of energy.
- **Hide a panel, copy a panel**: sneak-use a panel with a panel's item to take its settings (the item glints). Then
  sneak-use a strip of another run with it to link that run to the panel, so one panel lights up to 8 runs within 32
  blocks (again to hand it back), or place it for a panel with the same settings.
- **Wide panel**: a Wide LED Panel is two blocks across, with every control a touch away: its left half always shows
  the colours, its right half the sun's and the redstone pages. Break either half and the whole panel comes off.
- **Redstone**: the panel's third tab (a pinch of redstone dust) sets what a signal beside the panel does: switch the
  run on (or off), toggle it at each pulse, dim it by the signal's strength, pick one of four saved scenes (touch a
  numbered tile to save the panel's look as that scene), light a share of the run like a gauge, or send a pulse along
  it. A comparator reads the gauge, or else how brightly the run glows. Redstone dust used on a single strip makes it
  an indicator that lights only while the block it lies on is powered (dust it again to undo).
- **Alarm**: the zombie-and-bell tile on the redstone page arms the panel's alarm. While a monster comes within six
  blocks of the run, a bell rings and the run pulses orange-red; the panel's lamp shows a monster's face.
- **Power**: a server can have LED Panels need energy for the strips they light, by setting `power` to `true` in
  `config/glowline.json` (it is off by default). It takes effect only where a mod that makes energy is installed
  (Mekanism Generators, Thermal, Powah, Immersive Engineering and others on NeoForge and Forge, which `powerMods` lists;
  Team Reborn Energy on Fabric), so panels never need energy nothing can make. Then connect a cable or a generator to a
  panel. Each lit strip costs 4 energy a second (`powerPerStrip`); a dark run costs nothing. Out of energy, its runs go
  dark and its lamp blinks slowly red, even while they are switched off, until it has enough again. Redstone is never
  energy.
- **Calm lights**: if moving light is hard for you, set `calmLights` to `on` in `config/glowline-client.json` (it
  follows the game's "Hide Lightning Flashes" by default): every run moves slowly and softly, never flashing. A server
  can set `calmWorld` in `config/glowline.json` to make it so for everyone.
- **Light reach** (with Luminel): how far the strips' coloured light spreads, 1 to 12 blocks from a strip glowing
  full, 6 by default and 12 as far as their own light. Move the slider in Glowline's settings (the mod list's Config
  button; Mod Menu's on Fabric) or type `/glowline reach 8`. Shorter keeps runs of different colours apart and saves
  your graphics card work. It changes only what you see, on any server, and is kept in `config/glowline-client.json`.
- Strips lie under water as rails do, and panels as signs do; both come off, giving themselves back, when what holds
  them goes, and the water stays.

## Works with

Each of these is optional: Glowline works without them and picks them up when they are installed.

| Mod | What it adds |
|---|---|
| Luminel | Strips cast real coloured light on the floor, walls and anything near them, in place of their halo (1.21.1 and newer). |
| Create | Strips ride along on contraptions with the blocks they lie on, a panel carried with its run keeps it moving in its mode, schematics keep their colours, and the wrench picks up strips and panels, sneaking. A Display Link's progress bar or percentage sets how much of a run a panel set to gauge lights. |
| Create Aeronautics (Sable) | A run aboard a ship keeps its colours and modes wherever the ship flies. |
| Mod Menu (Fabric) | Its Config button for Glowline opens Glowline's settings, as the mod list's does on NeoForge and Forge. |
| Jade | Looking at a strip or a panel shows how many strips its run has and, where a panel lights it, the panel's colour, mode, redstone setting and alarm. |
| Energy mods (Forge Energy; Team Reborn Energy on Fabric) | LED Panels take energy from cables and generators for the strips they light (see Power above). |
| CC:Tweaked | A computer beside a panel, or on a wired modem, works it: `peripheral.find("led_panel")` gives `setColour`, `setBrightness`, `setMode`, `setRedstone`, `setAlarm` and `saveScene`, each with its getter, `setPixels` to colour the run strip by strip from the panel out (`{"red", "lime", ...}`), and `getRunLength`, `getRedstoneInput` and `isAlarmRinging`. A program's changes show at most once a second, so none can make a run flash. |

## Licence

Apache-2.0 or MIT, at your option.

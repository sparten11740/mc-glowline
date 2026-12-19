# Glowline

Glowline adds LED strips to Minecraft. Wrap them around a staircase, tuck them into ceiling corners, or line a path.
The strips connect automatically and light up as soon as you place them.

![Warm white strips lighting a living room with Luminel](docs/images/01-room-at-night.jpg)

## Install

Put the matching jar in your `mods` folder. Fabric also needs Fabric API.

| Minecraft | Loaders | Minimum Luminel |
| --- | --- | --- |
| 1.20.1 | Fabric, Forge, NeoForge 47.1 (use the Forge jar) | 1.2.2 |
| 1.21.1, 1.21.11 | Fabric, NeoForge | 1.0.0 |
| 26.1, 26.1.1 | Fabric, NeoForge (beta) | 1.2.5 |
| 26.1.2 | Fabric, NeoForge | 1.2.5 |
| 26.2, 26.3 | Fabric, NeoForge | 1.0.0 |
| 26.4 | Fabric, NeoForge (beta) | 1.2.0 |
| 26.4.1 | Fabric | 1.2.0 |

On Minecraft 26.1 and 26.1.1, use the **26.1.2 jar** for your loader.

[Luminel](https://github.com/sparten11740/mc-luminel) provides **real colored light** that spills onto nearby walls
and floors. For manual installs, use the listed version or a later 1.x release, or leave it out for the standard glow.

## Light your first room

1. **Craft 12 strips.** Place three glass panes in a row. Directly below them, place a copper ingot, redstone dust,
   and a glow source (glow lichen, a glow ink sac, or glowstone dust).
2. **Place strips** on the floor, walls, or ceiling. Aim at the seam between two surfaces for a corner strip.
   Sneak to keep nearby strips from turning. Use shears on a joint to split a run or reconnect it.
3. **Use dye** on a strip to recolor the connected run. Sneak to dye one strip. If a panel controls the run,
   the dye changes the panel color instead.
4. **Add an LED Panel** beside a strip. Aim at a tile to preview a color or pattern, then right-click to apply it.
   The striped tile restores each strip’s own color.

Craft a panel with redstone dust, a comparator, a glass pane, and a copper ingot. Combine two panels to make
a Wide LED Panel with the palette and controls side by side.

## Controls

- **Link runs.** Hold a spare panel and sneak-right-click a placed panel to copy its settings. Sneak-right-click
  a strip to link or unlink its run. One panel can link up to eight runs within 32 blocks.
- **Redstone.** Switch or dim the lights, select one of four saved scenes, or use the run as a signal strength gauge.
  The alarm rings when a monster comes within six blocks of the run.
- **Indicator strips.** Use redstone dust on a single strip to light it only while the block it lies on is powered.
  Use dust on it again to undo this.
- **Calm lights.** Glowline follows Minecraft’s *Hide Lightning Flashes* setting. To always soften animations,
  set `"calmLights": "on"` in `config/glowline-client.json`. Servers can do this for everyone with
  `"calmWorld": true` in `config/glowline.json`.
- **Light reach.** With Luminel, `/glowline reach 8` sets how far the colored light spreads, from 1 to 12 blocks.
  The default is 6.

## Mod support

| Mod | What you can do |
| --- | --- |
| [Luminel](https://github.com/sparten11740/mc-luminel) | Cast colored light onto nearby blocks. |
| Create (1.20.1 Fabric and Forge, 1.21.1 NeoForge) | Mount strips on moving contraptions, or point a Display Link at a panel set to gauge to show progress along its run. |
| Create Aeronautics (Sable) | Keep patterns running aboard moving ships on NeoForge 1.21.1. |
| CC:Tweaked | Find a panel with `peripheral.find("led_panel")` and set individual strip colors with `setPixels`. |
| Jade | Look at a strip or panel to see the run length and panel settings. |
| Mod Menu (Fabric) | Open Glowline’s settings from the mod list. |
| Forge Energy / Team Reborn Energy | Power panels with cables or generators. Enable `"power": true` in `config/glowline.json` on the server; each lit strip then uses 4 energy per second. |

[Browse the screenshots](docs/images) · [Release guide](docs/release.md) · [Apache-2.0](LICENSE-APACHE) or [MIT](LICENSE-MIT)

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.

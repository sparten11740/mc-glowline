# Checks by eye

What the play tests cannot judge alone, looked at on screen, with what was seen (docs/plan.md 12, M5: "Jade and Iris
checklists with screenshots"). The screenshots are kept outside the repository; each line says what one showed. A
check is redone when what it looks at changes, and before a release.

## Shaders and renderers, 14 Nov 2026

The scene, built by Blockpilot in a fresh flat world at midnight: on grey concrete, a run of four strips in warm white,
still, drawn by the strip's own model; and beside it a run of four lit red by an LED Panel set to chase, drawn by the
panel's renderer over the strips. Each line notes whether both runs glow in the dark, whether the chase moves (how much
one strip's red changes over seven frames four ticks apart, 0 to 255), and whether the panel's face is drawn.

| Node | Mods | Pack | Strips glow | Chase moves | Panel's face |
|---|---|---|---|---|---|
| 1.21.1-neoforge | Sodium 0.8.13, Iris 1.8.14 | Complementary Reimagined r5.9.3 | yes, with bloom | yes (32) | yes |
| 1.21.1-neoforge | Sodium 0.8.13, Iris 1.8.14 | BSL 10.1.8 | yes | yes (24) | yes |
| 1.21.1-neoforge | Sodium 0.8.13, Iris 1.8.14 | MakeUp UltraFast 9.6 | yes | faintly (7): its tone mapping flattens the comet | yes |
| 1.21.1-neoforge | Sodium 0.8.13, shaders off | none | yes | yes (38) | yes |
| 26.3-fabric | Sodium 0.9.2, Iris 1.11.7 | Complementary Reimagined r5.9.3 | yes, with bloom | yes (19) | yes |
| 1.20.1-forge | Embeddium 0.3.31, Oculus 1.8.0 | Complementary Reimagined r5.9.3 | yes, with bloom | yes (32) | yes |
| 1.21.1-fabric | Sodium 0.8.13, shaders not loaded | none | yes, at full brightness (play test `glows`) | yes | yes |

Not checked yet: Iris on Fabric 1.21.1, whose development run cannot apply one of Iris's mixins once Loom remaps it;
Sodium 0.5 on Fabric 1.20.1, which refuses to start on this machine's development run for its LWJGL version (with
Sodium 0.5 a strip glows at full brightness only beside Indium, as the Fabric Rendering API needs a renderer); Fabric
1.21.11; the other NeoForge nodes; and Sodium alone on 26.3-fabric, where turning shaders off by Iris's settings file
and its reload key was not seen to take.

How: Sodium and Iris in the node's run/mods on NeoForge and 26.x Fabric, Embeddium and Oculus through
`node tools/playtest.mjs --mods` on 1.20.1 Forge, the pack named in the run's config/iris.properties (oculus.properties
on Forge) and switched with Iris's reload key. Blockpilot ran beside Sodium and Embeddium from a local build of its fix
for them, to ship as Blockpilot 1.3.1.

## Jade, 14 Nov 2026

| Node | Jade | Looked at | Seen |
|---|---|---|---|
| 1.21.1-neoforge | 15.10.6 | a strip of a run a panel lights red, set to chase | the strip's name and picture; beside a strip, "Strips: 4"; beside the panel, a red swatch and "Chase" |
| 1.21.1-neoforge, 1.20.1-forge, 26.3-fabric | 15.10.6, 11.13.3, 26.3.5 | the same, the panel red then blue | the play test `jade` finds the swatch red, then blue, on each |

## Create bearings, 15 Nov 2026

The scene, built by commands in the play tests' flat world at midnight: a wheel of white concrete five blocks square,
held together by Create's super glue, on a mechanical bearing facing north that a creative motor turns at 4 rpm, a
loop of strips round its face in the colours of the rainbow and an LED Panel on the middle of its face. The motor is
taken away after a quarter turn, so the bearing sets the wheel down, and put back to turn it on.

| Node | How | Seen |
|---|---|---|
| 1.21.1-neoforge | dev client, Create 6.0.10 | the loop still runs round the wheel once it is set down and as it turns on, and the panel's face is turned the quarter with it (before the fix: every strip lay across the loop, and the panel's face stood upright, a quarter turn off the wheel's) |
| 1.20.1-forge, 1.20.1-fabric | dedicated server of `tools/boot.mjs` beside Create 6.0.8 and 6.0.8.1, the play test `bearing`'s wheels built and turned through its console, what they set down read with `execute if block` | the strip across the face after a quarter turn, along the block's top after a half, the panel from its top hanging under it facing south and the one on its face upside down (`turn=2`); before the fix the strip stayed up the face and the panel hung facing east |
| 1.20.1-forge, 26.3-fabric | dev client, panels set with each `turn` on a wall | each casing drawn whole and each face turned a further quarter clockwise |

Not checked: a windmill bearing, a gantry, minecarts and trains carrying strips (their turns go through the same
transformer, a gantry's turning nothing, a train's only round the upright axis), and the play test itself on 1.20.1,
where Create runs only as players have it, not in development.

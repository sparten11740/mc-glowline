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

## Luminel, 16 Nov 2026

With Luminel 0.1.0-alpha.0's jar of 16 Nov 2026 for each node beside Glowline (`--mods`), in a fresh flat world at
midnight: a run's light cast from its panel's client tick and eased by Luminel between ticks, its halo cross-faded
with it. Readings are 0-255 means of a spot, or of a band of a 60 fps video of the game for what moves.

| Node | Scene | Seen |
|---|---|---|
| 1.21.1-, 1.21.11-, 26.3-neoforge | two grey rooms with white floors through a doorway, warm-white strips along the tops of room A's north and south walls | room A's floor 224-227 looking straight down at it, both strips and panels out of view, the same as with them in view; room B dark (20-22) but for the light through the doorway (47-67) |
| the same | a wall run in rainbow, then breathing | the floor's light changes in nearly every frame (19-34% of frame-to-frame steps under a tenth of a level); with smoothing off, in a build made only to compare (1.21.11), 52-63% are, each change landing every third frame |
| the same | a 40-strip corridor run chasing | its light on the floor changes by under a level a tick, so hard steps could not be told from eased ones; smoothing kept |
| the same | twelve 128-strip floor runs in rainbow, 367 lights, past the cap of 256 | the floor washed nearly white between runs two blocks apart, in bursts a tick apart no pop; the halos of pieces left out not to be told in the wash |
| the same | a red run on grey concrete seen from three blocks over it, Luminel's cap filled and cleared, as the play test capped does | past the cap, 2-8 pixels beside the strip, the light fades and the halo comes up with it (1.21.11: 127, 106, 90, 56, 68), where before (6764db3) it fell to 4 and the halo popped back to 75; as the light comes back the halo fades, though on 1.21.11 and 26.3 the strip's edge brightens for about three ticks first (72, 107, 147, 175, 133, 127), where before it fell from 80 to 34 |
| 1.21.1-, 1.21.11-neoforge | Sodium and Iris with Complementary Reimagined r5.9.3; a red and a light-blue run on grey concrete | Luminel draws nothing (backend none); both runs keep their whole halo |

Not checked: 26.3 under a shader pack (no Iris for NeoForge 26.3 at hand), the Fabric nodes, and a run moving on a
Create contraption.

## Luminel standing in, 16 Nov 2026

The same jars of Luminel 0.1.0-alpha.0, rebuilt with `Light.standingIn`, each run's light standing in for its strips'
own game light (level 12 at full glow), in a fresh flat world at midnight. Readings are 0-255 means of a spot, before
standing in on 1.21.1-neoforge and after it on 1.21.1-, 1.21.11- and 26.3-neoforge; `/luminel status` said in each
scene that the runs' lights stood in for exactly their strips (1 light for 4 blocks, then 2 for 8, 4 for 20, 6 for 32),
none for none while the camera was near them.

| Scene | Before | After |
|---|---|---|
| a light-blue run of four strips on the floor, white concrete on one side, grey on the other; the floor a block off | white 192,214,227, pale cyan, near-white three blocks off (155,156,162); grey 61,80,96 | white 105-106,155-161,203-216, blue across the whole pad (93-94,130-136,178-195 three blocks off); grey 35,58-60,84-90 |
| the same with a red run | white 228,175,177, pink near the strip, white beyond; grey 88,53,58 | white 175-180,84-85,126-138, the pad red-pink, as the red light mixes with the moonlight left; grey 66-68,26-27,42-46 |
| two grey rooms with white floors through a doorway, warm-white strips along the tops of room A's north and south walls | room A's floor 225,210,175 looking down; room B by the door 64,54,41, deep in it 24 | room A's floor 173-174,163-164,138-139, dimmer, as the run's light now takes the place of the strips' own light where it added to it; room B by the door 61-67,58-63,50-54, deep 23-24 |
| the same rooms lit light blue | room A's floor 161,199,207; room B by the door 62,54,43 | room A's floor 87,150-151,177-178, light blue on floor and walls; room B by the door 34-36,53-57,63-69, the light round the doorway blue too |
| a nine-strip wall run in rainbow over a white floor | the floor a block out near white, tinted (185,218,251 to 254,185,255) | the floor in the colours above it (1.21.11: 211,137,142 / 229,215,152 / 203,238,145 at three places), moving with them |
| a light-blue run ending at a torch in line with it | | the blocks stood in for the same with the torch as without it; the floor past the torch neutral (181-190 each channel), its light its own |
| Sodium and Iris with Complementary Reimagined r5.9.3 (1.21.1- and 1.21.11-neoforge); a red and a light-blue run on grey concrete | | Luminel draws nothing (backend none, standing in not drawn), Glowline places no lights; both runs keep their halo, faint on 1.21.1 (two pixels off the red strip 77,40,42) and stronger on 1.21.11 (115,45,50) |

Not checked: 26.3 under a shader pack (no Iris for NeoForge 26.3), the Fabric nodes, and the blocks a light stands in
for past 60 blocks from the camera, which `/luminel status` counts as standing in for none.

## Halos under a shadow pass, 16 Nov 2026

1.21.1-fabric with Iris 1.8.8 and Sodium 0.6.13 in its run/mods (through `--mods`, from Modrinth's Maven, Iris
1.8.14-beta.1 failed to apply a mixin and 1.8.8 lacked the libraries it bundles), Complementary Reimagined r5.9.3
with its entity shadows set to take block entities too (`ENTITY_SHADOW=2`; by default it leaves them out); a red run
on grey concrete at midnight, seen from above at a slant. Counted by a line logged for the look and taken out again,
the shadow pass hands each panel's runs over too, two hand-overs a panel each frame, both of which the halos drew
before (d970e75); drawn once now, as the main pass hands it over, in place round the strip (the play test `halo` held:
167 red beside the strip, 48 past the run's end). The copy the shadow pass placed by the moon's view fell outside the
camera's view, so the two pictures, before and after, look alike.

## Shader packs and renderers with Luminel, 17 Nov 2026

With Luminel 0.1.0-alpha.10 (794034a) beside Glowline (`--mods`), Sodium and Iris in the node's run/mods (Modrinth
builds checked by SHA-1 and SHA-512 against Luminel's pins: Sodium 0.8.14 and Iris 1.10.8 on 1.21.11-neoforge, with
NeoForge's validation layer off as Sodium needs; Sodium 0.9.2 and Iris 1.11.7 on 26.3-fabric), Complementary
Reimagined r5.9.3 on or Iris's shaders off; a fresh flat world at midnight.

| Node | Shaders | Seen |
|---|---|---|
| 1.21.11-neoforge | Complementary | Luminel stands down; the halo is Glowline's own at full strength, the floor a pixel off a red strip 169,53,61 against 41,35,39 past the run's end (dark: 23,22,31); the ghost and a chevron drawn in front of light blue stained glass, unmisted (ghost 251,244,228); `glows` and `halo` held, `ghost` and `chevron` not (below); nothing logged by Glowline or Luminel |
| 26.3-fabric | Complementary | the same: halo 171,53,62 against 41,35,39; ghost 238,225,199 on the glass; `glows` and `halo` held |
| 1.21.11-neoforge | off | Luminel draws: the play tests `luminel halo haze corner corner-snap crossfade capped fades corner-fades ghost-colour ghost-glass glows ghost chevron`, 23 readings, all held |
| 26.3-fabric | off | `luminel halo haze crossfade capped ghost-colour ghost-glass chevron` held |

On 1.21.11-neoforge under Complementary, anything that glints held in the hand crashes the game in Iris's shadow pass
(`Missing sampler Sampler1`, from Iris's `ShadowRenderer.renderShadows`): a vanilla enchanted golden apple alike, with
Glowline loaded, with or without Luminel (never played without Glowline), seen in a development client; there the light
reel, which glints while it lays, crashed it as it started laying, failing the play test `chevron`; and the play test
`ghost`, played in daylight on white concrete, read the spot only 2 redder with the red ghost than without (154,148,148
against 148,144,142), short of its bar, under the pack's grading. On 26.3-fabric the enchanted apple held is drawn
without a fault. Not played: a production install, the other packs, Iris on the other nodes.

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

# Smart Light Overlay - Detailed Guide

Client-side Fabric mod for MC 26.4. Scans nearby blocks for hostile-mob
spawn candidates and draws a colored light-level number (or dot) flat on top
of each one, in the style of Light Level Overlay Reloaded / Lighty / MiniHud,
with dimension-aware coloring. Older releases built for MC 26.3 and 26.2 are
still available on the [Releases](../../../releases) page for anyone not yet
on 26.4.

## Installation

1. Install Fabric Loader for MC 26.4.
2. Install **Fabric API**.
3. Optionally install **Cloth Config API** - it provides the in-game config
   screen. Without it the mod still runs; use the standalone editor (see
   "Config editor without Cloth Config" below) or edit
   `config/smartlightoverlay.json` by hand.
4. Optionally install **Mod Menu** for an in-game config entry point;
   without it, edit `config/smartlightoverlay.json` directly.
5. Drop the mod jar from [Releases](../../../releases) into your `mods/` folder.

## Config editor without Cloth Config

[`tools/config-editor.html`](../tools/config-editor.html) is a single
self-contained HTML file with the same tabs, labels and tooltips as the Cloth
Config screen (dependent settings are hidden until the setting they depend on
is on). Download it from the repository, open it in any browser, then
**Open config...** (or drop the file onto the page) and pick
`config/smartlightoverlay.json` from your Minecraft folder.

- Chrome/Edge can save straight back to the opened file with **Save**.
  Firefox/Safari cannot, so use **Download copy** and replace the original
  file with it.
- The mod only reads the file at startup, so close the game first or restart
  it afterwards.
- Values outside the allowed range are corrected the way the mod does when
  loading; keys the editor does not know are kept as they are.

## Toggling it on/off

**O** (default) toggles the overlay for whichever dimension you are currently
in, and confirms with a short message above your hotbar. The Overworld/End
and the Nether have **separate** switches, so you can leave it running in one
and off in the other.

If **Auto-toggle via held light source** is on, both switches and the keybind
are bypassed entirely: the overlay is shown only while you hold a
light-emitting block item (torch, lantern, glowstone, ...) in either hand,
and hidden the moment you switch to something else. The keybind still flips
the underlying switch, but nothing visible happens, which is why the toggle
message stays silent in that mode.

## What actually gets a number

A block only gets marked if a hostile mob could really spawn there. The mod
uses vanilla's own rules, not an approximation:

- The floor below must pass `BlockState.isValidSpawn`, checked against both a
  normal mob (zombie) and a fire-immune one (wither skeleton). Many blocks
  override the plain "is it solid" logic entirely: glass, tinted glass,
  bedrock, barriers and trapdoors are never valid no matter how sturdy they
  look, soul sand and redstone lamps always are, and magma blocks count only
  for fire-immune mobs - which is why they still get marked here.
- The block itself and the one above it must both be passable, matching
  `NaturalSpawner.isValidEmptySpawnBlock`: not a full cube, not a fluid, not
  a redstone signal source, and not tagged `prevent_mob_spawning_inside`.
  That last tag is what correctly excludes rails; the signal-source rule is
  what excludes redstone dust, repeaters, comparators and redstone torches.

Because a valid spawn floor is required, **water never gets a number** - see
the light line section below for how to cover that case.

## Colors

Colors are severity tiers, not fixed per light level, and the tiers differ by
dimension because the underlying spawn rules do.

**Overworld and End:**

| Color | Meaning |
|---|---|
| **Red** | Spawns at any time of day |
| **Orange** | Night-only - safe now, dangerous once sky light drops |
| **Green** | Cannot spawn |

**Nether** (no sky light, so there is no genuinely safe tier - every valid
candidate gets a color):

| Color | Meaning |
|---|---|
| **Blue** | Light 0-7, every mob |
| **Red** | Light 8-11, most mobs |
| **Orange** | Light 12-15, only a few mobs |

**Display mode** filters which tiers are actually drawn, and is configured
separately for Overworld/End and for the Nether:

- **ALL** - every candidate, including safe ones.
- **ORANGE_AND_RED** - hides the safest tier. Default in the Overworld/End.
- **RED_ONLY** - only the most dangerous tier.

The Nether defaults to ALL because nothing there is ever truly safe. Note the
option names are tier names, not literal colors: in the Nether,
ORANGE_AND_RED shows the red and blue tiers and hides orange, and RED_ONLY
shows only blue.

## Custom thresholds

Off by default - the tiers above are real vanilla spawn rules, not a plain
"light level X or below" cutoff (the Overworld/End ones also depend on sky
light). Turn on **Use custom thresholds** on the **Thresholds** tab to
replace that with your own block-light cutoffs instead: two per category
(Overworld/End and Nether), each an "at or below" value for that tier
("red at or below 8" means block light 0-8 is red).

This is an intentional trade-off, not a more-accurate mode: it drops the
sky-light distinction entirely (so the End no longer collapses to a two-tier
red/green split - it gets the full three-tier Overworld/End split like
everywhere else once custom thresholds are on) in exchange for a simple,
fully self-defined meter. Turning the switch back off returns to real
spawn-accurate coloring immediately, with your custom numbers kept but
unused. The Nether's real tiers already are a pure block-light cutoff
(7/11), so its custom defaults start out identical to the built-in ones;
the Overworld/End defaults are just a reasonable starting point, since
there is no cutoff that exactly reproduces the sky-light-aware original.

## Scanning and performance

- **Render distance** (default 20 blocks) - a sphere around you, not a
  cylinder. This is the single biggest performance lever.
- **Scan interval** (default 10 ticks) - how often the candidate list is
  rebuilt. It also rescans immediately whenever you move to a different
  block, so a high interval mostly costs you freshness while standing still.

Only the expensive structural check (floor validity and clearance) runs on
that interval. Light levels are re-read every frame, because the light engine
takes a few ticks to settle after you place or break a block, and caching a
mid-propagation value made numbers briefly show a wrong color that then stuck
until the next scan.

Scanning follows the **camera**, not the player entity, so freecam-style mods
work correctly - the overlay follows where you are actually looking rather
than staying pinned to your stationary body.

## Appearance

- **Numbers or dots** - the light-level digit, or a plain colored square if
  you find the numbers visually busy. Dots are sized independently.
- **Text scale** - size multiplier for whichever of those you are using.
- **Bright mode** - lightens the colors toward white and adds an outline,
  drop shadow and background box, MiniHud-style, for much stronger contrast
  against busy terrain. Purely cosmetic.
- **Number orientation** - which way the numbers read on the ground:
  - `FACING_NORTH` (default), `FACING_EAST`, `FACING_SOUTH`, `FACING_WEST`
    pin them to a fixed compass direction. Each is named for the direction
    you would be facing when the numbers look upright.
  - `FOLLOW_PLAYER_SNAPPED` re-orients them as you turn, snapped to quarter
    turns, so they hold still while you look around and only flip when you
    cross a diagonal.
  - `FOLLOW_PLAYER_SMOOTH` re-orients continuously: always perfectly upright,
    but visibly rotating as you turn.

  This has no visible effect in dot mode - a square looks the same at every
  angle.
- **What to show** - which raw light quantity the number represents:
  `BLOCK` (default - what the spawn/crop coloring is actually about),
  `SKY`, or `BOTH`. `BOTH` draws two shrunk lines per marker, sky on top
  (`S8`) and block below (`B13`) - useful on the crop overlay in particular,
  since an open-sky farm's combined light is dominated by sky light (always
  15 with a clear view up, day or night) and hides what the block light
  actually is underneath it. This never changes the coloring, only the
  number - severity and crop-growth thresholds always use their own correct
  quantities regardless of what is displayed. No effect in dot mode.
- **Label the two lines (S/B)** - on by default, only relevant when **What
  to show** is `BOTH`. Prefixes the two lines/quads with `S`/`B` so it's
  clear which is which, matching the light line's `S8|B13`. In `STABLE`/
  `EXPERIMENTAL_FOG_FREE` this is a plain text prefix; in
  `EXPERIMENTAL_TEXTURE_ATLAS` it instead swaps in two dedicated
  pre-rendered texture atlases (that pipeline draws plain textured quads,
  not text, so it can't compose an arbitrary letter onto a digit at draw
  time). Turning it off falls back to two identical, unlabeled numbers
  told apart only by position (sky above, block below).

## The on-screen light line

Off by default. Turn on **Light line - show on screen** and you get a small
always-visible line reading `Light: 7`, showing the block light at the block
you are standing in, colored by the same severity tiers as the overlay. The
options below it do nothing until that switch is on.

**What to show** works the same way as the world overlay's option above:
`BLOCK` (default), `SKY`, or `BOTH` - which draws `Light: S8|B13` on one
line instead of a single number.

**Why it exists:** the overlay needs a valid spawn floor, so it can never
mark water. But Drowned spawn in water gated by *exactly* the same light
check as land mobs - `Drowned.checkDrownedSpawnRules` delegates to
`Monster.isDarkEnoughToSpawn`, the same function zombies use. Swim into the
water you are spawnproofing and this line tells you what the overlay
structurally cannot.

It samples the same block vanilla's F3 light line does - the block containing
the camera entity - so it follows the camera rather than the player where
those differ.

**One deliberate difference from F3:** F3's light number is the combined
value with sky darkening forced off, so a sunlit pond reads a reassuring `15`
at noon *and* still reads `15` at midnight. This line defaults to showing the
block-light component instead - the part you actually control by placing
light sources - and lets the color carry the sky-light story, so orange
means "only safe while it is daylight up there". Set **What to show** to
`SKY` or `BOTH` if you want F3's combined picture (or both numbers) back.

Positioning uses an anchor plus an inward offset rather than raw screen
coordinates, so the line keeps its place when you resize the window or change
GUI scale. Six anchors are available (three along the top, three along the
bottom), each with its own X/Y offset, a scale multiplier, and an optional
semi-opaque background plate for legibility. The line hides itself with F1
and while the F3 overlay is up.

## Crop growth overlay

Off by default. Turn on **Show crop growth overlay** on the **Crops** tab and
every farmland block in range gets marked green, orange, or red - and it also
needs the spawn overlay's own master visibility on (per-dimension switch/
keybind, or the held-light-source auto-toggle): this is a second layer drawn
alongside the spawn overlay, not a fully separate always-on one.

This checks vanilla's real rules, which turn out to be two different
thresholds, not one:

| Color | Meaning |
|---|---|
| **Green** | Light ≥9 - plantable and actively grows |
| **Orange** | Light 8 - plantable/survives, but never grows at this level |
| **Red** | Light ≤7 - too dark for a crop to even survive here |

`CropBlock.hasSufficientLight` (≥8) gates whether a crop *survives* at all
(`canSurvive` - below this it dies/can't be placed); a separate check inside
`CropBlock.randomTick` itself (≥9) gates whether it actually *grows* on a
given tick. An earlier build only checked the lower (survival) threshold,
which colored a one-light-level-wide ring green that actually never grows -
easy to miss without the two compared side by side.

Both checks read the combined light level with sky-darkening forced off,
**measured at the crop's own position** (one block above the farmland), not
the farmland block itself and not any block further up. "Sky-darkening
forced off" is also why crops planted under open sky keep growing at night:
the check always evaluates as if it were full daylight, unlike mob spawning,
which cares about the actual current darkness.

Coloring always uses the real combined light regardless of **What to show**
(see Appearance above) - that setting only changes which number(s) are
*displayed*. It defaults to block light, same as the spawn overlay, which on
an open-sky farm is easy to misread: sky light there is always 15 (day or
night, with a clear view up), so the combined value the color is based on
can be 15 even where block light is 0. Set **What to show** to `SKY` or
`BOTH` on the crop overlay specifically if you want to see what is actually
driving the color. Marks farmland whether or not it currently has a crop
planted, since the check position is identical either way. Uses the same
render distance, scan interval, and appearance settings (numbers/dots, text
scale, bright mode, rendering pipeline) as the spawn overlay - there is no
separate set for this one.

## Rendering pipeline (advanced)

**Leave this on `STABLE` unless you have a specific reason not to.**

`STABLE` has one cosmetic quirk: numbers and dots can shift to a brighter,
more saturated color depending on which way you are looking, most obviously
in the Nether. That is fog blending inside Minecraft's own text renderer. The
two experimental options exist only to work around it, and each brings its
own trade-offs.

- **`STABLE`** (default, recommended) - Minecraft's normal text renderer. Has
  the view-angle color shift; everything else about it is well-tested.
- **`EXPERIMENTAL_FOG_FREE`** - no color shift, but it renders incorrectly
  *and* disrupts other mods' world text (MiniHud in particular) whenever a
  shader pack is active. It detects Iris/Oculus and falls back to `STABLE`
  while a pack is in use, so **if you play with shaders this option does
  nothing for you**.
- **`EXPERIMENTAL_TEXTURE_ATLAS`** - draws the markers as plain textured
  images instead of text, so there is no color shift by construction and it
  works with shader packs. Two caveats: it ignores the outline and drop
  shadow half of **Bright mode** (only the background box carries over), and
  its marker sizes are tuned separately from the text modes, so **Text scale
  will not match** what the other two modes do at the same value.

If anything looks broken after changing this, set it back to `STABLE` - that
path is completely unaffected by the other two.

## Troubleshooting

**Nothing is drawn at all.** Check the per-dimension switch for the dimension
you are in (press **O**), and check that **Auto-toggle via held light source**
is off, or that you are actually holding a light source. In the Overworld the
default display mode also hides safe spots, so a well-lit base correctly
shows nothing.

**The light line does not appear.** It has its own master switch, **Light
line - show on screen**, separate from the overlay's. Setting an anchor or
offset alone does nothing. It also hides while the F3 overlay is open.

**Numbers change color as I turn.** Known `STABLE` quirk - see the rendering
pipeline section above.

**Numbers look wrong or vanish with shaders on.** Set the rendering pipeline
back to `STABLE`, or try `EXPERIMENTAL_TEXTURE_ATLAS`.

**It is costing me FPS.** Lower **Render distance** first; it is a spherical
volume, so the cost grows fast. Raising **Scan interval** helps second.

**My custom thresholds aren't doing anything.** Check **Use custom
thresholds** on the **Thresholds** tab is actually on - the four number
fields do nothing while it's off.

**The crop overlay isn't marking anything.** It only marks farmland blocks
themselves, not dirt or grass - till the ground first. It also needs the
spawn overlay's own master visibility on (per-dimension switch/keybind, or
the held-light-source auto-toggle) - its own switch alone isn't enough. It
also shares **Render distance** with the spawn overlay, so it won't reach
further out than that.

## License

MIT - see [LICENSE](../LICENSE).

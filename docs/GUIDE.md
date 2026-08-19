# Smart Light Overlay - Detailed Guide

Client-side Fabric mod for MC 26.2. Scans nearby blocks for hostile-mob
spawn candidates and draws a colored light-level number (or dot) flat on top
of each one, in the style of Light Level Overlay Reloaded / Lighty / MiniHud,
with dimension-aware coloring.

## Installation

1. Install Fabric Loader for MC 26.2.
2. Install **Fabric API**.
3. Install **Cloth Config API** (required - the config screen depends on it).
4. Optionally install **Mod Menu** for an in-game config entry point;
   without it, edit `config/smartlightoverlay.json` directly.
5. Drop the mod jar from [Releases](../../../releases) into your `mods/` folder.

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

## The on-screen light line

Off by default. Turn on **Light line - show on screen** and you get a small
always-visible line reading `Light: 7`, showing the block light at the block
you are standing in, colored by the same severity tiers as the overlay. The
four other **Light line** options do nothing until that switch is on.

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
at noon *and* still reads `15` at midnight. This line shows the block-light
component instead - the part you actually control by placing light sources -
and lets the color carry the sky-light story, so orange means "only safe
while it is daylight up there".

Positioning uses an anchor plus an inward offset rather than raw screen
coordinates, so the line keeps its place when you resize the window or change
GUI scale. Six anchors are available (three along the top, three along the
bottom), each with its own X/Y offset, a scale multiplier, and an optional
semi-opaque background plate for legibility. The line hides itself with F1
and while the F3 overlay is up.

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

## License

MIT - see [LICENSE](../LICENSE).

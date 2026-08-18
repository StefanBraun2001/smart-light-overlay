# Smart Light Overlay

Client-side Fabric mod. Scans nearby blocks for hostile-mob spawn candidates
and draws a colored, floating light-level number (or dot) flat on top of
each one - a Light Level Overlay Reloaded / Lighty / MiniHud-style overlay,
with dimension-aware coloring and a few extra options.

Current build: **A0.2.2** (alpha), **MC 26.2 only**. Grab a built jar from the
[Releases](../../releases) page, or build from source with `./gradlew build`
inside `26.2/`.

**GitHub releases only** - this mod is not published on Modrinth and there
are no plans to.

## Install

Needs Fabric Loader + **Fabric API**. Also install **Cloth Config API**
(required) and, optionally, **Mod Menu**.

## Features

- **Spawn-accurate scanning**: a block only gets a number if a hostile mob
  could actually spawn there - real vanilla `isValidSpawn`/clearance rules
  (checked against both a normal mob and a fire-immune one, so e.g. magma
  blocks still count), not just "is the floor solid". Glass, tinted glass,
  bedrock, trapdoors used as a floor, and similar are correctly excluded;
  thin obstructions like the top half of a trapdoor correctly don't block
  clearance.
- **Dimension-aware coloring**, by severity tier rather than a fixed color:
  - Overworld/End: **red** (spawns any time of day), **orange** (night-only,
    once sky light drops), **green** (can't spawn).
  - Nether (no sky light, so no "safe" tier - every candidate is colored):
    **blue** (light ≤7, every mob), **red** (8-11, most mobs), **orange**
    (12-15, only a few mobs).
- **Display mode**, split separately for Overworld/End vs. Nether: show
  everything, hide the safe tier, or show only the most dangerous tier -
  independently configurable per dimension category (e.g. hide safe spots
  in the Overworld but show everything in the Nether, where nothing is ever
  truly safe).
- **Per-dimension enable switches**: separate on/off for Overworld/End vs.
  Nether, so you can leave one on and the other off.
- **Auto-toggle via held light source**: optionally show the overlay only
  while holding a light-emitting item (torch, lantern, glowstone, ...) in
  either hand, bypassing the manual switches entirely while active.
- **Keybind** (default **O**) to toggle the overlay for your current
  dimension, with a short confirmation message above the hotbar.
- **Numbers or dots**: switch between the light-level digit and a plain
  colored square, independently sized.
- **Number orientation**: pin the numbers to a fixed compass direction
  (named for the direction you'd be facing when they read upright), or have
  them follow your view so they're always upright - either snapped to
  quarter turns, so they only flip when you cross a diagonal, or rotating
  smoothly with you. Dots are square, so this doesn't affect them.
- **On-screen light readout** (optional, off by default): a small
  configurable `Light: x` line showing the block light at the block you're
  standing in - the same block vanilla's F3 light line reports on - colored
  by the same severity tiers as the overlay. Anchor it to any screen corner
  or edge with your own offset, scale, and optional background plate. Mainly
  useful for **water**: the overlay never draws there (water has no spawnable
  floor), but Drowned spawn in it under exactly the same light rules as land
  mobs, so swim in and read the line.
- **Bright mode**: lightens the colors toward white and adds an outline,
  drop shadow, and background box for much stronger contrast against busy
  terrain (MiniHud-style).
- Configurable render distance (spherical, default 20 blocks), scan
  interval, and text scale.
- Real depth-tested, flat world-space rendering - numbers are occluded by
  terrain and shrink with distance, like a real object lying on the ground,
  not a flat HUD overlay drawn through walls.
- Cloth Config screen + Mod Menu entry.

## Rendering pipeline (advanced - read before touching)

The config has a **Rendering pipeline** setting with three options. **Leave it
on `STABLE` unless you have a specific reason not to.** The two experimental
options exist to work around one cosmetic quirk in `STABLE` - numbers/dots can
shift to a brighter, more saturated color depending on which way you're looking
(fog blending in Minecraft's own text renderer, most noticeable in the Nether) -
and each brings its own trade-offs:

- `STABLE` (default): Minecraft's normal text renderer. Has the view-angle
  color shift. Everything else about it is well-tested.
- `EXPERIMENTAL_FOG_FREE`: no color shift, but it renders incorrectly *and*
  disrupts other mods' world text (MiniHud in particular) whenever a shader
  pack is active, so it automatically falls back to `STABLE` while Iris/Oculus
  reports one in use. In other words: it does nothing for you if you play with
  shaders.
- `EXPERIMENTAL_TEXTURE_ATLAS`: draws the markers as plain textured images
  instead of text, so there's no color shift by construction and it works with
  shader packs. It ignores the outline/drop-shadow half of **Bright mode**
  (only the background box carries over), and the marker sizes are tuned
  separately from the text modes, so `Text scale` will not match what the other
  two modes do at the same value.

If anything looks broken after changing this setting, set it back to `STABLE` -
that path is unaffected by the other two.

## Building from source

```
cd 26.2
./gradlew build
```

Built jar lands in `26.2/build/libs/`. Needs JDK 25.

## AI disclosure

This mod's code was generated by Claude (Sonnet 5 and Opus 5), based on feature
requests and iterative feedback (including in-game screenshots) from the
repository owner.

## License

MIT - see [LICENSE](LICENSE).

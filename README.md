# Smart Light Overlay

Client-side Fabric mod. Scans nearby blocks for hostile-mob spawn candidates
and draws a colored, floating light-level number (or dot) flat on top of
each one - a Light Level Overlay Reloaded / Lighty / MiniHud-style overlay,
with dimension-aware coloring and a few extra options.

Current source: **A0.2.8** (alpha), **MC 26.4 only** - not yet in-game tested on
26.4. The newest release on the [Releases](../../releases) page is the MC 26.3
build; older MC 26.2 builds stay published there for anyone still on that
version, but are no longer developed. Build from source with
`./gradlew build` inside `26.4/`. See [docs/GUIDE.md](docs/GUIDE.md) for a full
walkthrough of every option.

> **The 26.3 build (A0.2.8) had not been thoroughly tested either.** The 26.4
> source port reworks the custom render pipelines for the new render-pass
> layouts, so all three rendering pipelines still need to be exercised in game.
> Please report anything that looks wrong.

**GitHub releases only** - this mod is not published on Modrinth and there
are no plans to.

## Install

Needs Fabric Loader + **Fabric API**. Optionally install **Cloth Config API**
(for the in-game settings screen) and **Mod Menu**. Without Cloth Config the
mod runs normally; change settings with the standalone
[config editor](tools/config-editor.html) (one HTML file, works in any browser
on any OS - open it, load `config/smartlightoverlay.json`, edit, save) or edit
the JSON by hand.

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
- **Custom thresholds** (optional, off by default): replace the vanilla-
  accurate tiers above with your own block-light cutoffs, set separately for
  Overworld/End and Nether - e.g. "anything light level 8 or below is red".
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
  configurable `Light: x` line showing the light at the block you're standing
  in - the same block vanilla's F3 light line reports on - colored by the
  same severity tiers as the overlay. Anchor it to any screen corner or edge
  with your own offset, scale, and optional background plate. Mainly useful
  for **water**: the overlay never draws there (water has no spawnable
  floor), but Drowned spawn in it under exactly the same light rules as land
  mobs, so swim in and read the line.
- **Sky/block/both display**: both the world overlay's numbers and the
  on-screen light line default to showing block light, but can be switched
  to sky light instead, or both at once (`S8|B13` on the line, two shrunk
  stacked lines on the ground markers) - useful since sky light alone often
  reads a flat 15 outdoors, day or night, masking whatever block light is
  actually doing.
- **Crop growth overlay** (optional, off by default): marks every farmland
  block in range **green** (grows), **orange** (survives but never grows),
  or **red** (too dark to survive) - vanilla actually gates those with two
  different thresholds (≥9 vs ≥8), measured at the crop's own position,
  sky-darkening forced off so it stays accurate at night too.
- **Bright mode**: lightens the colors toward white and adds an outline,
  drop shadow, and background box for much stronger contrast against busy
  terrain (MiniHud-style).
- Configurable render distance (spherical, default 20 blocks), scan
  interval, and text scale.
- Real depth-tested, flat world-space rendering - numbers are occluded by
  terrain and shrink with distance, like a real object lying on the ground,
  not a flat HUD overlay drawn through walls.
- Cloth Config screen + Mod Menu entry.

## Rendering pipeline (advanced)

There's a **Rendering pipeline** setting with three options. **Leave it on
`STABLE`** unless you have a specific reason not to - the two experimental
options work around one cosmetic quirk and each brings its own trade-offs.
[The guide](docs/GUIDE.md#rendering-pipeline-advanced) explains what they do
and when either is worth it.

## Building from source

```
cd 26.4
./gradlew build
```

Built jar lands in `26.4/build/libs/`. Needs JDK 25.

## AI disclosure

This mod's code was generated by Claude (Sonnet 5 and Opus 5), based on feature
requests and iterative feedback (including in-game screenshots) from the
repository owner.

## License

MIT - see [LICENSE](LICENSE).

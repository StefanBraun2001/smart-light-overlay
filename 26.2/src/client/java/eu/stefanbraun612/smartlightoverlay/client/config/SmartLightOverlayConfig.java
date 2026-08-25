package eu.stefanbraun612.smartlightoverlay.client.config;

import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;

@Config(name = "smartlightoverlay")
public class SmartLightOverlayConfig implements ConfigData {

	// --- Overlay ---

	// Severity-tier filter, not a literal color filter - see the lang-file tooltip
	// for how this maps onto the Nether's different (always-colored) tier scheme.
	public enum DisplayMode {
		ALL,
		ORANGE_AND_RED,
		RED_ONLY
	}

	// Kept separate per dimension category so e.g. safe/low-danger spots can be
	// hidden in the Overworld/End while still showing everything in the Nether
	// (where nothing is ever truly "safe" - see the DisplayMode Nether mapping above).
	public DisplayMode preferredModeOverworldEnd = DisplayMode.ORANGE_AND_RED;

	public DisplayMode preferredModeNether = DisplayMode.ALL;

	// Manual master switches, toggled by the keybind (whichever one applies to your
	// current dimension). Kept separate so the overlay can be left on in the
	// Overworld/End but off in the Nether, or vice versa. Both are ignored while
	// autoToggleViaHeldLightSource is true.
	public boolean overlayEnabledOverworldEnd = true;

	public boolean overlayEnabledNether = true;

	public boolean autoToggleViaHeldLightSource = false;

	// How far out the overlay scans/renders, in blocks, equally in every direction
	// (horizontal radius and vertical radius above/below the player).
	public int renderDistance = 20;

	public int scanIntervalTicks = 10;

	// --- Thresholds ---

	// Off by default: severity is derived from real vanilla spawn rules (see severityFor), which
	// aren't a plain "block light at or below X" cutoff - the Overworld/End tiers also depend on
	// sky light. Turning this on switches every dimension to a pure block-light cutoff instead,
	// trading spawn-accuracy for a simple, fully user-defined light meter.
	public boolean useCustomThresholds = false;

	// Nether's real severity tiers already are pure block-light cutoffs (7/11 - see severityFor),
	// so these two default to exactly that: turning the master switch on reproduces the current
	// Nether coloring unchanged until you actually move the sliders.
	public int netherCustomBlueAtOrBelow = 7;
	public int netherCustomRedAtOrBelow = 11;

	// Overworld/End's real tiers aren't reducible to a pure block-light cutoff (see above), so
	// these can only be a reasonable starting point, not an exact match for the non-custom default.
	public int oweCustomRedAtOrBelow = 0;
	public int oweCustomOrangeAtOrBelow = 7;

	// --- Appearance ---

	// Shared by the world overlay (overlayDisplayMode, below) and the on-screen light line
	// (lightHudMode, in the Light line section) - which raw light quantity to show as a number.
	// BLOCK/SKY show one plain number; BOTH shows both, prefixed to tell them apart (the light
	// line as "S8|B13" on one line, the world overlay as two stacked lines "S8"/"B13"). Doesn't
	// affect coloring - severity/crop-growth thresholds always use their own correct quantities
	// regardless of what's displayed.
	public enum LightDisplayMode {
		BLOCK,
		SKY,
		BOTH
	}

	// Multiplier on top of the renderer's base world-space text size. 1.0 = the mod's
	// default size; smaller/larger values shrink/grow the numbers rendered on the ground.
	public float textScale = 1.0f;

	public boolean showDotsInsteadOfNumbers = false;

	public boolean brightText = false;

	// Default BLOCK reproduces the original single-number display exactly. No effect in dot mode.
	public LightDisplayMode overlayDisplayMode = LightDisplayMode.BLOCK;

	// Only meaningful when overlayDisplayMode is BOTH. On (default) prefixes each line/quad with S
	// or B, same as the light line's "S8|B13". In STABLE/EXPERIMENTAL_FOG_FREE this is just a text
	// prefix; EXPERIMENTAL_TEXTURE_ATLAS instead swaps to two dedicated pre-rendered texture atlases
	// (light_level_numbers_sky.png/_block.png) since that pipeline can't compose arbitrary letters
	// with its digit-only glyph atlas - off falls back to two identical, unlabeled plain-digit
	// quads there.
	public boolean overlayBothModeLabels = true;

	// Which way the numbers read on the ground. The four fixed values are named for the direction
	// you'd be facing when a number looks upright; FOLLOW_PLAYER_* instead re-orient them as you
	// turn, so they're always upright from wherever you're standing. Only affects numbers - dots
	// are square and look identical at every angle.
	public enum NumberOrientation {
		FACING_NORTH,
		FACING_EAST,
		FACING_SOUTH,
		FACING_WEST,
		FOLLOW_PLAYER_SNAPPED,
		FOLLOW_PLAYER_SMOOTH
	}

	public NumberOrientation numberOrientation = NumberOrientation.FACING_NORTH;

	// Three ways to draw the numbers/dots, kept side by side rather than replacing one another -
	// see the lang tooltip for what each one is and why it exists. STABLE is the original,
	// thoroughly tested approach and stays the default; the other two are experimental fallback
	// options in case one turns out not to work for a given setup (shader pack, other mods, etc).
	public enum RenderPipelineMode {
		STABLE,
		EXPERIMENTAL_FOG_FREE,
		EXPERIMENTAL_TEXTURE_ATLAS
	}

	public RenderPipelineMode renderPipelineMode = RenderPipelineMode.STABLE;

	// --- Light line ---

	// On-screen readout of the block light at the block you're currently standing in - the same
	// block vanilla's F3 light line reports on. Off by default: it's an extra always-visible HUD
	// element, and the world overlay already covers every case except the ones it structurally
	// can't (water, most obviously, where nothing is ever drawn but Drowned still spawn).
	public boolean showLightHudLine = false;

	// Default BLOCK reproduces the original "Light: x" line exactly. See LightDisplayMode above.
	public LightDisplayMode lightHudMode = LightDisplayMode.BLOCK;

	// Anchor + inward offset rather than raw screen coordinates, so the line stays where you put
	// it across window resizes and GUI-scale changes.
	public enum HudAnchor {
		TOP_LEFT,
		TOP_CENTER,
		TOP_RIGHT,
		BOTTOM_LEFT,
		BOTTOM_CENTER,
		BOTTOM_RIGHT
	}

	public HudAnchor lightHudAnchor = HudAnchor.TOP_LEFT;

	public int lightHudOffsetX = 4;

	public int lightHudOffsetY = 4;

	public float lightHudScale = 1.0f;

	public boolean lightHudBackground = true;

	// --- Crops ---

	// A second layer drawn alongside the spawn overlay: marks farmland with the light level vanilla
	// actually checks for crop growth (at the crop's own position, not the block above it or the
	// farmland itself). Off by default, and only actually shows while the spawn overlay's own
	// master visibility is also on (per-dimension switches/keybind, or the held-light-source
	// auto-toggle) - see LightOverlayHud#tick. Uses the same render distance/scan interval/
	// appearance settings as the spawn overlay above rather than a separate set.
	public boolean showCropGrowthOverlay = false;
}

package eu.stefanbraun612.smartlightoverlay.client.config;

import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry;

@Config(name = "smartlightoverlay")
public class SmartLightOverlayConfig implements ConfigData {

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
	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.Gui.EnumHandler(option = ConfigEntry.Gui.EnumHandler.EnumDisplayOption.BUTTON)
	public DisplayMode preferredModeOverworldEnd = DisplayMode.ORANGE_AND_RED;

	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.Gui.EnumHandler(option = ConfigEntry.Gui.EnumHandler.EnumDisplayOption.BUTTON)
	public DisplayMode preferredModeNether = DisplayMode.ALL;

	// Manual master switches, toggled by the keybind (whichever one applies to your
	// current dimension). Kept separate so the overlay can be left on in the
	// Overworld/End but off in the Nether, or vice versa. Both are ignored while
	// autoToggleViaHeldLightSource is true.
	@ConfigEntry.Gui.Tooltip
	public boolean overlayEnabledOverworldEnd = true;

	@ConfigEntry.Gui.Tooltip
	public boolean overlayEnabledNether = true;

	@ConfigEntry.Gui.Tooltip
	public boolean autoToggleViaHeldLightSource = false;

	// How far out the overlay scans/renders, in blocks, equally in every direction
	// (horizontal radius and vertical radius above/below the player).
	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.BoundedDiscrete(min = 4, max = 48)
	public int renderDistance = 20;

	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.BoundedDiscrete(min = 1, max = 40)
	public int scanIntervalTicks = 10;

	// Multiplier on top of the renderer's base world-space text size. 1.0 = the mod's
	// default size; smaller/larger values shrink/grow the numbers rendered on the ground.
	@ConfigEntry.Gui.Tooltip
	public float textScale = 1.0f;

	@ConfigEntry.Gui.Tooltip
	public boolean showDotsInsteadOfNumbers = false;

	@ConfigEntry.Gui.Tooltip
	public boolean brightText = false;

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

	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.Gui.EnumHandler(option = ConfigEntry.Gui.EnumHandler.EnumDisplayOption.BUTTON)
	public NumberOrientation numberOrientation = NumberOrientation.FACING_NORTH;

	// On-screen readout of the block light at the block you're currently standing in - the same
	// block vanilla's F3 light line reports on. Off by default: it's an extra always-visible HUD
	// element, and the world overlay already covers every case except the ones it structurally
	// can't (water, most obviously, where nothing is ever drawn but Drowned still spawn).
	@ConfigEntry.Gui.Tooltip
	public boolean showLightHudLine = false;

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

	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.Gui.EnumHandler(option = ConfigEntry.Gui.EnumHandler.EnumDisplayOption.BUTTON)
	public HudAnchor lightHudAnchor = HudAnchor.TOP_LEFT;

	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.BoundedDiscrete(min = 0, max = 400)
	public int lightHudOffsetX = 4;

	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.BoundedDiscrete(min = 0, max = 400)
	public int lightHudOffsetY = 4;

	@ConfigEntry.Gui.Tooltip
	public float lightHudScale = 1.0f;

	@ConfigEntry.Gui.Tooltip
	public boolean lightHudBackground = true;

	// Three ways to draw the numbers/dots, kept side by side rather than replacing one another -
	// see the lang tooltip for what each one is and why it exists. STABLE is the original,
	// thoroughly tested approach and stays the default; the other two are experimental fallback
	// options in case one turns out not to work for a given setup (shader pack, other mods, etc).
	public enum RenderPipelineMode {
		STABLE,
		EXPERIMENTAL_FOG_FREE,
		EXPERIMENTAL_TEXTURE_ATLAS
	}

	@ConfigEntry.Gui.Tooltip
	@ConfigEntry.Gui.EnumHandler(option = ConfigEntry.Gui.EnumHandler.EnumDisplayOption.BUTTON)
	public RenderPipelineMode renderPipelineMode = RenderPipelineMode.STABLE;
}

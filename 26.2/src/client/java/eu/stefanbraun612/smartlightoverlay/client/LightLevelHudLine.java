package eu.stefanbraun612.smartlightoverlay.client;

import eu.stefanbraun612.smartlightoverlay.client.config.SmartLightOverlayConfig;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;

/**
 * A single always-on-screen line reporting the block light at the block you're standing in,
 * colored by the same severity tiers the world overlay uses.
 *
 * <p>Exists for the cases the world overlay structurally can't cover: it only draws on blocks that
 * pass a real vanilla spawn-eligibility check (solid floor below, passable non-fluid body), so
 * water never gets a number - yet Drowned spawn there, gated by exactly the same light check as
 * land mobs ({@code Drowned.checkDrownedSpawnRules} calls {@code Monster.isDarkEnoughToSpawn}).
 * Swim into the water you're proofing and this line tells you what the overlay can't.
 *
 * <p>The position sampled is deliberately identical to vanilla's own F3 light line
 * ({@code DebugEntryLight}): the block containing {@link Minecraft#getCameraEntity()}, so it
 * follows the camera rather than the player where those differ.
 *
 * <p>One deliberate difference from F3: F3 shows {@code getRawBrightness(pos, 0)}, the combined
 * light with sky darkening forced off, so a sunlit pond reads a reassuring 15 at noon and stays
 * reading 15 at midnight. This defaults to showing the block-light component instead - the part
 * you actually control when placing light sources - and lets the color carry the sky-light story
 * (orange means "only safe while it's daylight up there"). {@code lightHudMode} can switch to
 * showing sky light, or both side by side, if you want F3's combined picture back.
 */
public class LightLevelHudLine implements HudElement {

	private static final int BACKGROUND_COLOR = 0x90000000;
	// Breathing room between the text and the edge of its backdrop, in unscaled font pixels.
	private static final int BACKGROUND_PADDING = 2;

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		Minecraft client = Minecraft.getInstance();
		ClientLevel level = client.level;
		if (level == null) {
			return;
		}

		SmartLightOverlayConfig config = SmartLightOverlayClient.config();
		if (!config.showLightHudLine) {
			return;
		}
		// F1, and the full F3 overlay (which is already showing its own, more detailed light line).
		// Deliberately NOT DebugScreenOverlay#showDebugScreen: despite the name that returns true
		// whenever *any* individual debug entry is enabled, even with the F3 overlay closed, so on a
		// setup with persistent debug entries turned on it is permanently true and silently
		// suppressed this whole element. isOverlayVisible is the actual "F3 is up" flag.
		if (client.gui.hud.isHidden() || client.debugEntries.isOverlayVisible()) {
			return;
		}

		Entity camera = client.getCameraEntity();
		if (camera == null) {
			return;
		}

		BlockPos pos = camera.blockPosition();
		if (!level.hasChunkAt(pos)) {
			return;
		}

		int blockLight = level.getBrightness(LightLayer.BLOCK, pos);
		boolean nether = level.dimension() == Level.NETHER;
		// Coloring always uses block light regardless of lightHudMode - severity is a spawn-danger
		// concept, not a display concept, and stays tied to the same quantity the world overlay
		// colors by.
		LightOverlayHud.Severity severity = LightOverlayHud.severityFor(level, pos, blockLight, nether, config);
		int color = 0xFF000000 | LightOverlayHud.colorFor(severity, nether);

		Font font = client.font;
		int skyLight = level.getBrightness(LightLayer.SKY, pos);
		String line = switch (config.lightHudMode) {
			case BLOCK -> "Light: " + blockLight;
			case SKY -> "Light: " + skyLight;
			case BOTH -> "Light: S" + skyLight + "|B" + blockLight;
		};
		float scale = Math.max(0.05f, config.lightHudScale);
		int width = font.width(line);
		int height = font.lineHeight;

		float x = anchorX(config, graphics.guiWidth(), width * scale);
		float y = anchorY(config, graphics.guiHeight(), height * scale);

		// Translate then scale, so everything below (including the backdrop's padding) is expressed
		// in plain unscaled font pixels and scales together.
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		if (config.lightHudBackground) {
			graphics.fill(-BACKGROUND_PADDING, -BACKGROUND_PADDING, width + BACKGROUND_PADDING,
					height + BACKGROUND_PADDING, BACKGROUND_COLOR);
		}
		graphics.text(font, line, 0, 0, color);
		graphics.pose().popMatrix();
	}

	// Offsets are always measured inward from the anchored edge, so the same offset value means the
	// same visual gap whichever corner you pick.
	private static float anchorX(SmartLightOverlayConfig config, int guiWidth, float lineWidth) {
		return switch (config.lightHudAnchor) {
			case TOP_LEFT, BOTTOM_LEFT -> config.lightHudOffsetX;
			case TOP_CENTER, BOTTOM_CENTER -> (guiWidth - lineWidth) / 2f + config.lightHudOffsetX;
			case TOP_RIGHT, BOTTOM_RIGHT -> guiWidth - lineWidth - config.lightHudOffsetX;
		};
	}

	private static float anchorY(SmartLightOverlayConfig config, int guiHeight, float lineHeight) {
		return switch (config.lightHudAnchor) {
			case TOP_LEFT, TOP_CENTER, TOP_RIGHT -> config.lightHudOffsetY;
			case BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT -> guiHeight - lineHeight - config.lightHudOffsetY;
		};
	}
}

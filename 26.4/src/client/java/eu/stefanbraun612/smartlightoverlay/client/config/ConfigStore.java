package eu.stefanbraun612.smartlightoverlay.client.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Plain Gson load/save for config/smartlightoverlay.json, so the mod never needs Cloth
 * Config just to read its settings. Cloth Config (when installed) only supplies the screen.
 */
public final class ConfigStore {
	private static final Logger LOGGER = LoggerFactory.getLogger("smartlightoverlay");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	private static SmartLightOverlayConfig config = new SmartLightOverlayConfig();

	private ConfigStore() {
	}

	private static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("smartlightoverlay.json");
	}

	public static SmartLightOverlayConfig get() {
		return config;
	}

	public static void load() {
		Path file = path();
		if (!Files.exists(file)) {
			config = new SmartLightOverlayConfig();
			save();
			return;
		}
		try {
			SmartLightOverlayConfig loaded = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), SmartLightOverlayConfig.class);
			config = loaded != null ? loaded : new SmartLightOverlayConfig();
			sanitize(config);
			// Rewrite so fields added in newer versions show up in the file for hand-editing.
			save();
		} catch (Exception e) {
			LOGGER.warn("Could not read {} - using defaults. The broken file is kept as .broken until the next save overwrites the original.", file.getFileName(), e);
			try {
				Files.copy(file, file.resolveSibling(file.getFileName() + ".broken"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
			config = new SmartLightOverlayConfig();
		}
	}

	public static void save() {
		try {
			Files.writeString(path(), GSON.toJson(config), StandardCharsets.UTF_8);
		} catch (IOException e) {
			LOGGER.warn("Could not write {}", path().getFileName(), e);
		}
	}

	// Hand-edited JSON can hold unknown enum names (Gson turns those into null) or out-of-range
	// numbers - the Cloth screen used to be the only thing enforcing the ranges.
	private static void sanitize(SmartLightOverlayConfig c) {
		SmartLightOverlayConfig d = new SmartLightOverlayConfig();
		if (c.preferredModeOverworldEnd == null) c.preferredModeOverworldEnd = d.preferredModeOverworldEnd;
		if (c.preferredModeNether == null) c.preferredModeNether = d.preferredModeNether;
		if (c.overlayDisplayMode == null) c.overlayDisplayMode = d.overlayDisplayMode;
		if (c.numberOrientation == null) c.numberOrientation = d.numberOrientation;
		if (c.renderPipelineMode == null) c.renderPipelineMode = d.renderPipelineMode;
		if (c.lightHudMode == null) c.lightHudMode = d.lightHudMode;
		if (c.lightHudAnchor == null) c.lightHudAnchor = d.lightHudAnchor;
		c.renderDistance = clamp(c.renderDistance, 4, 48);
		c.scanIntervalTicks = clamp(c.scanIntervalTicks, 1, 40);
		c.oweCustomRedAtOrBelow = clamp(c.oweCustomRedAtOrBelow, 0, 15);
		c.oweCustomOrangeAtOrBelow = clamp(c.oweCustomOrangeAtOrBelow, 0, 15);
		c.netherCustomBlueAtOrBelow = clamp(c.netherCustomBlueAtOrBelow, 0, 15);
		c.netherCustomRedAtOrBelow = clamp(c.netherCustomRedAtOrBelow, 0, 15);
		c.lightHudOffsetX = clamp(c.lightHudOffsetX, 0, 400);
		c.lightHudOffsetY = clamp(c.lightHudOffsetY, 0, 400);
		if (!(c.textScale > 0.0f)) c.textScale = d.textScale;
		if (!(c.lightHudScale > 0.0f)) c.lightHudScale = d.lightHudScale;
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}

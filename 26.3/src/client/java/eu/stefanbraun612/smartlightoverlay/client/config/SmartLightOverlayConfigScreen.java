package eu.stefanbraun612.smartlightoverlay.client.config;

import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.ConfigHolder;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import me.shedaniel.clothconfig2.api.Requirement;
import me.shedaniel.clothconfig2.gui.entries.BooleanListEntry;
import me.shedaniel.clothconfig2.gui.entries.EnumListEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Hand-built (not annotation-generated) Cloth Config screen, so that fields can be
 * grouped into tabs and dependent fields can be hidden via Requirement - neither is
 * possible with AutoConfig's reflection-based screen generation.
 */
public class SmartLightOverlayConfigScreen {

	private static final String PREFIX = "text.autoconfig.smartlightoverlay.";

	private static Component option(String field) {
		return Component.translatable(PREFIX + "option." + field);
	}

	private static Component tooltip(String field) {
		return Component.translatable(PREFIX + "option." + field + ".@Tooltip");
	}

	private static Component category(String key) {
		return Component.translatable(PREFIX + "category." + key);
	}

	public static Screen build(Screen parent) {
		ConfigHolder<SmartLightOverlayConfig> holder = AutoConfig.getConfigHolder(SmartLightOverlayConfig.class);
		SmartLightOverlayConfig config = holder.getConfig();
		SmartLightOverlayConfig defaults = new SmartLightOverlayConfig();

		ConfigBuilder builder = ConfigBuilder.create()
				.setParentScreen(parent)
				.setTitle(Component.translatable(PREFIX + "title"))
				.setSavingRunnable(holder::save);
		ConfigEntryBuilder entryBuilder = builder.entryBuilder();

		// --- Overlay tab ---

		ConfigCategory overlay = builder.getOrCreateCategory(category("overlay"));

		overlay.addEntry(entryBuilder
				.startEnumSelector(option("preferredModeOverworldEnd"), SmartLightOverlayConfig.DisplayMode.class, config.preferredModeOverworldEnd)
				.setDefaultValue(defaults.preferredModeOverworldEnd)
				.setTooltip(tooltip("preferredModeOverworldEnd"))
				.setSaveConsumer(v -> config.preferredModeOverworldEnd = v)
				.build());

		overlay.addEntry(entryBuilder
				.startEnumSelector(option("preferredModeNether"), SmartLightOverlayConfig.DisplayMode.class, config.preferredModeNether)
				.setDefaultValue(defaults.preferredModeNether)
				.setTooltip(tooltip("preferredModeNether"))
				.setSaveConsumer(v -> config.preferredModeNether = v)
				.build());

		BooleanListEntry autoToggleViaHeldLightSource = entryBuilder
				.startBooleanToggle(option("autoToggleViaHeldLightSource"), config.autoToggleViaHeldLightSource)
				.setDefaultValue(defaults.autoToggleViaHeldLightSource)
				.setTooltip(tooltip("autoToggleViaHeldLightSource"))
				.setSaveConsumer(v -> config.autoToggleViaHeldLightSource = v)
				.build();
		overlay.addEntry(autoToggleViaHeldLightSource);

		overlay.addEntry(entryBuilder
				.startBooleanToggle(option("overlayEnabledOverworldEnd"), config.overlayEnabledOverworldEnd)
				.setDefaultValue(defaults.overlayEnabledOverworldEnd)
				.setTooltip(tooltip("overlayEnabledOverworldEnd"))
				.setSaveConsumer(v -> config.overlayEnabledOverworldEnd = v)
				.setDisplayRequirement(Requirement.isFalse(autoToggleViaHeldLightSource))
				.build());

		overlay.addEntry(entryBuilder
				.startBooleanToggle(option("overlayEnabledNether"), config.overlayEnabledNether)
				.setDefaultValue(defaults.overlayEnabledNether)
				.setTooltip(tooltip("overlayEnabledNether"))
				.setSaveConsumer(v -> config.overlayEnabledNether = v)
				.setDisplayRequirement(Requirement.isFalse(autoToggleViaHeldLightSource))
				.build());

		overlay.addEntry(entryBuilder
				.startIntField(option("renderDistance"), config.renderDistance)
				.setDefaultValue(defaults.renderDistance)
				.setTooltip(tooltip("renderDistance"))
				.setMin(4)
				.setMax(48)
				.setSaveConsumer(v -> config.renderDistance = v)
				.build());

		overlay.addEntry(entryBuilder
				.startIntField(option("scanIntervalTicks"), config.scanIntervalTicks)
				.setDefaultValue(defaults.scanIntervalTicks)
				.setTooltip(tooltip("scanIntervalTicks"))
				.setMin(1)
				.setMax(40)
				.setSaveConsumer(v -> config.scanIntervalTicks = v)
				.build());

		// --- Thresholds tab ---

		ConfigCategory thresholds = builder.getOrCreateCategory(category("thresholds"));

		BooleanListEntry useCustomThresholds = entryBuilder
				.startBooleanToggle(option("useCustomThresholds"), config.useCustomThresholds)
				.setDefaultValue(defaults.useCustomThresholds)
				.setTooltip(tooltip("useCustomThresholds"))
				.setSaveConsumer(v -> config.useCustomThresholds = v)
				.build();
		thresholds.addEntry(useCustomThresholds);

		thresholds.addEntry(entryBuilder
				.startIntField(option("oweCustomRedAtOrBelow"), config.oweCustomRedAtOrBelow)
				.setDefaultValue(defaults.oweCustomRedAtOrBelow)
				.setTooltip(tooltip("oweCustomRedAtOrBelow"))
				.setMin(0)
				.setMax(15)
				.setSaveConsumer(v -> config.oweCustomRedAtOrBelow = v)
				.setDisplayRequirement(Requirement.isTrue(useCustomThresholds))
				.build());

		thresholds.addEntry(entryBuilder
				.startIntField(option("oweCustomOrangeAtOrBelow"), config.oweCustomOrangeAtOrBelow)
				.setDefaultValue(defaults.oweCustomOrangeAtOrBelow)
				.setTooltip(tooltip("oweCustomOrangeAtOrBelow"))
				.setMin(0)
				.setMax(15)
				.setSaveConsumer(v -> config.oweCustomOrangeAtOrBelow = v)
				.setDisplayRequirement(Requirement.isTrue(useCustomThresholds))
				.build());

		thresholds.addEntry(entryBuilder
				.startIntField(option("netherCustomBlueAtOrBelow"), config.netherCustomBlueAtOrBelow)
				.setDefaultValue(defaults.netherCustomBlueAtOrBelow)
				.setTooltip(tooltip("netherCustomBlueAtOrBelow"))
				.setMin(0)
				.setMax(15)
				.setSaveConsumer(v -> config.netherCustomBlueAtOrBelow = v)
				.setDisplayRequirement(Requirement.isTrue(useCustomThresholds))
				.build());

		thresholds.addEntry(entryBuilder
				.startIntField(option("netherCustomRedAtOrBelow"), config.netherCustomRedAtOrBelow)
				.setDefaultValue(defaults.netherCustomRedAtOrBelow)
				.setTooltip(tooltip("netherCustomRedAtOrBelow"))
				.setMin(0)
				.setMax(15)
				.setSaveConsumer(v -> config.netherCustomRedAtOrBelow = v)
				.setDisplayRequirement(Requirement.isTrue(useCustomThresholds))
				.build());

		// --- Appearance tab ---

		ConfigCategory appearance = builder.getOrCreateCategory(category("appearance"));

		BooleanListEntry showDotsInsteadOfNumbers = entryBuilder
				.startBooleanToggle(option("showDotsInsteadOfNumbers"), config.showDotsInsteadOfNumbers)
				.setDefaultValue(defaults.showDotsInsteadOfNumbers)
				.setTooltip(tooltip("showDotsInsteadOfNumbers"))
				.setSaveConsumer(v -> config.showDotsInsteadOfNumbers = v)
				.build();
		appearance.addEntry(showDotsInsteadOfNumbers);

		appearance.addEntry(entryBuilder
				.startFloatField(option("textScale"), config.textScale)
				.setDefaultValue(defaults.textScale)
				.setTooltip(tooltip("textScale"))
				.setSaveConsumer(v -> config.textScale = v)
				.build());

		appearance.addEntry(entryBuilder
				.startBooleanToggle(option("brightText"), config.brightText)
				.setDefaultValue(defaults.brightText)
				.setTooltip(tooltip("brightText"))
				.setSaveConsumer(v -> config.brightText = v)
				.build());

		// Orientation has no visible effect in dot mode - a square looks the same at every angle.
		appearance.addEntry(entryBuilder
				.startEnumSelector(option("numberOrientation"), SmartLightOverlayConfig.NumberOrientation.class, config.numberOrientation)
				.setDefaultValue(defaults.numberOrientation)
				.setTooltip(tooltip("numberOrientation"))
				.setSaveConsumer(v -> config.numberOrientation = v)
				.setDisplayRequirement(Requirement.isFalse(showDotsInsteadOfNumbers))
				.build());

		appearance.addEntry(entryBuilder
				.startEnumSelector(option("renderPipelineMode"), SmartLightOverlayConfig.RenderPipelineMode.class, config.renderPipelineMode)
				.setDefaultValue(defaults.renderPipelineMode)
				.setTooltip(tooltip("renderPipelineMode"))
				.setSaveConsumer(v -> config.renderPipelineMode = v)
				.build());

		// No effect in dot mode - a dot has no number to show sky/block/both on.
		EnumListEntry<SmartLightOverlayConfig.LightDisplayMode> overlayDisplayMode = entryBuilder
				.startEnumSelector(option("overlayDisplayMode"), SmartLightOverlayConfig.LightDisplayMode.class, config.overlayDisplayMode)
				.setDefaultValue(defaults.overlayDisplayMode)
				.setTooltip(tooltip("overlayDisplayMode"))
				.setSaveConsumer(v -> config.overlayDisplayMode = v)
				.setDisplayRequirement(Requirement.isFalse(showDotsInsteadOfNumbers))
				.build();
		appearance.addEntry(overlayDisplayMode);

		// Only meaningful once overlayDisplayMode is actually BOTH (and dots are off).
		appearance.addEntry(entryBuilder
				.startBooleanToggle(option("overlayBothModeLabels"), config.overlayBothModeLabels)
				.setDefaultValue(defaults.overlayBothModeLabels)
				.setTooltip(tooltip("overlayBothModeLabels"))
				.setSaveConsumer(v -> config.overlayBothModeLabels = v)
				.setDisplayRequirement(Requirement.all(
						Requirement.isFalse(showDotsInsteadOfNumbers),
						Requirement.isValue(overlayDisplayMode, SmartLightOverlayConfig.LightDisplayMode.BOTH)))
				.build());

		// --- Light line tab ---

		ConfigCategory lightLine = builder.getOrCreateCategory(category("lightline"));

		BooleanListEntry showLightHudLine = entryBuilder
				.startBooleanToggle(option("showLightHudLine"), config.showLightHudLine)
				.setDefaultValue(defaults.showLightHudLine)
				.setTooltip(tooltip("showLightHudLine"))
				.setSaveConsumer(v -> config.showLightHudLine = v)
				.build();
		lightLine.addEntry(showLightHudLine);

		lightLine.addEntry(entryBuilder
				.startEnumSelector(option("lightHudMode"), SmartLightOverlayConfig.LightDisplayMode.class, config.lightHudMode)
				.setDefaultValue(defaults.lightHudMode)
				.setTooltip(tooltip("lightHudMode"))
				.setSaveConsumer(v -> config.lightHudMode = v)
				.setDisplayRequirement(Requirement.isTrue(showLightHudLine))
				.build());

		lightLine.addEntry(entryBuilder
				.startEnumSelector(option("lightHudAnchor"), SmartLightOverlayConfig.HudAnchor.class, config.lightHudAnchor)
				.setDefaultValue(defaults.lightHudAnchor)
				.setTooltip(tooltip("lightHudAnchor"))
				.setSaveConsumer(v -> config.lightHudAnchor = v)
				.setDisplayRequirement(Requirement.isTrue(showLightHudLine))
				.build());

		lightLine.addEntry(entryBuilder
				.startIntField(option("lightHudOffsetX"), config.lightHudOffsetX)
				.setDefaultValue(defaults.lightHudOffsetX)
				.setTooltip(tooltip("lightHudOffsetX"))
				.setMin(0)
				.setMax(400)
				.setSaveConsumer(v -> config.lightHudOffsetX = v)
				.setDisplayRequirement(Requirement.isTrue(showLightHudLine))
				.build());

		lightLine.addEntry(entryBuilder
				.startIntField(option("lightHudOffsetY"), config.lightHudOffsetY)
				.setDefaultValue(defaults.lightHudOffsetY)
				.setTooltip(tooltip("lightHudOffsetY"))
				.setMin(0)
				.setMax(400)
				.setSaveConsumer(v -> config.lightHudOffsetY = v)
				.setDisplayRequirement(Requirement.isTrue(showLightHudLine))
				.build());

		lightLine.addEntry(entryBuilder
				.startFloatField(option("lightHudScale"), config.lightHudScale)
				.setDefaultValue(defaults.lightHudScale)
				.setTooltip(tooltip("lightHudScale"))
				.setSaveConsumer(v -> config.lightHudScale = v)
				.setDisplayRequirement(Requirement.isTrue(showLightHudLine))
				.build());

		lightLine.addEntry(entryBuilder
				.startBooleanToggle(option("lightHudBackground"), config.lightHudBackground)
				.setDefaultValue(defaults.lightHudBackground)
				.setTooltip(tooltip("lightHudBackground"))
				.setSaveConsumer(v -> config.lightHudBackground = v)
				.setDisplayRequirement(Requirement.isTrue(showLightHudLine))
				.build());

		// --- Crops tab ---

		ConfigCategory crops = builder.getOrCreateCategory(category("crops"));

		crops.addEntry(entryBuilder
				.startBooleanToggle(option("showCropGrowthOverlay"), config.showCropGrowthOverlay)
				.setDefaultValue(defaults.showCropGrowthOverlay)
				.setTooltip(tooltip("showCropGrowthOverlay"))
				.setSaveConsumer(v -> config.showCropGrowthOverlay = v)
				.build());

		return builder.build();
	}
}

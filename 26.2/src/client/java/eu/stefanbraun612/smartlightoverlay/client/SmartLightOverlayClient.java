package eu.stefanbraun612.smartlightoverlay.client;

import com.mojang.blaze3d.platform.InputConstants;
import eu.stefanbraun612.smartlightoverlay.client.config.SmartLightOverlayConfig;
import me.shedaniel.autoconfig.AutoConfig;
import me.shedaniel.autoconfig.serializer.GsonConfigSerializer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;

public class SmartLightOverlayClient implements ClientModInitializer {
	public static final String MOD_ID = "smartlightoverlay";

	private static KeyMapping toggleKey;

	@Override
	public void onInitializeClient() {
		AutoConfig.register(SmartLightOverlayConfig.class, GsonConfigSerializer::new);

		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath(MOD_ID, "main"));

		toggleKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.smartlightoverlay.toggle",
				InputConstants.Type.KEYSYM,
				GLFW.GLFW_KEY_O,
				category
		));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleKey.consumeClick()) {
				SmartLightOverlayConfig config = config();
				if (isInNether(client)) {
					config.overlayEnabledNether = !config.overlayEnabledNether;
				} else {
					config.overlayEnabledOverworldEnd = !config.overlayEnabledOverworldEnd;
				}
				AutoConfig.getConfigHolder(SmartLightOverlayConfig.class).save();
			}
		});

		LightOverlayHud lightOverlayHud = new LightOverlayHud();
		LevelRenderEvents.COLLECT_SUBMITS.register(lightOverlayHud::render);
	}

	public static SmartLightOverlayConfig config() {
		return AutoConfig.getConfigHolder(SmartLightOverlayConfig.class).getConfig();
	}

	static boolean isInNether(Minecraft client) {
		ClientLevel level = client.level;
		return level != null && level.dimension() == Level.NETHER;
	}
}

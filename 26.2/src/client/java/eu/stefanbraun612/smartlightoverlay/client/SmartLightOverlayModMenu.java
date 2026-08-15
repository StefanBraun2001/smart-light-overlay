package eu.stefanbraun612.smartlightoverlay.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import eu.stefanbraun612.smartlightoverlay.client.config.SmartLightOverlayConfig;
import me.shedaniel.autoconfig.AutoConfigClient;

public class SmartLightOverlayModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> AutoConfigClient.getConfigScreen(SmartLightOverlayConfig.class, parent).get();
	}
}

package eu.stefanbraun612.smartlightoverlay.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import eu.stefanbraun612.smartlightoverlay.client.config.SmartLightOverlayConfigScreen;
import net.fabricmc.loader.api.FabricLoader;

public class SmartLightOverlayModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		// The screen class references Cloth Config, so it must not even be linked without it.
		if (!FabricLoader.getInstance().isModLoaded("cloth-config2")) {
			return parent -> null;
		}
		return SmartLightOverlayConfigScreen::build;
	}
}

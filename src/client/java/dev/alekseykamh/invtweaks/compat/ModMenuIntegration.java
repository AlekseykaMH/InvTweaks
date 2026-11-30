package dev.alekseykamh.invtweaks.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.alekseykamh.invtweaks.config.ConfigScreen;

/** Opens the mod's settings screen from the Mod Menu "Configure" button. */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return ConfigScreen::new;
	}
}

package dev.alekseykamh.invtweaks;

import com.mojang.blaze3d.platform.InputConstants;
import dev.alekseykamh.invtweaks.config.ConfigScreen;
import dev.alekseykamh.invtweaks.config.ModConfig;
import dev.alekseykamh.invtweaks.feature.DurabilityWarnings;
import dev.alekseykamh.invtweaks.feature.HandRefill;
import dev.alekseykamh.invtweaks.feature.RandomBlocks;
import dev.alekseykamh.invtweaks.feature.autocraft.AutoCraft;
import dev.alekseykamh.invtweaks.feature.autocraft.AutoCraftPanel;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class InvTweaksClient implements ClientModInitializer {
	public static final String MOD_ID = "invtweaks";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(id("main"));

	public static KeyMapping configKey;
	public static KeyMapping randomBlocksKey;
	public static KeyMapping repeatCraftKey;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitializeClient() {
		ModConfig.load();

		configKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.invtweaks.config", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, CATEGORY));
		randomBlocksKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.invtweaks.random_blocks", InputConstants.Type.KEYBOARD, InputConstants.KEY_G, CATEGORY));
		repeatCraftKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
			"key.invtweaks.repeat_craft", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, CATEGORY));

		ClientTickEvents.END_CLIENT_TICK.register(InvTweaksClient::onTick);

		HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, id("hud"), (graphics, delta) -> {
			Minecraft mc = Minecraft.getInstance();
			DurabilityWarnings.renderHud(graphics, mc);
			RandomBlocks.renderHud(graphics, mc);
		});

		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> DurabilityWarnings.protect(player));
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> DurabilityWarnings.protect(player));

		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (screen instanceof CraftingScreen || screen instanceof InventoryScreen) {
				AbstractContainerScreen<?> container = (AbstractContainerScreen<?>) screen;
				Screens.getWidgets(screen).add(new AutoCraftPanel(container));
				ScreenKeyboardEvents.afterKeyPress(screen).register((s, key) -> {
					if (repeatCraftKey.matches(key) && !isTyping(s)) {
						AutoCraft.repeatLast(mc);
					}
				});
				ScreenEvents.remove(screen).register(s -> AutoCraft.cancel());
				AutoCraft.onScreenOpened(mc, screen);
			}
		});
	}

	/** True when a text field (like the recipe book search) has focus, so hotkeys must not fire. */
	private static boolean isTyping(Screen screen) {
		GuiEventListener focused = screen.getFocused();
		while (focused instanceof ContainerEventHandler container && !(focused instanceof EditBox)) {
			focused = container.getFocused();
		}
		return focused instanceof EditBox;
	}

	private static void onTick(Minecraft mc) {
		while (configKey.consumeClick()) {
			mc.gui.setScreen(new ConfigScreen(mc.gui.screen()));
		}
		while (randomBlocksKey.consumeClick()) {
			if (mc.options.keyShift.isDown()) {
				RandomBlocks.toggleSelectedSlot(mc);
			} else {
				RandomBlocks.toggle(mc);
			}
		}
		while (repeatCraftKey.consumeClick()) {
			// Only used inside crafting screens; drain presses made in the world.
		}
		if (mc.player == null) {
			return;
		}
		HandRefill.tick(mc);
		DurabilityWarnings.tick(mc);
		AutoCraft.tick(mc);
	}
}

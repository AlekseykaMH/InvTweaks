package dev.alekseykamh.invtweaks.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;

/** Helpers that click slots the same way the vanilla client does, so servers see normal inventory actions. */
public final class InventoryClicks {
	private InventoryClicks() {
	}

	/**
	 * Converts a player {@link Inventory} index (0-8 hotbar, 9-35 main, 40 offhand)
	 * to a slot index of the player's own {@code InventoryMenu}.
	 */
	public static int inventoryToMenuSlot(int inventoryIndex) {
		if (inventoryIndex >= 0 && inventoryIndex < Inventory.SELECTION_SIZE) {
			return 36 + inventoryIndex;
		}
		if (inventoryIndex == Inventory.SLOT_OFFHAND) {
			return 45;
		}
		return inventoryIndex;
	}

	/**
	 * Swaps an inventory slot with a hotbar slot (or the offhand when {@code hotbarOrOffhand} is 40)
	 * using the vanilla "number key" swap. Only works while no other container is open.
	 */
	public static boolean swapIntoHotbar(int sourceInventoryIndex, int hotbarOrOffhand) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (player == null || mc.gameMode == null || player.containerMenu != player.inventoryMenu) {
			return false;
		}
		mc.gameMode.handleContainerInput(
			player.inventoryMenu.containerId,
			inventoryToMenuSlot(sourceInventoryIndex),
			hotbarOrOffhand,
			ContainerInput.SWAP,
			player);
		return true;
	}
}

package dev.alekseykamh.invtweaks.feature;

import dev.alekseykamh.invtweaks.config.ModConfig;
import dev.alekseykamh.invtweaks.util.InventoryClicks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * When the stack in the main hand or offhand runs out (last block placed, last food eaten,
 * tool broke), moves a matching stack from the inventory into that slot.
 */
public final class HandRefill {
	private static final ItemStack[] lastHotbar = new ItemStack[Inventory.SELECTION_SIZE];
	private static ItemStack lastOffhand = ItemStack.EMPTY;
	private static int lastSelected = -1;
	private static boolean dropKeyWasDown;
	private static boolean screenWasOpen;

	static {
		java.util.Arrays.fill(lastHotbar, ItemStack.EMPTY);
	}

	private HandRefill() {
	}

	public static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null) {
			return;
		}
		Inventory inventory = player.getInventory();
		int selected = inventory.getSelectedSlot();
		boolean dropKeyDown = mc.options.keyDrop.isDown();
		boolean screenOpen = mc.gui.screen() != null || player.containerMenu != player.inventoryMenu;

		boolean canAct = ModConfig.get().refillEnabled
			&& player.isAlive()
			&& !player.isSpectator()
			&& !screenOpen && !screenWasOpen
			&& !dropKeyDown && !dropKeyWasDown;

		if (canAct) {
			for (int slot : new int[] {selected, lastSelected}) {
				if (slot < 0 || slot >= Inventory.SELECTION_SIZE) {
					continue;
				}
				ItemStack before = lastHotbar[slot];
				if (!before.isEmpty() && inventory.getItem(slot).isEmpty()) {
					refill(inventory, before, slot, slot);
					break;
				}
			}
			if (ModConfig.get().refillOffhand && !lastOffhand.isEmpty() && player.getOffhandItem().isEmpty()) {
				refill(inventory, lastOffhand, Inventory.SLOT_OFFHAND, Inventory.SLOT_OFFHAND);
			}
		}

		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) {
			lastHotbar[i] = inventory.getItem(i).copy();
		}
		lastOffhand = player.getOffhandItem().copy();
		lastSelected = selected;
		dropKeyWasDown = dropKeyDown;
		screenWasOpen = screenOpen;
	}

	private static void refill(Inventory inventory, ItemStack used, int emptiedSlot, int swapButton) {
		boolean brokenTool = used.isDamageableItem();
		if (brokenTool && !ModConfig.get().refillBrokenTools) {
			return;
		}
		int source = findReplacement(inventory, used, emptiedSlot);
		if (source >= 0) {
			InventoryClicks.swapIntoHotbar(source, swapButton);
		}
	}

	/** Picks the best matching slot: main inventory before hotbar, exact match before same item. */
	private static int findReplacement(Inventory inventory, ItemStack used, int excludeSlot) {
		int best = -1;
		int bestScore = Integer.MIN_VALUE;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			if (i == excludeSlot) {
				continue;
			}
			ItemStack candidate = inventory.getItem(i);
			if (candidate.isEmpty() || !ItemStack.isSameItem(candidate, used)) {
				continue;
			}
			int score = 0;
			if (used.isDamageableItem()) {
				score += candidate.getMaxDamage() - candidate.getDamageValue();
				if (candidate.isEnchanted() == used.isEnchanted()) {
					score += 100_000;
				}
			} else {
				if (ItemStack.isSameItemSameComponents(candidate, used)) {
					score += 100_000;
				}
				score += candidate.getCount();
			}
			if (i >= Inventory.SELECTION_SIZE) {
				score += 10_000; // keep the rest of the hotbar layout intact
			}
			if (score > bestScore) {
				bestScore = score;
				best = i;
			}
		}
		return best;
	}
}

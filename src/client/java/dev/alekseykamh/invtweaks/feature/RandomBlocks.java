package dev.alekseykamh.invtweaks.feature;

import dev.alekseykamh.invtweaks.InvTweaksClient;
import dev.alekseykamh.invtweaks.config.ModConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;

import java.util.ArrayList;
import java.util.List;

/** Places a random block from the hotbar on every placement. Good for "noisy" walls and floors. */
public final class RandomBlocks {
	private static final RandomSource RANDOM = RandomSource.create();

	private RandomBlocks() {
	}

	public static void toggle(Minecraft mc) {
		ModConfig config = ModConfig.get();
		config.randomBlocks = !config.randomBlocks;
		ModConfig.save();
		if (mc.player != null) {
			// The overlay message is drawn right above the hotbar.
			mc.player.sendOverlayMessage(config.randomBlocks
				? Component.translatable("invtweaks.random.on", hintKeys(mc))
				: Component.translatable("invtweaks.random.off"));
		}
	}

	/** Sneak + the toggle key switches the selected hotbar slot in or out of random placement. */
	public static void toggleSelectedSlot(Minecraft mc) {
		if (mc.player == null) {
			return;
		}
		Integer slot = mc.player.getInventory().getSelectedSlot();
		List<Integer> excluded = ModConfig.get().randomExcludedSlots;
		boolean nowIncluded = excluded.remove(slot);
		if (!nowIncluded) {
			excluded.add(slot);
		}
		ModConfig.save();
		mc.player.sendOverlayMessage(Component.translatable(
			nowIncluded ? "invtweaks.random.slot_on" : "invtweaks.random.slot_off", slot + 1));
	}

	private static Component hintKeys(Minecraft mc) {
		return Component.literal(mc.options.keyShift.getTranslatedKeyMessage().getString() + " + "
			+ InvTweaksClient.randomBlocksKey.getTranslatedKeyMessage().getString());
	}

	public static void beforePlace(LocalPlayer player, InteractionHand hand) {
		if (!ModConfig.get().randomBlocks || hand != InteractionHand.MAIN_HAND) {
			return;
		}
		Inventory inventory = player.getInventory();
		if (!isEligible(player.getMainHandItem())) {
			return;
		}
		List<Integer> pool = eligibleSlots(inventory);
		if (pool.size() > 1) {
			inventory.setSelectedSlot(pool.get(RANDOM.nextInt(pool.size())));
		}
	}

	public static List<Integer> eligibleSlots(Inventory inventory) {
		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < Inventory.SELECTION_SIZE; i++) {
			if (!ModConfig.get().randomExcludedSlots.contains(i) && isEligible(inventory.getItem(i))) {
				slots.add(i);
			}
		}
		return slots;
	}

	private static boolean isEligible(ItemStack stack) {
		if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
			return false;
		}
		if (!ModConfig.get().randomFullBlocksOnly) {
			return true;
		}
		Block block = blockItem.getBlock();
		return !(block instanceof EntityBlock)
			&& block.defaultBlockState().isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	/** Marks the hotbar slots that take part in random placement. */
	public static void renderHud(GuiGraphicsExtractor graphics, Minecraft mc) {
		if (!ModConfig.get().randomBlocks || mc.player == null || mc.player.isSpectator()) {
			return;
		}
		int left = graphics.guiWidth() / 2 - 91;
		int y = graphics.guiHeight() - 24;
		for (int slot : eligibleSlots(mc.player.getInventory())) {
			int x = left + 3 + slot * 20;
			graphics.fill(x, y, x + 16, y + 2, 0xFFF2B544);
		}
	}
}

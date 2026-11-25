package dev.alekseykamh.invtweaks.feature;

import dev.alekseykamh.invtweaks.config.ModConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Warns when a held tool or worn armor piece is close to breaking. */
public final class DurabilityWarnings {
	private static final EquipmentSlot[] HAND_SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private static final EquipmentSlot[] ARMOR_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	/** Stage 0: fine, 1: low, 2: critical. Warnings fire when the stage goes up. */
	private record WarnState(Item item, int stage) {
	}

	private static final Map<EquipmentSlot, WarnState> states = new EnumMap<>(EquipmentSlot.class);
	private static final List<ItemStack> lowItems = new ArrayList<>();
	private static int ticks;

	private DurabilityWarnings() {
	}

	/** Number of watched items that are low right now. */
	public static int lowItemCount() {
		return lowItems.size();
	}

	public static int remaining(ItemStack stack) {
		return stack.getMaxDamage() - stack.getDamageValue();
	}

	public static int lowThreshold(ItemStack stack) {
		ModConfig config = ModConfig.get();
		int byPercent = (int) Math.ceil(stack.getMaxDamage() * config.warnPercent / 100.0);
		return Math.max(config.warnMinRemaining, byPercent);
	}

	public static int criticalThreshold(ItemStack stack) {
		return Math.max(3, lowThreshold(stack) / 4);
	}

	private static int stageOf(ItemStack stack) {
		if (stack.isEmpty() || !stack.isDamageableItem()) {
			return 0;
		}
		int left = remaining(stack);
		if (left <= criticalThreshold(stack)) {
			return 2;
		}
		return left <= lowThreshold(stack) ? 1 : 0;
	}

	public static void tick(Minecraft mc) {
		ticks++;
		LocalPlayer player = mc.player;
		lowItems.clear();
		if (player == null) {
			states.clear();
			return;
		}
		ModConfig config = ModConfig.get();
		if (config.toolWarnings) {
			for (EquipmentSlot slot : HAND_SLOTS) {
				check(mc, player, slot, false);
			}
		}
		if (config.armorWarnings) {
			for (EquipmentSlot slot : ARMOR_SLOTS) {
				check(mc, player, slot, true);
			}
		}
	}

	private static void check(Minecraft mc, LocalPlayer player, EquipmentSlot slot, boolean armor) {
		ItemStack stack = player.getItemBySlot(slot);
		int stage = stageOf(stack);
		WarnState previous = states.get(slot);
		boolean sameItem = previous != null && !stack.isEmpty() && previous.item() == stack.getItem();
		int previousStage = sameItem ? previous.stage() : 0;

		// Taking an already low item into the hand (or putting it on) warns again as a reminder.
		// Repeated hits with the same item only warn when it crosses the next stage.
		if (stage > previousStage) {
			warn(mc, player, stack, stage, armor);
		}
		states.put(slot, new WarnState(stack.isEmpty() ? null : stack.getItem(), stage));
		if (stage > 0) {
			lowItems.add(stack);
		}
	}

	private static void warn(Minecraft mc, LocalPlayer player, ItemStack stack, int stage, boolean armor) {
		ChatFormatting color = stage >= 2 ? ChatFormatting.RED : ChatFormatting.GOLD;
		String key = (armor ? "invtweaks.warn.armor" : "invtweaks.warn.tool") + (stage >= 2 ? ".critical" : "");
		player.sendOverlayMessage(Component.translatable(key, stack.getHoverName(), remaining(stack)).withStyle(color));
		if (ModConfig.get().warnSound) {
			float pitch = stage >= 2 ? 0.5f : (armor ? 0.8f : 1.0f);
			mc.getSoundManager().play(SimpleSoundInstance.forUI(
				(stage >= 2 ? SoundEvents.NOTE_BLOCK_PLING : SoundEvents.NOTE_BLOCK_BELL).value(), pitch, 1.0f));
		}
	}

	/** Cancels attacks and mining that would break the held tool, when protection is on. */
	public static InteractionResult protect(Player player) {
		if (!ModConfig.get().protectTools || !player.level().isClientSide() || player.isCreative()) {
			return InteractionResult.PASS;
		}
		ItemStack stack = player.getMainHandItem();
		if (stack.isDamageableItem() && remaining(stack) <= 1) {
			player.sendOverlayMessage(Component.translatable("invtweaks.warn.protected", stack.getHoverName())
				.withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}
		return InteractionResult.PASS;
	}

	/** Shows low items to the right of the hotbar with the uses left. Critical ones blink red. */
	public static void renderHud(GuiGraphicsExtractor graphics, Minecraft mc) {
		if (!ModConfig.get().warnHud || lowItems.isEmpty() || mc.player == null || mc.player.isSpectator()) {
			return;
		}
		int x = graphics.guiWidth() / 2 + 91 + 8;
		int y = graphics.guiHeight() - 19;
		boolean blinkOn = (ticks / 8) % 2 == 0;
		for (ItemStack stack : lowItems) {
			boolean critical = stageOf(stack) >= 2;
			int background = critical ? (blinkOn ? 0xB0C02020 : 0x60801010) : 0x70503000;
			graphics.fill(x - 1, y - 1, x + 17, y + 17, background);
			graphics.item(stack, x, y);
			graphics.itemDecorations(mc.font, stack, x, y, String.valueOf(remaining(stack)));
			x += 20;
		}
	}
}

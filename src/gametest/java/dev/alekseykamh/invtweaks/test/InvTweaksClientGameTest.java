package dev.alekseykamh.invtweaks.test;

import dev.alekseykamh.invtweaks.config.ConfigScreen;
import dev.alekseykamh.invtweaks.config.ModConfig;
import dev.alekseykamh.invtweaks.feature.DurabilityWarnings;
import dev.alekseykamh.invtweaks.feature.autocraft.AutoCraft;
import dev.alekseykamh.invtweaks.feature.autocraft.AutoCraftPanel;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Plays through every feature in a real singleplayer world and checks the results. */
public class InvTweaksClientGameTest implements FabricClientGameTest {
	private static final Logger LOG = LoggerFactory.getLogger("invtweaks-test");

	@Override
	public void runTest(ClientGameTestContext ctx) {
		ModConfig.get().favorites = new java.util.ArrayList<>(java.util.List.of(
			"minecraft:stick", "minecraft:torch", "minecraft:chest", "minecraft:crafting_table"));
		ModConfig.get().randomBlocks = false;
		ModConfig.get().autoCompress = false;
		ModConfig.get().autoCraftPanelHidden = false;

		// Screenshots in Russian, like the player sees them.
		ctx.runOnClient(mc -> {
			mc.options.languageCode = "ru_ru";
			mc.getLanguageManager().setSelected("ru_ru");
			mc.reloadResourcePacks();
		});
		ctx.waitTicks(40);

		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getConnection().waitForChunksRender();
			sp.getServer().runCommand("gamemode survival @a");
			sp.getServer().runCommand("recipe give @a *");
			sp.getServer().runCommand("time set day");
			sp.getServer().runCommand("gamerule doDaylightCycle false");
			sp.getServer().runCommand("gamerule announceAdvancements false");
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> mc.gui.toastManager().clear());

			testRefill(ctx, sp);
			testDurability(ctx, sp);
			testRandomBlocks(ctx, sp);
			testAutoCraftInventory(ctx, sp);
			testCompress(ctx, sp);

			ctx.runOnClient(mc -> mc.gui.toastManager().clear());
			ctx.setScreen(() -> new ConfigScreen(null));
			ctx.waitTicks(5);
			ctx.takeScreenshot("invtweaks-6-config");
			ctx.setScreen(() -> null);
		}
		LOG.info("[invtweaks-test] ALL TESTS PASSED");
	}

	private static BlockPos below(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> mc.player.blockPosition().below());
	}

	private static int count(ClientGameTestContext ctx, Item item) {
		return ctx.computeOnClient(mc -> {
			int total = 0;
			for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
				if (mc.player.getInventory().getItem(i).is(item)) {
					total += mc.player.getInventory().getItem(i).getCount();
				}
			}
			return total;
		});
	}

	private static void check(boolean ok, String what) {
		if (!ok) {
			throw new AssertionError("[invtweaks-test] FAILED: " + what);
		}
		LOG.info("[invtweaks-test] ok: {}", what);
	}

	private static void testRefill(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("clear @a");
		sp.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:stone 1");
		sp.getServer().runCommand("item replace entity @a inventory.5 with minecraft:stone 64");
		sp.getServer().runCommand("item replace entity @a inventory.6 with minecraft:dirt 64");
		ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		ctx.waitTicks(5);

		BlockPos target = below(ctx).north(2);
		ctx.getInput().lookAt(target);
		ctx.waitTicks(2);
		ctx.getInput().pressKey(o -> o.keyUse);
		ctx.waitTicks(10);

		int inHand = ctx.computeOnClient(mc -> mc.player.getMainHandItem().is(Items.STONE) ? mc.player.getMainHandItem().getCount() : 0);
		check(inHand == 64, "refill: placed last stone, hand now has " + inHand + " stone (want 64)");
		ctx.takeScreenshot("invtweaks-1-refill");
	}

	private static void testDurability(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("clear @a");
		sp.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:diamond_pickaxe[damage=1540]");
		sp.getServer().runCommand("item replace entity @a armor.head with minecraft:iron_helmet[damage=160]");
		sp.getServer().runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate[damage=10]");
		ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		ctx.waitTicks(10);
		ctx.takeScreenshot("invtweaks-2-durability");

		int low = ctx.computeOnClient(mc -> DurabilityWarnings.lowItemCount());
		check(low == 2, "durability: pickaxe (21 uses) and helmet (5) are flagged, chestplate is not (flagged " + low + ")");
	}

	private static void testRandomBlocks(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("clear @a");
		sp.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:stone 64");
		sp.getServer().runCommand("item replace entity @a hotbar.1 with minecraft:cobblestone 64");
		sp.getServer().runCommand("item replace entity @a hotbar.2 with minecraft:andesite 64");
		sp.getServer().runCommand("item replace entity @a hotbar.3 with minecraft:torch 64");
		sp.getServer().runCommand("item replace entity @a hotbar.4 with minecraft:diamond_sword");
		ModConfig.get().randomBlocks = true;
		ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
		ctx.waitTicks(5);

		java.util.Set<Integer> usedSlots = new java.util.HashSet<>();
		BlockPos base = below(ctx);
		for (int i = 0; i < 8; i++) {
			BlockPos target = base.east(2).north(i - 3);
			ctx.getInput().lookAt(target);
			ctx.waitTicks(2);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(3);
			usedSlots.add(ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot()));
		}
		check(!usedSlots.contains(3) && !usedSlots.contains(4), "random: torch and sword slots are never picked " + usedSlots);
		check(usedSlots.size() >= 2, "random: more than one block slot used " + usedSlots);
		ctx.getInput().lookAt(base.east(2).north(0));
		ctx.waitTicks(3);
		ctx.takeScreenshot("invtweaks-3-random-blocks");
		ModConfig.get().randomBlocks = false;
	}

	private static AutoCraftPanel panel(Minecraft mc) {
		for (AbstractWidget widget : Screens.getWidgets(mc.gui.screen())) {
			if (widget instanceof AutoCraftPanel panel) {
				return panel;
			}
		}
		throw new AssertionError("[invtweaks-test] FAILED: autocraft panel not found on " + mc.gui.screen());
	}

	/** Clicks inside the panel; negative x offsets count from its right edge. */
	private static void clickPanel(ClientGameTestContext ctx, int dx, int dy, boolean fromRight) {
		double[] pos = ctx.computeOnClient(mc -> {
			AutoCraftPanel p = panel(mc);
			double scale = mc.getWindow().getGuiScale();
			int x = fromRight ? p.getX() + p.getWidth() + dx : p.getX() + dx;
			return new double[] {x * scale, (p.getY() + dy) * scale};
		});
		ctx.getInput().setCursorPos(pos[0], pos[1]);
		ctx.waitTick();
		ctx.getInput().pressMouse(0);
	}

	private static void testAutoCraftInventory(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("clear @a");
		sp.getServer().runCommand("give @a minecraft:oak_log 10");
		sp.getServer().runCommand("give @a minecraft:coal 5");
		sp.getServer().runCommand("give @a minecraft:oak_planks 2");
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> mc.gui.toastManager().clear());
		ctx.setScreen(() -> new InventoryScreen(Minecraft.getInstance().player));
		ctx.waitForScreen(InventoryScreen.class);
		ctx.waitTicks(5);
		ctx.takeScreenshot("invtweaks-4a-autocraft-panel");

		// Click the "1" button of the first favorite (stick) with the real mouse.
		double[] pos = ctx.computeOnClient(mc -> {
			AutoCraftPanel p = panel(mc);
			double scale = mc.getWindow().getGuiScale();
			return new double[] {(p.getX() + 52 + 7) * scale, (p.getY() + 18 + 10) * scale};
		});
		ctx.getInput().setCursorPos(pos[0], pos[1]);
		ctx.waitTick();
		ctx.getInput().pressMouse(0);
		ctx.waitFor(mc -> !AutoCraft.isBusy(), 200);
		ctx.waitTicks(5);
		check(count(ctx, Items.STICK) == 4, "autocraft: '1' button crafted 4 sticks (have " + count(ctx, Items.STICK) + ")");

		// "All" torches: needs more sticks, so it must craft planks/sticks along the way.
		ctx.runOnClient(mc -> AutoCraft.start(mc, Items.TORCH, AutoCraft.Mode.ALL));
		ctx.waitFor(mc -> !AutoCraft.isBusy(), 600);
		ctx.waitTicks(5);
		int torches = count(ctx, Items.TORCH);
		check(torches == 20, "autocraft: 'All' torches with intermediate crafts gave " + torches + " (want 20)");
		check(count(ctx, Items.COAL) == 0, "autocraft: all coal used");
		ctx.takeScreenshot("invtweaks-4b-autocraft-done");

		// Hide button collapses the panel to a tab and the choice is written to the config file.
		clickPanel(ctx, -17 + 6, 4 + 6, true);
		ctx.waitTicks(3);
		check(ModConfig.get().autoCraftPanelHidden, "panel: hide button collapses the panel");
		ModConfig.get().autoCraftPanelHidden = false;
		ModConfig.load();
		check(ModConfig.get().autoCraftPanelHidden, "panel: hidden state is saved to disk and survives a reload");
		ctx.takeScreenshot("invtweaks-4c-panel-hidden");
		clickPanel(ctx, 12, 12, false);
		ctx.waitTicks(3);
		check(!ModConfig.get().autoCraftPanelHidden, "panel: clicking the tab shows the panel again");
		ctx.setScreen(() -> null);
	}

	private static void testCompress(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("clear @a");
		sp.getServer().runCommand("give @a minecraft:iron_ingot 30");
		sp.getServer().runCommand("give @a minecraft:gold_ingot 9");
		BlockPos table = below(ctx).above().south(2);
		sp.getServer().runCommand("setblock " + table.getX() + " " + table.getY() + " " + table.getZ() + " minecraft:crafting_table");
		ModConfig.get().autoCompress = true;
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> mc.gui.toastManager().clear());
		ctx.getInput().lookAt(table);
		ctx.waitTicks(3);
		ctx.getInput().pressKey(o -> o.keyUse);
		ctx.waitForScreen(CraftingScreen.class);
		ctx.waitTicks(3);
		ctx.waitFor(mc -> !AutoCraft.isBusy(), 400);
		ctx.waitTicks(5);
		ctx.takeScreenshot("invtweaks-5-compress");
		check(count(ctx, Items.IRON_BLOCK) == 3 && count(ctx, Items.IRON_INGOT) == 3,
			"compress: 30 iron ingots -> 3 blocks + 3 ingots (got " + count(ctx, Items.IRON_BLOCK) + " blocks, " + count(ctx, Items.IRON_INGOT) + " ingots)");
		check(count(ctx, Items.GOLD_BLOCK) == 1, "compress: 9 gold ingots -> 1 block");
		ModConfig.get().autoCompress = false;
		ctx.setScreen(() -> null);
	}
}

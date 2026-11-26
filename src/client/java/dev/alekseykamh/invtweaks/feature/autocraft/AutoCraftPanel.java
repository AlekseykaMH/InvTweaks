package dev.alekseykamh.invtweaks.feature.autocraft;

import dev.alekseykamh.invtweaks.InvTweaksClient;
import dev.alekseykamh.invtweaks.config.ModConfig;
import dev.alekseykamh.invtweaks.mixin.AbstractContainerScreenAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * Side panel next to the crafting window with favorite recipes and craft buttons.
 * Drawn like a vanilla container: grey bevelled frame, inventory slots and stock buttons.
 * Can be collapsed to a small tab; that choice is saved in the config.
 */
public class AutoCraftPanel extends AbstractWidget {
	private static final Identifier BUTTON = Identifier.withDefaultNamespace("widget/button");
	private static final Identifier BUTTON_HOVER = Identifier.withDefaultNamespace("widget/button_highlighted");
	private static final Identifier BUTTON_OFF = Identifier.withDefaultNamespace("widget/button_disabled");
	private static final Identifier SLOT = Identifier.withDefaultNamespace("container/slot");

	private static final int WIDTH = 116;
	private static final int HEADER = 18;
	private static final int ROW = 20;
	private static final int FOOTER = 14;
	private static final int TAB = 24;

	// Vanilla container palette.
	private static final int FRAME = 0xFFC6C6C6;
	private static final int LIGHT = 0xFFFFFFFF;
	private static final int SHADOW = 0xFF555555;
	private static final int OUTLINE = 0xFF000000;
	private static final int LABEL = 0xFF404040;
	private static final int GOOD = 0xFF1E6B1E;
	private static final int BAD = 0xFFA01818;
	private static final int CHAIN = 0xFF8A5A00;
	private static final int BUTTON_TEXT = 0xFFFFFFFF;
	private static final int BUTTON_TEXT_OFF = 0xFFA0A0A0;

	/** Button columns inside a row: x offset and width. */
	private static final int[][] BUTTONS = {{52, 14}, {67, 18}, {86, 26}};
	private static final AutoCraft.Mode[] BUTTON_MODES = {AutoCraft.Mode.ONE, AutoCraft.Mode.STACK, AutoCraft.Mode.ALL};

	private final AbstractContainerScreen<?> screen;
	private int scroll;
	private boolean shown;

	public AutoCraftPanel(AbstractContainerScreen<?> screen) {
		super(0, 0, WIDTH, 0, Component.translatable("invtweaks.craft.title"));
		this.screen = screen;
	}

	private static boolean collapsed() {
		return ModConfig.get().autoCraftPanelHidden;
	}

	private List<Item> favorites() {
		List<Item> items = new ArrayList<>();
		for (String id : ModConfig.get().favorites) {
			Item item = AutoCraft.itemById(id);
			if (item != null) {
				items.add(item);
			}
		}
		return items;
	}

	private int visibleRows() {
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
		return Math.max(1, (acc.invtweaks$getImageHeight() - HEADER - FOOTER) / ROW);
	}

	/** Positions the panel right of the window, or left of it when there is no room. Returns false if hidden. */
	private boolean layout() {
		Minecraft mc = Minecraft.getInstance();
		if (!ModConfig.get().autoCraftPanel || AutoCraft.craftingMenu(mc) == null) {
			return false;
		}
		AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
		int left = acc.invtweaks$getLeftPos();
		int right = left + acc.invtweaks$getImageWidth() + 2;
		int w = collapsed() ? TAB : WIDTH;
		int x;
		if (right + w <= screen.width) {
			x = right;
		} else if (left - w - 2 >= 0) {
			x = left - w - 2;
		} else {
			return false;
		}
		int rows = Math.min(visibleRows(), Math.max(1, favorites().size()));
		setX(x);
		setY(acc.invtweaks$getTopPos());
		setWidth(w);
		setHeight(collapsed() ? TAB : HEADER + rows * ROW + FOOTER);
		return true;
	}

	// ------------------------------------------------------------------ drawing

	/** Grey bevelled frame with rounded black outline, like vanilla container backgrounds. */
	private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x + 2, y, x + w - 2, y + 1, OUTLINE);
		g.fill(x + 2, y + h - 1, x + w - 2, y + h, OUTLINE);
		g.fill(x, y + 2, x + 1, y + h - 2, OUTLINE);
		g.fill(x + w - 1, y + 2, x + w, y + h - 2, OUTLINE);
		g.fill(x + 1, y + 1, x + 2, y + 2, OUTLINE);
		g.fill(x + w - 2, y + 1, x + w - 1, y + 2, OUTLINE);
		g.fill(x + 1, y + h - 2, x + 2, y + h - 1, OUTLINE);
		g.fill(x + w - 2, y + h - 2, x + w - 1, y + h - 1, OUTLINE);

		g.fill(x + 1, y + 2, x + w - 1, y + h - 2, FRAME);
		g.fill(x + 2, y + 1, x + w - 2, y + h - 1, FRAME);

		g.fill(x + 2, y + 1, x + w - 3, y + 3, LIGHT);
		g.fill(x + 1, y + 2, x + 3, y + h - 3, LIGHT);
		g.fill(x + 3, y + h - 3, x + w - 2, y + h - 1, SHADOW);
		g.fill(x + w - 3, y + 3, x + w - 1, y + h - 2, SHADOW);
	}

	private static void button(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h, String label,
			int labelColor, boolean enabled, boolean hover) {
		Identifier sprite = !enabled ? BUTTON_OFF : (hover ? BUTTON_HOVER : BUTTON);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
		int color = enabled ? labelColor : BUTTON_TEXT_OFF;
		g.text(font, label, x + (w - font.width(label) + 1) / 2, y + (h - 8) / 2, color, true);
	}

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		shown = layout();
		if (!shown) {
			setWidth(0);
			setHeight(0);
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (collapsed()) {
			extractTab(g, mc, mouseX, mouseY);
		} else {
			extractPanel(g, mc, mouseX, mouseY);
		}
	}

	/** Collapsed state: a small framed tab with a crafting table, click to expand. */
	private void extractTab(GuiGraphicsExtractor g, Minecraft mc, int mouseX, int mouseY) {
		int x = getX();
		int y = getY();
		frame(g, x, y, TAB, TAB);
		boolean hover = inside(mouseX, mouseY, x, y, TAB, TAB);
		if (hover) {
			g.fill(x + 3, y + 3, x + TAB - 3, y + TAB - 3, 0x60FFFFFF);
			g.setTooltipForNextFrame(mc.font, Component.translatable("invtweaks.craft.show"), mouseX, mouseY);
		}
		g.item(new ItemStack(Items.CRAFTING_TABLE), x + 4, y + 4);
		if (AutoCraft.isBusy()) {
			g.fill(x + TAB - 7, y + 3, x + TAB - 3, y + 7, GOOD);
		}
	}

	private void extractPanel(GuiGraphicsExtractor g, Minecraft mc, int mouseX, int mouseY) {
		Font font = mc.font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();
		frame(g, x, y, w, h);

		g.text(font, Component.translatable("invtweaks.craft.title"), x + 7, y + 6, LABEL, false);

		boolean starHover = inside(mouseX, mouseY, x + w - 31, y + 4, 13, 12);
		button(g, font, x + w - 31, y + 4, 13, 12, "★", 0xFFFFD84A, true, starHover);
		if (starHover) {
			g.setTooltipForNextFrame(font, Component.translatable("invtweaks.craft.add_favorite"), mouseX, mouseY);
		}
		boolean hideHover = inside(mouseX, mouseY, x + w - 17, y + 4, 13, 12);
		button(g, font, x + w - 17, y + 4, 13, 12, "-", BUTTON_TEXT, true, hideHover);
		if (hideHover) {
			g.setTooltipForNextFrame(font, Component.translatable("invtweaks.craft.hide"), mouseX, mouseY);
		}

		List<Item> favorites = favorites();
		int rows = visibleRows();
		scroll = Math.clamp(scroll, 0, Math.max(0, favorites.size() - rows));
		boolean busy = AutoCraft.isBusy();

		if (favorites.isEmpty()) {
			g.textWithWordWrap(font, Component.translatable("invtweaks.craft.empty"), x + 7, y + HEADER + 2, w - 14, LABEL, false);
		}

		for (int i = 0; i < Math.min(rows, favorites.size() - scroll); i++) {
			Item item = favorites.get(i + scroll);
			int ry = y + HEADER + i * ROW;
			ItemStack icon = new ItemStack(item);
			int max = AutoCraft.maxCrafts(mc, item);
			boolean known = AutoCraft.hasRecipe(mc, item);
			boolean chain = max == 0 && known && AutoCraft.craftableThroughChain(mc, item);

			g.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT, x + 7, ry + 1, 18, 18);
			g.item(icon, x + 8, ry + 2);

			String count;
			int countColor;
			if (!known) {
				count = "-";
				countColor = LABEL;
			} else if (max > 0) {
				int made = max * outputCount(mc, item);
				count = made > 999 ? "999+" : String.valueOf(made);
				countColor = GOOD;
			} else if (chain) {
				count = "~";
				countColor = CHAIN;
			} else {
				count = "0";
				countColor = BAD;
			}
			g.text(font, count, x + 28, ry + 6, countColor, false);

			if (inside(mouseX, mouseY, x + 7, ry, 44, ROW)) {
				g.fill(x + 8, ry + 2, x + 24, ry + 18, 0x80FFFFFF);
				List<Component> lines = new ArrayList<>();
				lines.add(icon.getHoverName());
				if (!known) {
					lines.add(Component.translatable("invtweaks.craft.unknown").withStyle(ChatFormatting.RED));
				} else if (chain) {
					lines.add(Component.translatable("invtweaks.craft.chain").withStyle(ChatFormatting.GOLD));
				}
				lines.add(Component.translatable("invtweaks.craft.remove_hint").withStyle(ChatFormatting.DARK_GRAY));
				g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
			}

			boolean enabled = !busy && (max > 0 || chain);
			for (int b = 0; b < BUTTONS.length; b++) {
				int bx = x + BUTTONS[b][0];
				int bw = BUTTONS[b][1];
				boolean hover = enabled && inside(mouseX, mouseY, bx, ry + 2, bw, 16);
				String label = switch (b) {
					case 0 -> "1";
					case 1 -> "64";
					default -> Component.translatable("invtweaks.craft.all").getString();
				};
				button(g, font, bx, ry + 2, bw, 16, label, BUTTON_TEXT, enabled, hover);
			}
		}

		Component footer = busy
			? Component.translatable("invtweaks.craft.busy")
			: Component.translatable("invtweaks.craft.repeat_hint", InvTweaksClient.repeatCraftKey.getTranslatedKeyMessage());
		g.text(font, footer, x + 7, y + h - FOOTER + 2, LABEL, false);
	}

	private static int outputCount(Minecraft mc, Item item) {
		AbstractCraftingMenu menu = AutoCraft.craftingMenu(mc);
		return menu == null ? 1 : AutoCraft.outputCount(mc, menu, item);
	}

	private static boolean inside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!shown || !isMouseOver(event.x(), event.y())) {
			return false;
		}
		Minecraft mc = Minecraft.getInstance();
		double mx = event.x();
		double my = event.y();
		int x = getX();
		int y = getY();

		if (collapsed()) {
			setCollapsed(mc, false);
			return true;
		}
		if (inside(mx, my, x + getWidth() - 17, y + 4, 13, 12)) {
			setCollapsed(mc, true);
			return true;
		}
		if (inside(mx, my, x + getWidth() - 31, y + 4, 13, 12)) {
			addResultToFavorites(mc);
			return true;
		}

		List<Item> favorites = favorites();
		int row = (int) ((my - y - HEADER) / ROW);
		int index = row + scroll;
		if (my < y + HEADER || row >= visibleRows() || index < 0 || index >= favorites.size()) {
			return true;
		}
		Item item = favorites.get(index);

		if (event.button() == 1) {
			// Removal needs Shift so a stray right click can't drop a favorite.
			if (event.hasShiftDown()) {
				ModConfig.get().favorites.remove(AutoCraft.idOf(item));
				ModConfig.save();
				click(mc);
			}
			return true;
		}

		int ry = y + HEADER + row * ROW;
		for (int b = 0; b < BUTTONS.length; b++) {
			if (inside(mx, my, x + BUTTONS[b][0], ry + 2, BUTTONS[b][1], 16) && !AutoCraft.isBusy()) {
				AutoCraft.start(mc, item, BUTTON_MODES[b]);
				click(mc);
				return true;
			}
		}
		return true;
	}

	private static void setCollapsed(Minecraft mc, boolean value) {
		ModConfig.get().autoCraftPanelHidden = value;
		ModConfig.save();
		click(mc);
	}

	private void addResultToFavorites(Minecraft mc) {
		AbstractCraftingMenu menu = AutoCraft.craftingMenu(mc);
		if (menu == null || mc.player == null) {
			return;
		}
		ItemStack result = menu.getResultSlot().getItem();
		if (result.isEmpty()) {
			mc.player.sendOverlayMessage(Component.translatable("invtweaks.craft.add_favorite.empty").withStyle(ChatFormatting.YELLOW));
			return;
		}
		String id = AutoCraft.idOf(result.getItem());
		if (!ModConfig.get().favorites.contains(id)) {
			ModConfig.get().favorites.add(id);
			ModConfig.save();
		}
		mc.player.sendOverlayMessage(Component.translatable("invtweaks.craft.add_favorite.done", result.getHoverName()).withStyle(ChatFormatting.GREEN));
		click(mc);
	}

	private static void click(Minecraft mc) {
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.0f));
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (!shown || collapsed() || !isMouseOver(mx, my)) {
			return false;
		}
		scroll -= (int) Math.signum(scrollY);
		return true;
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		defaultButtonNarrationText(output);
	}
}

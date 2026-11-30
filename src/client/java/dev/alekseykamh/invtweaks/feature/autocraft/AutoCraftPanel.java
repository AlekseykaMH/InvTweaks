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
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

	private static final int WIDTH = 150;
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

	/** Row columns: x offset and width. */
	private static final int MINUS_X = 50, MINUS_W = 11;
	private static final int FIELD_X = 62, FIELD_W = 26;
	private static final int PLUS_X = 89, PLUS_W = 11;
	private static final int TRASH_X = 102, TRASH_W = 13;
	private static final int ALL_X = 117, ALL_W = 26;
	private static final int MAX_AMOUNT = 9999;

	private final AbstractContainerScreen<?> screen;
	private int scroll;
	private boolean shown;
	/** Amount to craft per favorite item (not persisted). */
	private final Map<String, Integer> amounts = new HashMap<>();
	/** Item whose amount field is being edited, and the typed text. */
	private String editing;
	private String editText = "";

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
				lines.add(Component.translatable("invtweaks.craft.click_hint").withStyle(ChatFormatting.DARK_GRAY));
				g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
			}

			boolean enabled = !busy && (max > 0 || chain);
			String id = AutoCraft.idOf(item);
			boolean edit = id.equals(editing);
			int ty = ry + 2;
			button(g, font, x + MINUS_X, ty, MINUS_W, 16, "-", BUTTON_TEXT, true, inside(mouseX, mouseY, x + MINUS_X, ty, MINUS_W, 16));
			button(g, font, x + PLUS_X, ty, PLUS_W, 16, "+", BUTTON_TEXT, true, inside(mouseX, mouseY, x + PLUS_X, ty, PLUS_W, 16));
			g.fill(x + FIELD_X, ty, x + FIELD_X + FIELD_W, ty + 16, edit ? 0xFFFFFFFF : 0xFFA0A0A0);
			g.fill(x + FIELD_X + 1, ty + 1, x + FIELD_X + FIELD_W - 1, ty + 15, 0xFF000000);
			String shownText = edit ? editText + (System.currentTimeMillis() / 500 % 2 == 0 ? "_" : "") : String.valueOf(amount(id));
			g.text(font, shownText, x + FIELD_X + FIELD_W - 3 - font.width(shownText), ty + 4, 0xFFFFFFFF, false);
			boolean trashHover = inside(mouseX, mouseY, x + TRASH_X, ty, TRASH_W, 16);
			button(g, font, x + TRASH_X, ty, TRASH_W, 16, "x", 0xFFFF6060, true, trashHover);
			if (trashHover) {
				g.setTooltipForNextFrame(font, Component.translatable("invtweaks.craft.remove"), mouseX, mouseY);
			}
			boolean allHover = enabled && inside(mouseX, mouseY, x + ALL_X, ty, ALL_W, 16);
			button(g, font, x + ALL_X, ty, ALL_W, 16, Component.translatable("invtweaks.craft.all").getString(), BUTTON_TEXT, enabled, allHover);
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

		if (event.button() != 0) {
			return true;
		}
		String id = AutoCraft.idOf(item);
		int ry = y + HEADER + row * ROW;
		int ty = ry + 2;
		if (my < ty || my >= ty + 16 || mx < x + MINUS_X) {
			commitEdit();
			// Left click on the icon/count area crafts the entered amount.
			if (inside(mx, my, x + 7, ry, 44, ROW) && !AutoCraft.isBusy()) {
				AutoCraft.startAmount(mc, item, amount(id));
				click(mc);
			}
			return true;
		}
		int step = event.hasShiftDown() ? 10 : 1;
		if (inside(mx, my, x + FIELD_X, ty, FIELD_W, 16)) {
			if (!id.equals(editing)) {
				commitEdit();
				editing = id;
				editText = "";
			}
			return true;
		}
		commitEdit();
		if (inside(mx, my, x + MINUS_X, ty, MINUS_W, 16)) {
			amounts.put(id, Math.max(1, amount(id) - step));
			click(mc);
		} else if (inside(mx, my, x + PLUS_X, ty, PLUS_W, 16)) {
			amounts.put(id, Math.min(MAX_AMOUNT, amount(id) + step));
			click(mc);
		} else if (inside(mx, my, x + TRASH_X, ty, TRASH_W, 16)) {
			ModConfig.get().favorites.remove(id);
			ModConfig.save();
			click(mc);
		} else if (inside(mx, my, x + ALL_X, ty, ALL_W, 16) && !AutoCraft.isBusy()) {
			AutoCraft.start(mc, item, AutoCraft.Mode.ALL);
			click(mc);
		}
		return true;
	}

	private int amount(String id) {
		return amounts.getOrDefault(id, 1);
	}

	private void commitEdit() {
		if (editing != null) {
			if (!editText.isEmpty()) {
				amounts.put(editing, Math.clamp(Integer.parseInt(editText), 1, MAX_AMOUNT));
			}
			editing = null;
			editText = "";
		}
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (editing == null) {
			return false;
		}
		int c = event.codepoint();
		if (c >= '0' && c <= '9' && editText.length() < 4) {
			editText += (char) c;
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (editing == null) {
			return false;
		}
		switch (event.key()) {
			case 259 -> {
				if (!editText.isEmpty()) {
					editText = editText.substring(0, editText.length() - 1);
				}
			}
			case 257, 335 -> commitEdit();
			case 256 -> {
				editing = null;
				editText = "";
			}
			default -> {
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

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
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Side panel next to the crafting window with favorite recipes and craft buttons. */
public class AutoCraftPanel extends AbstractWidget {
	private static final int WIDTH = 108;
	private static final int HEADER = 16;
	private static final int ROW = 20;
	private static final int FOOTER = 12;

	private static final int BG = 0xE0161A24;
	private static final int BORDER = 0xFF343A4D;
	private static final int ACCENT = 0xFFF2B544;
	private static final int TEXT = 0xFFE9E6DC;
	private static final int DIM = 0xFF8E8C86;
	private static final int OK = 0xFF7FD39A;
	private static final int BAD = 0xFFE07A6A;
	private static final int BTN = 0xFF2C3245;
	private static final int BTN_HOVER = 0xFF404862;

	/** Button columns inside a row: x offset, width, mode. */
	private static final int[][] BUTTONS = {{46, 13}, {61, 16}, {79, 25}};
	private static final AutoCraft.Mode[] BUTTON_MODES = {AutoCraft.Mode.ONE, AutoCraft.Mode.STACK, AutoCraft.Mode.ALL};
	private static final String[] BUTTON_LABELS = {"1", "64", null};

	private final AbstractContainerScreen<?> screen;
	private int scroll;
	private boolean shown;

	public AutoCraftPanel(AbstractContainerScreen<?> screen) {
		super(0, 0, WIDTH, 0, Component.translatable("invtweaks.craft.title"));
		this.screen = screen;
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
		int right = left + acc.invtweaks$getImageWidth() + 4;
		int x;
		if (right + WIDTH <= screen.width) {
			x = right;
		} else if (left - WIDTH - 4 >= 0) {
			x = left - WIDTH - 4;
		} else {
			return false;
		}
		int rows = Math.min(visibleRows(), Math.max(1, favorites().size()));
		setX(x);
		setY(acc.invtweaks$getTopPos());
		setWidth(WIDTH);
		setHeight(HEADER + rows * ROW + FOOTER);
		return true;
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
		Font font = mc.font;
		int x = getX();
		int y = getY();
		int w = getWidth();
		int h = getHeight();

		g.fill(x, y, x + w, y + h, BG);
		g.fill(x, y, x + w, y + 1, BORDER);
		g.fill(x, y + h - 1, x + w, y + h, BORDER);
		g.fill(x, y, x + 1, y + h, BORDER);
		g.fill(x + w - 1, y, x + w, y + h, BORDER);

		g.text(font, Component.translatable("invtweaks.craft.title"), x + 5, y + 4, ACCENT, false);
		boolean starHover = inside(mouseX, mouseY, x + w - 16, y + 2, 13, 12);
		g.fill(x + w - 16, y + 2, x + w - 3, y + 14, starHover ? BTN_HOVER : BTN);
		g.centeredText(font, "★", x + w - 9, y + 4, ACCENT);
		if (starHover) {
			g.setTooltipForNextFrame(font, Component.translatable("invtweaks.craft.add_favorite"), mouseX, mouseY);
		}

		List<Item> favorites = favorites();
		int rows = visibleRows();
		scroll = Math.clamp(scroll, 0, Math.max(0, favorites.size() - rows));
		boolean busy = AutoCraft.isBusy();

		if (favorites.isEmpty()) {
			g.text(font, Component.translatable("invtweaks.craft.empty").withStyle(ChatFormatting.GRAY), x + 5, y + HEADER + 6, DIM, false);
		}

		for (int i = 0; i < Math.min(rows, favorites.size() - scroll); i++) {
			Item item = favorites.get(i + scroll);
			int ry = y + HEADER + i * ROW;
			ItemStack icon = new ItemStack(item);
			int max = AutoCraft.maxCrafts(mc, item);
			boolean known = AutoCraft.hasRecipe(mc, item);
			boolean chain = max == 0 && known && AutoCraft.craftableThroughChain(mc, item);

			if (i > 0) {
				g.fill(x + 4, ry, x + w - 4, ry + 1, 0x40343A4D);
			}
			g.item(icon, x + 4, ry + 2);

			String count;
			int countColor;
			if (!known) {
				count = "-";
				countColor = DIM;
			} else if (max > 0) {
				int made = max * outputCount(mc, item);
				count = made > 999 ? "999+" : String.valueOf(made);
				countColor = OK;
			} else if (chain) {
				count = "~";
				countColor = ACCENT;
			} else {
				count = "0";
				countColor = BAD;
			}
			g.text(font, count, x + 21, ry + 6, countColor, false);

			if (inside(mouseX, mouseY, x + 2, ry, 42, ROW)) {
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
				boolean hover = enabled && inside(mouseX, mouseY, bx, ry + 3, bw, 14);
				g.fill(bx, ry + 3, bx + bw, ry + 17, b == 2 ? (hover ? 0xFFFFC962 : (enabled ? ACCENT : 0x60F2B544)) : (hover ? BTN_HOVER : BTN));
				String label = BUTTON_LABELS[b] != null ? BUTTON_LABELS[b] : Component.translatable("invtweaks.craft.all").getString();
				int color = b == 2 ? 0xFF2A1D05 : (enabled ? TEXT : DIM);
				g.centeredText(font, label, bx + bw / 2, ry + 6, color);
			}
		}

		Component footer = busy
			? Component.translatable("invtweaks.craft.busy")
			: Component.translatable("invtweaks.craft.repeat_hint", InvTweaksClient.repeatCraftKey.getTranslatedKeyMessage());
		g.text(font, footer, x + 5, y + h - FOOTER + 1, DIM, false);
	}

	private static int outputCount(Minecraft mc, Item item) {
		AbstractCraftingMenu menu = AutoCraft.craftingMenu(mc);
		return menu == null ? 1 : AutoCraft.outputCount(mc, menu, item);
	}

	private static boolean inside(double mx, double my, int x, int y, int w, int h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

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

		if (inside(mx, my, x + getWidth() - 16, y + 2, 13, 12)) {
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
			ModConfig.get().favorites.remove(AutoCraft.idOf(item));
			ModConfig.save();
			click(mc);
			return true;
		}

		int ry = y + HEADER + row * ROW;
		for (int b = 0; b < BUTTONS.length; b++) {
			if (inside(mx, my, x + BUTTONS[b][0], ry + 3, BUTTONS[b][1], 14) && !AutoCraft.isBusy()) {
				AutoCraft.start(mc, item, BUTTON_MODES[b]);
				click(mc);
				return true;
			}
		}
		return true;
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
		if (!shown || !isMouseOver(mx, my)) {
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

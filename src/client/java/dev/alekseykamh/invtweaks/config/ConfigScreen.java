package dev.alekseykamh.invtweaks.config;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** Simple two-column settings screen, no extra dependencies. */
public class ConfigScreen extends Screen {
	private static final int[] PERCENTS = {1, 3, 5, 10, 15, 20, 25};
	private static final int[] MIN_USES = {0, 5, 10, 20, 50};
	private static final int[] DELAYS = {0, 1, 2, 3, 5, 10};

	private final @Nullable Screen parent;
	private int column;
	private int row;

	public ConfigScreen(@Nullable Screen parent) {
		super(Component.translatable("invtweaks.config.title"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		ModConfig c = ModConfig.get();
		column = 0;
		row = 0;

		toggle("refill", () -> c.refillEnabled, v -> c.refillEnabled = v);
		toggle("refill_offhand", () -> c.refillOffhand, v -> c.refillOffhand = v);
		toggle("refill_tools", () -> c.refillBrokenTools, v -> c.refillBrokenTools = v);
		toggle("tool_warnings", () -> c.toolWarnings, v -> c.toolWarnings = v);
		toggle("armor_warnings", () -> c.armorWarnings, v -> c.armorWarnings = v);
		cycle("warn_percent", PERCENTS, () -> c.warnPercent, v -> c.warnPercent = v, "%");
		cycle("warn_min", MIN_USES, () -> c.warnMinRemaining, v -> c.warnMinRemaining = v, "");
		toggle("warn_sound", () -> c.warnSound, v -> c.warnSound = v);

		column = 1;
		row = 0;
		toggle("warn_hud", () -> c.warnHud, v -> c.warnHud = v);
		toggle("protect", () -> c.protectTools, v -> c.protectTools = v);
		toggle("craft_panel", () -> c.autoCraftPanel, v -> c.autoCraftPanel = v);
		toggle("craft_chain", () -> c.autoCraftChain, v -> c.autoCraftChain = v);
		toggle("compress", () -> c.autoCompress, v -> c.autoCompress = v);
		cycle("delay", DELAYS, () -> c.clickDelayTicks, v -> c.clickDelayTicks = v, "");
		toggle("random", () -> c.randomBlocks, v -> c.randomBlocks = v);
		toggle("random_full", () -> c.randomFullBlocksOnly, v -> c.randomFullBlocksOnly = v);

		addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
			.bounds(width / 2 - 100, height - 28, 200, 20).build());
	}

	private int nextX() {
		return column == 0 ? width / 2 - 155 : width / 2 + 5;
	}

	private int nextY() {
		return 32 + (row++) * 22;
	}

	private void toggle(String key, Supplier<Boolean> getter, Consumer<Boolean> setter) {
		int x = nextX();
		int y = nextY();
		addRenderableWidget(Button.builder(toggleLabel(key, getter.get()), b -> {
			setter.accept(!getter.get());
			b.setMessage(toggleLabel(key, getter.get()));
		}).bounds(x, y, 150, 20).tooltip(Tooltip.create(Component.translatable("invtweaks.option." + key + ".tooltip"))).build());
	}

	private static Component toggleLabel(String key, boolean value) {
		return CommonComponents.optionNameValue(Component.translatable("invtweaks.option." + key),
			value ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF);
	}

	private void cycle(String key, int[] values, Supplier<Integer> getter, Consumer<Integer> setter, String suffix) {
		int x = nextX();
		int y = nextY();
		addRenderableWidget(Button.builder(cycleLabel(key, getter.get(), suffix), b -> {
			int current = getter.get();
			int next = values[0];
			for (int i = 0; i < values.length; i++) {
				if (values[i] == current) {
					next = values[(i + 1) % values.length];
					break;
				}
			}
			setter.accept(next);
			b.setMessage(cycleLabel(key, next, suffix));
		}).bounds(x, y, 150, 20).tooltip(Tooltip.create(Component.translatable("invtweaks.option." + key + ".tooltip"))).build());
	}

	private static Component cycleLabel(String key, int value, String suffix) {
		return CommonComponents.optionNameValue(Component.translatable("invtweaks.option." + key), Component.literal(value + suffix));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		graphics.centeredText(font, title, width / 2, 14, 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		ModConfig.save();
		minecraft.gui.setScreen(parent);
	}
}

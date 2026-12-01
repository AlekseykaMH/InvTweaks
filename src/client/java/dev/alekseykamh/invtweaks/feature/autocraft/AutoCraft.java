package dev.alekseykamh.invtweaks.feature.autocraft;

import dev.alekseykamh.invtweaks.config.ModConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeCollection;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.RecipeDisplayEntry;
import net.minecraft.world.item.crafting.display.ShapedCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.ShapelessCraftingRecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Autocraft: places a recipe through the recipe book (the same packet the vanilla recipe button sends)
 * and shift-clicks the result, repeating until the requested amount is crafted.
 * Only recipes the player has unlocked in the recipe book can be used, exactly like vanilla.
 */
public final class AutoCraft {
	public enum Mode { ONE, STACK, ALL, EXACT }

	private enum State { PLACE, WAIT_RESULT, COUNT }

	/** A recipe from the recipe book together with its result. */
	public record Entry(RecipeDisplayEntry recipe, ItemStack result) {
	}

	private static final class Job {
		final Item target;
		final Mode mode;
		final boolean chain;
		final boolean silent;
		final int depth;
		int timesLeft;
		int crafted;
		int noProgress;

		Job(Item target, Mode mode, int times, boolean chain, boolean silent, int depth) {
			this.target = target;
			this.mode = mode;
			this.timesLeft = times;
			this.chain = chain;
			this.silent = silent;
			this.depth = depth;
		}

		/** How many crafts this job still wants, used to size intermediate crafts. */
		int wantedTimes(int outCount) {
			return switch (mode) {
				case ONE, EXACT, STACK -> Math.max(1, timesLeft);
				case ALL -> Math.max(1, 64 / Math.max(1, outCount));
			};
		}
	}

	private record Prerequisite(Item item, int times) {
	}

	private static final Deque<Job> jobs = new ArrayDeque<>();
	private static State state = State.PLACE;
	private static int wait;
	private static int timeout;
	private static int countBefore;
	private static int outPerCraft = 1;

	private static @Nullable Item lastTarget;
	private static Mode lastMode = Mode.ONE;

	// Recipe index, rebuilt when the recipe book or the grid size changes.
	private static @Nullable List<RecipeCollection> indexedCollections;
	private static int indexedGrid = -1;
	private static final Map<Item, List<Entry>> byResult = new HashMap<>();
	private static final List<Entry> allEntries = new ArrayList<>();

	private AutoCraft() {
	}

	// ------------------------------------------------------------------ public API

	public static @Nullable AbstractCraftingMenu craftingMenu(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || player.isCreative() || player.isSpectator()) {
			return null;
		}
		return player.containerMenu instanceof AbstractCraftingMenu menu ? menu : null;
	}

	public static boolean isBusy() {
		return !jobs.isEmpty();
	}

	public static void start(Minecraft mc, Item target, Mode mode) {
		start(mc, target, mode, ModConfig.get().autoCraftChain, false);
	}

	/** Crafts at least {@code amount} items (rounded up to whole crafts). */
	public static void startAmount(Minecraft mc, Item target, int amount) {
		AbstractCraftingMenu menu = craftingMenu(mc);
		if (menu == null) {
			return;
		}
		int out = outputCount(mc, menu, target);
		int times = Math.max(1, (int) Math.ceil(Math.max(1, amount) / (double) out));
		lastTarget = target;
		lastMode = Mode.EXACT;
		jobs.addLast(new Job(target, Mode.EXACT, times, ModConfig.get().autoCraftChain, false, 0));
	}

	private static void start(Minecraft mc, Item target, Mode mode, boolean chain, boolean silent) {
		AbstractCraftingMenu menu = craftingMenu(mc);
		if (menu == null) {
			return;
		}
		int out = outputCount(mc, menu, target);
		int times = switch (mode) {
			case ONE -> 1;
			case STACK -> Math.max(1, (int) Math.ceil(target.getDefaultMaxStackSize() / (double) out));
			case ALL, EXACT -> Integer.MAX_VALUE;
		};
		if (!silent) {
			lastTarget = target;
			lastMode = mode;
		}
		jobs.addLast(new Job(target, mode, times, chain, silent, 0));
	}

	public static void repeatLast(Minecraft mc) {
		if (lastTarget != null && !isBusy()) {
			start(mc, lastTarget, lastMode);
		}
	}

	public static void cancel() {
		jobs.clear();
		state = State.PLACE;
	}

	/** Called when a crafting table screen opens: squeezes ingots, gems and dust into blocks. */
	public static void onScreenOpened(Minecraft mc, Screen screen) {
		if (!ModConfig.get().autoCompress || !(screen instanceof CraftingScreen) || craftingMenu(mc) == null) {
			return;
		}
		for (String id : ModConfig.get().compressItems) {
			Item item = itemById(id);
			if (item != null && maxCrafts(mc, item) > 0) {
				start(mc, item, Mode.ALL, false, true);
			}
		}
	}

	/** Max number of crafts possible right now for any recipe that makes this item. */
	public static int maxCrafts(Minecraft mc, Item target) {
		AbstractCraftingMenu menu = craftingMenu(mc);
		if (menu == null) {
			return 0;
		}
		StackedContents<Holder<Item>> contents = contents(mc.player, menu);
		int best = 0;
		for (Entry entry : entriesFor(mc, menu, target)) {
			best = Math.max(best, maxCrafts(entry, contents));
		}
		return best;
	}

	public static int outputCount(Minecraft mc, AbstractCraftingMenu menu, Item target) {
		List<Entry> entries = entriesFor(mc, menu, target);
		return entries.isEmpty() ? 1 : Math.max(1, entries.getFirst().result().getCount());
	}

	public static boolean hasRecipe(Minecraft mc, Item target) {
		AbstractCraftingMenu menu = craftingMenu(mc);
		return menu != null && !entriesFor(mc, menu, target).isEmpty();
	}

	/** True if the item can't be crafted directly but can be after crafting its missing ingredients. */
	public static boolean craftableThroughChain(Minecraft mc, Item target) {
		AbstractCraftingMenu menu = craftingMenu(mc);
		if (menu == null || !ModConfig.get().autoCraftChain) {
			return false;
		}
		StackedContents<Holder<Item>> contents = contents(mc.player, menu);
		for (Entry entry : entriesFor(mc, menu, target)) {
			if (findPrerequisite(mc, menu, contents, entry, 1, 0) != null) {
				return true;
			}
		}
		return false;
	}

	public static @Nullable Item itemById(String id) {
		Identifier identifier = Identifier.tryParse(id);
		if (identifier == null) {
			return null;
		}
		Item item = BuiltInRegistries.ITEM.getValue(identifier);
		return item == Items.AIR ? null : item;
	}

	public static String idOf(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).toString();
	}

	// ------------------------------------------------------------------ job loop

	public static void tick(Minecraft mc) {
		if (jobs.isEmpty()) {
			state = State.PLACE;
			return;
		}
		AbstractCraftingMenu menu = craftingMenu(mc);
		if (menu == null || mc.gameMode == null || mc.gui.screen() == null) {
			cancel();
			return;
		}
		if (wait > 0) {
			wait--;
			return;
		}
		Job job = jobs.peekFirst();
		LocalPlayer player = mc.player;
		switch (state) {
			case PLACE -> place(mc, menu, player, job);
			case WAIT_RESULT -> {
				Slot result = menu.getResultSlot();
				if (result.hasItem()) {
					mc.gameMode.handleContainerInput(menu.containerId, result.index, 0, ContainerInput.QUICK_MOVE, player);
					state = State.COUNT;
					wait = Math.max(1, ModConfig.get().clickDelayTicks);
				} else if (--timeout <= 0) {
					finish(mc, job);
				}
			}
			case COUNT -> {
				int gained = countInInventory(player, job.target) - countBefore;
				if (gained > 0) {
					job.crafted += gained;
					job.noProgress = 0;
					if (job.mode != Mode.ALL) {
						job.timesLeft -= Math.max(1, gained / outPerCraft);
					}
				} else {
					job.noProgress++;
				}
				state = State.PLACE;
				wait = ModConfig.get().clickDelayTicks;
				if (job.noProgress >= 2 || (job.mode != Mode.ALL && job.timesLeft <= 0)) {
					finish(mc, job);
				}
			}
		}
	}

	private static void place(Minecraft mc, AbstractCraftingMenu menu, LocalPlayer player, Job job) {
		StackedContents<Holder<Item>> strict = contents(player, menu, true);
		StackedContents<Holder<Item>> contents = contents(player, menu);
		Entry best = null;
		int bestMax = 0;
		for (Entry entry : entriesFor(mc, menu, job.target)) {
			int max = maxCrafts(entry, strict);
			if (max > bestMax) {
				best = entry;
				bestMax = max;
			}
		}

		if (best == null) {
			// The server refuses damaged, enchanted or renamed stacks, so place those by hand.
			Entry manual = null;
			for (Entry entry : entriesFor(mc, menu, job.target)) {
				if (maxCrafts(entry, contents) > 0 && placeByHand(mc, menu, player, entry)) {
					manual = entry;
					break;
				}
			}
			if (manual != null) {
				outPerCraft = Math.max(1, manual.result().getCount());
				countBefore = countInInventory(player, job.target);
				state = State.WAIT_RESULT;
				timeout = 40;
				return;
			}
		}

		if (best == null) {
			if (job.chain && job.depth < 3) {
				for (Entry entry : entriesFor(mc, menu, job.target)) {
					Prerequisite pre = findPrerequisite(mc, menu, contents, entry, job.wantedTimes(entry.result().getCount()), 0);
					if (pre != null) {
						Job sub = new Job(pre.item(), Mode.EXACT, pre.times(), true, true, job.depth + 1);
						jobs.addFirst(sub);
						return;
					}
				}
			}
			finish(mc, job);
			return;
		}

		int times = job.mode == Mode.ALL ? bestMax : Math.min(job.timesLeft, bestMax);
		outPerCraft = Math.max(1, best.result().getCount());
		countBefore = countInInventory(player, job.target);
		if (times >= bestMax) {
			mc.gameMode.handlePlaceRecipe(menu.containerId, best.recipe().id(), true);
		} else {
			// Each click of the same recipe adds one more of each ingredient to the grid.
			for (int i = 0; i < Math.min(times, 64); i++) {
				mc.gameMode.handlePlaceRecipe(menu.containerId, best.recipe().id(), false);
			}
		}
		state = State.WAIT_RESULT;
		timeout = 40;
	}

	/**
	 * Fills the grid for one craft with plain inventory clicks, matching ingredients by item only.
	 * Returns false (leaving the grid empty) when some ingredient has no stack to take.
	 */
	private static boolean placeByHand(Minecraft mc, AbstractCraftingMenu menu, LocalPlayer player, Entry entry) {
		RecipeDisplay display = entry.recipe().display();
		List<SlotDisplay> layout = new ArrayList<>();
		int gridW = menu.getGridWidth();
		switch (display) {
			case ShapedCraftingRecipeDisplay shaped -> {
				for (int r = 0; r < shaped.height(); r++) {
					for (int c = 0; c < gridW; c++) {
						layout.add(c < shaped.width() ? shaped.ingredients().get(r * shaped.width() + c) : null);
					}
				}
			}
			case ShapelessCraftingRecipeDisplay shapeless -> layout.addAll(shapeless.ingredients());
			default -> {
				return false;
			}
		}
		ContextMap context = SlotDisplayContext.fromLevel(mc.level);
		List<Slot> grid = menu.getInputGridSlots();
		if (layout.size() > grid.size() || !menu.getCarried().isEmpty()) {
			return false;
		}

		// Check everything can be found before touching the grid.
		Inventory inventory = player.getInventory();
		int[] used = new int[menu.slots.size()];
		int[] sources = new int[layout.size()];
		for (int i = 0; i < layout.size(); i++) {
			sources[i] = -1;
			SlotDisplay need = layout.get(i);
			if (need == null) {
				continue;
			}
			List<ItemStack> options = need.resolveForStacks(context);
			if (options.isEmpty()) {
				continue;
			}
			for (Slot slot : menu.slots) {
				if (slot.container != inventory || slot.getContainerSlot() >= Inventory.INVENTORY_SIZE) {
					continue;
				}
				ItemStack have = slot.getItem();
				if (have.getCount() - used[slot.index] <= 0) {
					continue;
				}
				boolean match = false;
				for (ItemStack option : options) {
					if (ItemStack.isSameItem(option, have)) {
						match = true;
						break;
					}
				}
				if (match) {
					sources[i] = slot.index;
					used[slot.index]++;
					break;
				}
			}
			if (sources[i] < 0) {
				return false;
			}
		}

		for (Slot slot : grid) {
			if (slot.hasItem()) {
				mc.gameMode.handleContainerInput(menu.containerId, slot.index, 0, ContainerInput.QUICK_MOVE, player);
			}
		}
		for (int i = 0; i < layout.size(); i++) {
			if (sources[i] < 0) {
				continue;
			}
			int target = grid.get(i).index;
			mc.gameMode.handleContainerInput(menu.containerId, sources[i], 0, ContainerInput.PICKUP, player);
			mc.gameMode.handleContainerInput(menu.containerId, target, 1, ContainerInput.PICKUP, player);
			mc.gameMode.handleContainerInput(menu.containerId, sources[i], 0, ContainerInput.PICKUP, player);
		}
		return true;
	}

	private static void finish(Minecraft mc, Job job) {
		jobs.pollFirst();
		state = State.PLACE;
		Job parent = jobs.peekFirst();
		if (job.depth > 0 && parent != null) {
			if (job.crafted == 0) {
				// The intermediate step failed, so the parent can't continue either.
				finish(mc, parent);
			}
			return;
		}
		if (job.silent || mc.player == null) {
			return;
		}
		Component name = new ItemStack(job.target).getHoverName();
		if (job.crafted > 0) {
			mc.player.sendOverlayMessage(Component.translatable("invtweaks.craft.done", job.crafted, name).withStyle(ChatFormatting.GREEN));
		} else {
			mc.player.sendOverlayMessage(Component.translatable("invtweaks.craft.none", name).withStyle(ChatFormatting.RED));
		}
	}

	// ------------------------------------------------------------------ recipe helpers

	private static List<Entry> entriesFor(Minecraft mc, AbstractCraftingMenu menu, Item target) {
		rebuildIndex(mc, menu);
		return byResult.getOrDefault(target, List.of());
	}

	private static void rebuildIndex(Minecraft mc, AbstractCraftingMenu menu) {
		List<RecipeCollection> collections = mc.player.getRecipeBook().getCollections();
		int grid = menu.getGridWidth() * 10 + menu.getGridHeight();
		if (collections == indexedCollections && grid == indexedGrid) {
			return;
		}
		indexedCollections = collections;
		indexedGrid = grid;
		byResult.clear();
		allEntries.clear();
		ContextMap context = SlotDisplayContext.fromLevel(mc.level);
		for (RecipeCollection collection : collections) {
			for (RecipeDisplayEntry recipe : collection.getRecipes()) {
				if (!fits(recipe.display(), menu) || recipe.craftingRequirements().isEmpty()) {
					continue;
				}
				ItemStack result = recipe.display().result().resolveForFirstStack(context);
				if (result.isEmpty()) {
					continue;
				}
				Entry entry = new Entry(recipe, result);
				allEntries.add(entry);
				byResult.computeIfAbsent(result.getItem(), k -> new ArrayList<>()).add(entry);
			}
		}
	}

	private static boolean fits(RecipeDisplay display, AbstractCraftingMenu menu) {
		int w = menu.getGridWidth();
		int h = menu.getGridHeight();
		return switch (display) {
			case ShapedCraftingRecipeDisplay shaped -> w >= shaped.width() && h >= shaped.height();
			case ShapelessCraftingRecipeDisplay shapeless -> w * h >= shapeless.ingredients().size();
			default -> false;
		};
	}

	/** Counts every stack, ignoring durability, enchantments and other item data. */
	private static StackedContents<Holder<Item>> contents(LocalPlayer player, AbstractCraftingMenu menu) {
		return contents(player, menu, false);
	}

	/**
	 * With {@code strict} only stacks the vanilla recipe book accepts are counted (undamaged, unenchanted, unnamed):
	 * that is what the server uses when it places a recipe for us.
	 */
	private static StackedContents<Holder<Item>> contents(LocalPlayer player, AbstractCraftingMenu menu, boolean strict) {
		StackedContents<Holder<Item>> contents = new StackedContents<>();
		Inventory inventory = player.getInventory();
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = inventory.getItem(i);
			if (strict ? Inventory.isUsableForCrafting(stack) : !stack.isEmpty()) {
				contents.account(stack.typeHolder(), stack.getCount());
			}
		}
		for (Slot slot : menu.getInputGridSlots()) {
			ItemStack stack = slot.getItem();
			if (!stack.isEmpty()) {
				contents.account(stack.typeHolder(), stack.getCount());
			}
		}
		return contents;
	}

	private static int maxCrafts(Entry entry, StackedContents<Holder<Item>> contents) {
		List<Ingredient> requirements = entry.recipe().craftingRequirements().orElse(List.of());
		if (requirements.isEmpty()) {
			return 0;
		}
		return contents.tryPickAll(requirements, Integer.MAX_VALUE, null);
	}

	private static int countMatching(LocalPlayer player, AbstractCraftingMenu menu, Ingredient ingredient) {
		int total = 0;
		Inventory inventory = player.getInventory();
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = inventory.getItem(i);
			if (!stack.isEmpty() && ingredient.test(stack)) {
				total += stack.getCount();
			}
		}
		for (Slot slot : menu.getInputGridSlots()) {
			if (ingredient.test(slot.getItem())) {
				total += slot.getItem().getCount();
			}
		}
		return total;
	}

	private static int countInInventory(LocalPlayer player, Item item) {
		int total = 0;
		Inventory inventory = player.getInventory();
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.is(item)) {
				total += stack.getCount();
			}
		}
		ItemStack offhand = player.getOffhandItem();
		if (offhand.is(item)) {
			total += offhand.getCount();
		}
		return total;
	}

	/**
	 * Finds an ingredient of {@code entry} that is missing and a recipe that can make it
	 * (directly, or itself through one more intermediate step).
	 * The amount is capped by ingredients that can't be crafted: with 1 coal left,
	 * torches only need 1 more stick, not a whole stack.
	 */
	private static @Nullable Prerequisite findPrerequisite(Minecraft mc, AbstractCraftingMenu menu,
			StackedContents<Holder<Item>> contents, Entry entry, int wantedTimes, int depth) {
		List<Ingredient> requirements = entry.recipe().craftingRequirements().orElse(List.of());
		Map<Ingredient, Integer> perCraft = new LinkedHashMap<>();
		for (Ingredient ingredient : requirements) {
			perCraft.merge(ingredient, 1, Integer::sum);
		}
		Map<Ingredient, Integer> have = new HashMap<>();
		Map<Ingredient, Entry> producers = new HashMap<>();
		int times = wantedTimes;
		for (Map.Entry<Ingredient, Integer> need : perCraft.entrySet()) {
			Ingredient ingredient = need.getKey();
			int available = countMatching(mc.player, menu, ingredient);
			have.put(ingredient, available);
			if (available >= need.getValue() * wantedTimes) {
				continue;
			}
			Entry producer = findProducer(mc, menu, contents, entry, ingredient, depth);
			if (producer != null) {
				producers.put(ingredient, producer);
			} else {
				times = Math.min(times, available / need.getValue());
			}
		}
		if (times <= 0) {
			return null;
		}
		for (Map.Entry<Ingredient, Entry> missing : producers.entrySet()) {
			Ingredient ingredient = missing.getKey();
			int want = perCraft.get(ingredient) * times;
			int available = have.get(ingredient);
			if (available >= want) {
				continue;
			}
			Entry producer = missing.getValue();
			int out = Math.max(1, producer.result().getCount());
			int crafts = (int) Math.ceil((want - available) / (double) out);
			int producerMax = maxCrafts(producer, contents);
			return new Prerequisite(producer.result().getItem(), producerMax > 0 ? Math.min(crafts, producerMax) : crafts);
		}
		return null;
	}

	/** A recipe that makes something matching {@code ingredient} and can run now or after one more step. */
	private static @Nullable Entry findProducer(Minecraft mc, AbstractCraftingMenu menu,
			StackedContents<Holder<Item>> contents, Entry consumer, Ingredient ingredient, int depth) {
		Holder<Item> consumerResult = consumer.result().typeHolder();
		for (Entry producer : allEntries) {
			if (producer == consumer || !ingredient.acceptsItem(producer.result().typeHolder())) {
				continue;
			}
			// Skip reversible recipes (block -> ingots -> block) to avoid loops.
			boolean usesConsumerResult = producer.recipe().craftingRequirements().orElse(List.of()).stream()
				.anyMatch(i -> i.acceptsItem(consumerResult));
			if (usesConsumerResult) {
				continue;
			}
			if (maxCrafts(producer, contents) > 0) {
				return producer;
			}
			if (depth < 1 && findPrerequisite(mc, menu, contents, producer, 1, depth + 1) != null) {
				return producer;
			}
		}
		return null;
	}
}

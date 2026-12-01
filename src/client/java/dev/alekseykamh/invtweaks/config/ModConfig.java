package dev.alekseykamh.invtweaks.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import dev.alekseykamh.invtweaks.InvTweaksClient;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** All mod settings. Stored as JSON in config/invtweaks.json. */
public class ModConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("invtweaks.json");

	private static ModConfig instance = new ModConfig();

	// --- Hand refill ---
	public boolean refillEnabled = true;
	public boolean refillOffhand = true;
	public boolean refillBrokenTools = true;

	// --- Durability warnings ---
	public boolean toolWarnings = true;
	public boolean armorWarnings = true;
	/** Warn when durability left is at or below this percent of max... */
	public int warnPercent = 5;
	/** ...or at or below this many uses, whichever is larger. */
	public int warnMinRemaining = 10;
	public boolean warnSound = true;
	public boolean warnHud = true;
	/** Cancel attacking/mining when the held tool has 1 use left. */
	public boolean protectTools = false;

	// --- Autocraft ---
	public boolean autoCraftPanel = true;
	/** Panel collapsed to a small tab by the player. Kept across restarts. */
	public boolean autoCraftPanelHidden = false;
	public boolean autoCraftChain = true;
	public boolean autoCompress = false;
	/** Ticks to wait between autocraft steps (1 tick = 50 ms). */
	public int clickDelayTicks = 1;
	public List<String> favorites = new ArrayList<>(List.of(
		"minecraft:stick", "minecraft:torch", "minecraft:chest", "minecraft:crafting_table"));
	public List<String> compressItems = new ArrayList<>(List.of(
		"minecraft:iron_block", "minecraft:gold_block", "minecraft:diamond_block",
		"minecraft:emerald_block", "minecraft:lapis_block", "minecraft:redstone_block"));

	// --- Random hotbar blocks ---
	public boolean randomBlocks = false;
	public boolean randomFullBlocksOnly = true;
	/** Hotbar slots (0-8) the player switched out of random placement. */
	public List<Integer> randomExcludedSlots = new ArrayList<>();

	public static ModConfig get() {
		return instance;
	}

	public static void load() {
		if (Files.exists(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				ModConfig loaded = GSON.fromJson(reader, ModConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (Exception e) {
				InvTweaksClient.LOGGER.warn("Failed to read {}, using defaults", FILE, e);
				try {
					Files.copy(FILE, FILE.resolveSibling("invtweaks.json.broken"), StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException ignored) {
				}
			}
		}
		instance.sanitize();
		save();
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Path tmp = FILE.resolveSibling("invtweaks.json.tmp");
			try (Writer writer = Files.newBufferedWriter(tmp)) {
				GSON.toJson(instance, writer);
			}
			try {
				Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException e) {
				Files.move(tmp, FILE, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			InvTweaksClient.LOGGER.warn("Failed to save {}", FILE, e);
		}
	}

	private void sanitize() {
		warnPercent = Math.clamp(warnPercent, 0, 100);
		warnMinRemaining = Math.max(0, warnMinRemaining);
		clickDelayTicks = Math.clamp(clickDelayTicks, 0, 20);
		if (favorites == null) favorites = new ArrayList<>();
		if (compressItems == null) compressItems = new ArrayList<>();
		if (randomExcludedSlots == null) randomExcludedSlots = new ArrayList<>();
	}
}

package br.com.codex.survivalcollection;

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Set;

public enum GoalCategory {
	BUILDING("category.building", "category.building.short"),
	FUNCTIONAL_BLOCKS("category.functional", "category.functional.short"),
	TOOLS("category.tools", "category.tools.short"),
	COMBAT("category.combat", "category.combat.short"),
	FOOD("category.food", "category.food.short"),
	POTIONS("category.potions", "category.potions.short"),
	EXPLORATION("category.exploration", "category.exploration.short"),
	RARE("category.rare", "category.rare.short"),
	MATERIALS("category.materials", "category.materials.short"),
	OTHER("category.other", "category.other.short");

	private static final Set<String> FUNCTIONAL_EXACT = Set.of(
			"crafting_table", "furnace", "blast_furnace", "smoker", "stonecutter", "loom",
			"cartography_table", "smithing_table", "fletching_table", "enchanting_table", "grindstone",
			"anvil", "chipped_anvil", "damaged_anvil", "composter", "brewing_stand", "cauldron",
			"bell", "lectern", "beacon", "chest", "trapped_chest", "barrel", "hopper", "dispenser",
			"dropper", "ender_chest", "jukebox", "note_block", "target", "observer", "piston",
			"sticky_piston", "redstone_lamp", "daylight_detector", "lever", "tripwire_hook", "repeater",
			"comparator", "redstone", "rail", "powered_rail", "detector_rail", "activator_rail",
			"campfire", "soul_campfire", "conduit", "respawn_anchor", "lightning_rod", "crafter",
			"copper_bulb", "copper_chest", "vault", "trial_spawner", "chiseled_bookshelf", "beehive",
			"bee_nest", "decorated_pot", "sculk_sensor", "calibrated_sculk_sensor", "sculk_catalyst",
			"sculk_shrieker", "copper_golem_statue"
	);

	private static final Set<String> MATERIAL_PATHS = Set.of(
			"coal", "charcoal", "raw_iron", "raw_copper", "raw_gold", "iron_ingot", "copper_ingot",
			"gold_ingot", "netherite_ingot", "netherite_scrap", "diamond", "emerald", "lapis_lazuli",
			"redstone", "quartz", "amethyst_shard", "echo_shard", "prismarine_shard", "prismarine_crystals",
			"flint", "string", "leather", "feather", "bone", "bone_meal", "gunpowder", "blaze_rod",
			"blaze_powder", "ender_pearl", "ghast_tear", "slime_ball", "magma_cream", "phantom_membrane",
			"scute", "rabbit_hide", "rabbit_foot", "ink_sac", "glow_ink_sac", "nautilus_shell",
			"heart_of_the_sea", "shulker_shell", "obsidian", "crying_obsidian", "ancient_debris",
			"copper_nugget", "iron_nugget", "gold_nugget", "stick", "paper", "book", "honeycomb",
			"honey_bottle", "resin_clump", "resin_brick"
	);

	private final String labelKey;
	private final String shortLabelKey;

	GoalCategory(String labelKey, String shortLabelKey) {
		this.labelKey = labelKey;
		this.shortLabelKey = shortLabelKey;
	}

	public Component label() {
		return ModTexts.component(this.labelKey);
	}

	public Component shortLabel() {
		return ModTexts.component(this.shortLabelKey);
	}

	public static GoalCategory forItem(Item item, String itemPath) {
		String path = itemPath.toLowerCase(Locale.ROOT);

		if (path.startsWith("music_disc_") || path.equals("goat_horn")
				|| path.endsWith("_banner_pattern") || path.endsWith("_smithing_template")
				|| path.endsWith("_pottery_sherd") || path.equals("dragon_head") || path.equals("dragon_egg")) {
			return RARE;
		}
		if (GoalIdentity.isPotionItem(path) || item == Items.ENCHANTED_BOOK) {
			return POTIONS;
		}
		if (item.components().has(DataComponents.FOOD)) {
			return FOOD;
		}
		if (isCombat(path)) {
			return COMBAT;
		}
		if (isTool(path)) {
			return TOOLS;
		}
		if (item instanceof BlockItem && isFunctionalBlock(path)) {
			return FUNCTIONAL_BLOCKS;
		}
		if (isExploration(path)) {
			return EXPLORATION;
		}
		if (item instanceof BlockItem) {
			return BUILDING;
		}
		if (MATERIAL_PATHS.contains(path) || path.startsWith("raw_") || path.endsWith("_ingot")
				|| path.endsWith("_nugget") || path.endsWith("_ore") || path.endsWith("_crystal")) {
			return MATERIALS;
		}
		return OTHER;
	}

	private static boolean isFunctionalBlock(String path) {
		return FUNCTIONAL_EXACT.contains(path) || path.startsWith("shulker_box")
				|| path.endsWith("_door") || path.endsWith("_trapdoor") || path.endsWith("_fence_gate")
				|| path.endsWith("_button") || path.endsWith("_pressure_plate");
	}

	private static boolean isCombat(String path) {
		return path.endsWith("_sword") || path.endsWith("_helmet") || path.endsWith("_chestplate")
				|| path.endsWith("_leggings") || path.endsWith("_boots") || path.equals("shield")
				|| path.equals("bow") || path.equals("crossbow") || path.equals("trident")
				|| path.equals("mace") || path.equals("spear") || path.endsWith("_horse_armor");
	}

	private static boolean isTool(String path) {
		return path.endsWith("_pickaxe") || path.endsWith("_axe") || path.endsWith("_shovel")
				|| path.endsWith("_hoe") || path.equals("shears") || path.equals("brush")
				|| path.equals("fishing_rod") || path.equals("flint_and_steel") || path.equals("spyglass")
				|| path.equals("clock") || path.equals("compass") || path.equals("recovery_compass")
				|| path.equals("lead") || path.equals("name_tag")
				|| path.equals("bucket") || path.endsWith("_bucket")
				|| path.equals("writable_book") || path.equals("written_book");
	}

	private static boolean isExploration(String path) {
		return path.equals("elytra") || path.endsWith("_boat") || path.endsWith("_chest_boat")
				|| path.equals("minecart") || path.endsWith("_minecart") || path.equals("saddle")
				|| path.equals("firework_rocket") || path.equals("end_crystal")
				|| path.equals("ender_eye") || path.equals("map") || path.equals("filled_map");
	}
}

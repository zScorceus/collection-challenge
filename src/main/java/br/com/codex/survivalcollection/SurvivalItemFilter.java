package br.com.codex.survivalcollection;

import net.minecraft.resources.Identifier;

import java.util.Set;

/** Vanilla items with no legitimate survival acquisition path are excluded from goals. */
public final class SurvivalItemFilter {
	private static final Set<String> EXCLUDED_GOALS = Set.of(
			"minecraft:air",
			"minecraft:barrier",
			"minecraft:bedrock",
			"minecraft:budding_amethyst",
			"minecraft:chain_command_block",
			"minecraft:command_block",
			"minecraft:command_block_minecart",
			"minecraft:chorus_plant",
			"minecraft:debug_stick",
			"minecraft:dirt_path",
			// Only one exists per End, so it cannot be a goal for every group.
			"minecraft:dragon_egg",
			"minecraft:end_portal_frame",
			"minecraft:farmland",
			"minecraft:frogspawn",
			"minecraft:infested_chiseled_stone_bricks",
			"minecraft:infested_cobblestone",
			"minecraft:infested_cracked_stone_bricks",
			"minecraft:infested_deepslate",
			"minecraft:infested_mossy_stone_bricks",
			"minecraft:infested_stone",
			"minecraft:infested_stone_bricks",
			"minecraft:jigsaw",
			"minecraft:knowledge_book",
			"minecraft:light",
			"minecraft:petrified_oak_slab",
			"minecraft:powder_snow",
			"minecraft:player_head",
			"minecraft:reinforced_deepslate",
			"minecraft:repeating_command_block",
			"minecraft:spawner",
			"minecraft:structure_block",
			"minecraft:structure_void",
			"minecraft:suspicious_gravel",
			"minecraft:suspicious_sand",
			"minecraft:test_block",
			"minecraft:test_instance_block",
			"minecraft:trial_spawner",
			"minecraft:vault"
	);

	private SurvivalItemFilter() {
	}

	public static boolean isEligible(Identifier itemId) {
		if (!"minecraft".equals(itemId.getNamespace())) {
			return false;
		}

		String id = itemId.toString();
		return !EXCLUDED_GOALS.contains(id) && !itemId.getPath().endsWith("_spawn_egg");
	}
}

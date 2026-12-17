package br.com.codex.survivalcollection;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.InstrumentComponent;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.List;

public final class GoalIdentity {
	private GoalIdentity() {
	}

	public static List<String> goals(ItemStack stack, ChallengeRules rules) {
		Identifier itemId = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
		if (!SurvivalItemFilter.isEligible(itemId) || !isCategoryEnabled(itemId, rules)) {
			return List.of();
		}

		String baseId = itemId.toString();
		if ("minecraft:enchanted_book".equals(baseId) && rules.enchantedBooks()) {
			ItemEnchantments enchantments = stack.get(DataComponents.STORED_ENCHANTMENTS);
			if (enchantments == null || enchantments.isEmpty()) {
				return List.of();
			}

			List<String> goals = new ArrayList<>();
			for (Holder<Enchantment> enchantment : enchantments.keySet()) {
				String enchantmentId = enchantment.unwrapKey().map(key -> key.identifier().toString()).orElse("unknown");
				goals.add(baseId + "#enchantment=" + enchantmentId);
			}
			return goals;
		}

		if ("minecraft:goat_horn".equals(baseId) && rules.goatHorns()) {
			InstrumentComponent component = stack.get(DataComponents.INSTRUMENT);
			if (component != null) {
				String instrumentId = component.instrument().unwrapKey()
						.map(key -> key.identifier().toString()).orElse("unknown");
				return List.of(baseId + "#instrument=" + instrumentId);
			}
		}

		if (rules.potionVariants() && isPotionItem(itemId.getPath())) {
			PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
			if (contents != null && contents.potion().isPresent()) {
				String potionId = contents.potion().orElseThrow().unwrapKey()
						.map(key -> key.identifier().toString()).orElse("unknown");
				return List.of(baseId + "#potion=" + potionId);
			}
		}

		return List.of(baseId);
	}

	static boolean isPotionItem(String path) {
		return "potion".equals(path) || "splash_potion".equals(path)
				|| "lingering_potion".equals(path) || "tipped_arrow".equals(path);
	}

	static boolean isCategoryEnabled(Identifier itemId, ChallengeRules rules) {
		String path = itemId.getPath();
		if (path.startsWith("music_disc_")) {
			return rules.musicDiscs();
		}
		if ("goat_horn".equals(path)) {
			return rules.goatHorns();
		}
		if ("enchanted_book".equals(path)) {
			return rules.enchantedBooks();
		}
		if (path.endsWith("_banner_pattern")) {
			return rules.bannerPatterns();
		}
		if (path.endsWith("_smithing_template")) {
			return rules.smithingTemplates();
		}
		return true;
	}
}

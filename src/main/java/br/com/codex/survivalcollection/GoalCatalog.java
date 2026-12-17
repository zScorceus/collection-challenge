package br.com.codex.survivalcollection;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Counts the distinct goals supported by the current vanilla catalog and rules. */
public final class GoalCatalog {
	// Minecraft 26.4's vanilla data contains 43 enchantments and 8 goat-horn instruments.
	private static final int VANILLA_ENCHANTMENTS = 43;
	private static final int VANILLA_GOAT_HORN_INSTRUMENTS = 8;
	// "empty" is the absence of a potion and "luck" has no survival source;
	// counting them would make the maximum goal impossible to reach.
	private static final java.util.Set<String> UNOBTAINABLE_POTIONS =
			java.util.Set.of("minecraft:empty", "minecraft:luck");

	private GoalCatalog() {
	}

	public static int count(ChallengeRules rules) {
		int total = 0;
		int potionVariants = (int) BuiltInRegistries.POTION.keySet().stream()
				.filter(id -> !UNOBTAINABLE_POTIONS.contains(id.toString()))
				.count();

		for (Item item : BuiltInRegistries.ITEM) {
			Identifier itemId = BuiltInRegistries.ITEM.getKey(item);
			if (!SurvivalItemFilter.isEligible(itemId) || !GoalIdentity.isCategoryEnabled(itemId, rules)) {
				continue;
			}

			String path = itemId.getPath();
			if ("enchanted_book".equals(path) && rules.enchantedBooks()) {
				total += VANILLA_ENCHANTMENTS;
			} else if ("goat_horn".equals(path) && rules.goatHorns()) {
				total += VANILLA_GOAT_HORN_INSTRUMENTS;
			} else if (rules.potionVariants() && GoalIdentity.isPotionItem(path)) {
				total += potionVariants;
			} else {
				total++;
			}
		}

		return total;
	}

	/** Builds the exact survival objectives with category data for the in-game progress screen. */
	public static List<GoalEntry> entries(ChallengeRules rules, RegistryAccess registries) {
		List<GoalEntry> goals = new ArrayList<>();
		Registry<Enchantment> enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
		Registry<Instrument> instruments = registries.lookupOrThrow(Registries.INSTRUMENT);
		Registry<Potion> potions = registries.lookupOrThrow(Registries.POTION);

		for (Item item : BuiltInRegistries.ITEM) {
			Identifier itemId = BuiltInRegistries.ITEM.getKey(item);
			if (!SurvivalItemFilter.isEligible(itemId) || !GoalIdentity.isCategoryEnabled(itemId, rules)) {
				continue;
			}

			String baseId = itemId.toString();
			String path = itemId.getPath();
			GoalCategory category = GoalCategory.forItem(item, path);
			if ("enchanted_book".equals(path) && rules.enchantedBooks()) {
				for (Identifier enchantmentId : enchantments.keySet().stream().sorted().toList()) {
					goals.add(new GoalEntry(baseId + "#enchantment=" + enchantmentId, category, itemId,
							"enchantment=" + enchantmentId));
				}
			} else if ("goat_horn".equals(path) && rules.goatHorns()) {
				for (Identifier instrumentId : instruments.keySet().stream().sorted().toList()) {
					goals.add(new GoalEntry(baseId + "#instrument=" + instrumentId, category, itemId,
							"instrument=" + instrumentId));
				}
			} else if (rules.potionVariants() && GoalIdentity.isPotionItem(path)) {
				for (Identifier potionId : potions.keySet().stream().sorted().toList()) {
					if (UNOBTAINABLE_POTIONS.contains(potionId.toString())) {
						continue;
					}
					goals.add(new GoalEntry(baseId + "#potion=" + potionId, category, itemId,
							"potion=" + potionId));
				}
			} else {
				goals.add(new GoalEntry(baseId, category, itemId, ""));
			}
		}

		goals.sort(Comparator.comparing((GoalEntry goal) -> goal.category().ordinal())
				.thenComparing(goal -> goal.itemId().toString())
				.thenComparing(GoalEntry::variant));
		return List.copyOf(goals);
	}

	public static Component displayName(String goalId, RegistryAccess registries) {
		int variantSeparator = goalId.indexOf('#');
		String itemIdText = variantSeparator < 0 ? goalId : goalId.substring(0, variantSeparator);
		Identifier itemId = Identifier.tryParse(itemIdText);
		if (itemId == null) {
			return Component.literal(goalId);
		}
		Item item = BuiltInRegistries.ITEM.getValue(itemId);
		if (item == null) {
			return Component.literal(goalId);
		}
		Component itemName = new ItemStack(item).getHoverName();
		if (variantSeparator < 0) {
			return itemName;
		}

		String variant = goalId.substring(variantSeparator + 1);
		int valueSeparator = variant.indexOf('=');
		if (valueSeparator < 0) {
			return ModTexts.component("goal.variant", itemName, Component.literal(variant));
		}
		String type = variant.substring(0, valueSeparator);
		Identifier variantId = Identifier.tryParse(variant.substring(valueSeparator + 1));
		if (variantId == null) {
			return ModTexts.component("goal.variant", itemName, Component.literal(variant.substring(valueSeparator + 1)));
		}

		Component variantName = switch (type) {
			case "enchantment" -> registries.lookupOrThrow(Registries.ENCHANTMENT).getValue(variantId) == null
					? Component.literal(variantId.getPath())
					: registries.lookupOrThrow(Registries.ENCHANTMENT).getValue(variantId).description();
			case "instrument" -> registries.lookupOrThrow(Registries.INSTRUMENT).getValue(variantId) == null
					? Component.literal(variantId.getPath())
					: registries.lookupOrThrow(Registries.INSTRUMENT).getValue(variantId).description();
			case "potion" -> {
				var holder = registries.lookupOrThrow(Registries.POTION).get(variantId);
				yield holder.map(value -> PotionContents.createItemStack(item, value).getHoverName())
						.orElseGet(() -> Component.literal(variantId.getPath()));
			}
			default -> Component.literal(variantId.getPath());
		};
		return "potion".equals(type) ? variantName : ModTexts.component("goal.variant", itemName, variantName);
	}
}

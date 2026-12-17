package br.com.codex.survivalcollection;

import net.minecraft.resources.Identifier;

public record GoalEntry(String id, GoalCategory category, Identifier itemId, String variant) {
}

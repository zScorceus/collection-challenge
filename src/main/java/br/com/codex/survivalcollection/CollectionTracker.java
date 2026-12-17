package br.com.codex.survivalcollection;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CollectionTracker {
	private static final Map<UUID, Map<String, Integer>> LAST_INVENTORIES = new HashMap<>();

	private CollectionTracker() {
	}

	public static void resetBaseline(MinecraftServer server) {
		LAST_INVENTORIES.clear();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			LAST_INVENTORIES.put(player.getUUID(), inventoryCounts(player, ChallengeData.get(server).getRules()));
		}
	}

	public static void tick(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isRunning()) {
			LAST_INVENTORIES.clear();
			return;
		}
		if (server.overworld().getGameTime() % 20L == 0L) {
			ChallengeScoreboard.refresh(server, data);
			ChallengeBossBar.refresh(server, data);
		}

		Set<UUID> onlinePlayers = new HashSet<>();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			onlinePlayers.add(player.getUUID());
			Map<String, Integer> current = inventoryCounts(player, data.getRules());
			Map<String, Integer> previous = LAST_INVENTORIES.put(player.getUUID(), current);

			// The first observed inventory is the baseline, so pre-existing items never score.
			if (previous == null || player.isCreative() || player.isSpectator()) {
				continue;
			}

			for (Map.Entry<String, Integer> entry : current.entrySet()) {
				if (entry.getValue() <= previous.getOrDefault(entry.getKey(), 0)) {
					continue;
				}

				if (!data.recordGoal(player, entry.getKey())) {
					continue;
				}

				int progress = data.getProgress(player);
				player.sendSystemMessage(ModTexts.component("tracker.recorded",
						GoalCatalog.displayName(entry.getKey(), server.registryAccess()), progress, data.getTarget()));

				if (data.hasReachedTarget(player)) {
					ChallengeGameEnd.finish(server, player);
					LAST_INVENTORIES.clear();
					return;
				}
			}
		}

		LAST_INVENTORIES.keySet().removeIf(playerId -> !onlinePlayers.contains(playerId));
	}

	private static Map<String, Integer> inventoryCounts(ServerPlayer player, ChallengeRules rules) {
		Map<String, Integer> counts = new HashMap<>();
		var inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty()) {
				continue;
			}

			for (String goal : GoalIdentity.goals(stack, rules)) {
				counts.merge(goal, stack.getCount(), Integer::sum);
			}
		}
		return counts;
	}
}

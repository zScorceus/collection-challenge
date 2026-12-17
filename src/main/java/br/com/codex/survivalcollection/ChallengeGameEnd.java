package br.com.codex.survivalcollection;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Announces the winner, locks players in spectator mode, and freezes the world. */
public final class ChallengeGameEnd {
	private static final Map<MinecraftServer, Boolean> RELEASED =
			Collections.synchronizedMap(new WeakHashMap<>());

	private ChallengeGameEnd() {
	}

	public static void finish(MinecraftServer server, ServerPlayer winner) {
		ChallengeData data = ChallengeData.get(server);
		int progress = data.getProgress(winner);
		String savedWinnerName = winner.getName().getString();
		Component winnerDisplay = winner.getDisplayName();
		String colorName = "blue";
		PlayerTeam team = winner.getTeam();
		if ("teams".equals(data.getMode()) && ChallengeTeams.isChallengeTeam(team)) {
			savedWinnerName = team.getName();
			winnerDisplay = team.getDisplayName();
			colorName = team.getColor().orElse(TeamColor.BLUE).getSerializedName();
		}

		// One win point per player on the winning side: the whole team in
		// team mode (including members currently offline, whose names stay
		// on the scoreboard team), just the winner in individual mode.
		if ("teams".equals(data.getMode()) && ChallengeTeams.isChallengeTeam(team)) {
			for (String memberName : team.getPlayers()) {
				data.recordWin(server, memberName);
			}
		} else {
			data.recordWin(server, winner.getScoreboardName());
		}

		ChallengeScoreboard.finish(server, data, winnerDisplay, progress);
		data.finish(savedWinnerName, colorName, progress);
		ChallengeTeams.refreshNames(server);
		ChallengeBossBar.finish(server, winnerDisplay, colorName, progress, data.getTarget());
		RELEASED.remove(server);

		Component title = ModTexts.component("game_end.title");
		Component subtitle = ModTexts.component("game_end.subtitle", winnerDisplay, progress, data.getTarget());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ChallengeLobby.prepareFinishedSpectator(player);
			lockAndAnnounce(player, title, subtitle);
		}
		server.getPlayerList().broadcastSystemMessage(subtitle, false);
		announceKills(server, data);
		ChallengeDimensionReset.markPending(server);
		server.getPlayerList().broadcastSystemMessage(
				ModTexts.component("dimension_reset.pending"), false);
		server.tickRateManager().setFrozen(true);
	}

	/** Kills of every player in the match, most kills first. */
	private static void announceKills(MinecraftServer server, ChallengeData data) {
		Map<String, Integer> kills = new HashMap<>(data.getKills());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			kills.putIfAbsent(player.getScoreboardName(), 0);
		}
		if (kills.isEmpty()) {
			return;
		}
		List<Map.Entry<String, Integer>> sorted = new ArrayList<>(kills.entrySet());
		sorted.sort((a, b) -> b.getValue().compareTo(a.getValue()));
		server.getPlayerList().broadcastSystemMessage(
				ModTexts.component("game_end.kills_header")
						.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
		for (Map.Entry<String, Integer> entry : sorted) {
			Component name = Component.literal(entry.getKey())
					.withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD);
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (player.getScoreboardName().equals(entry.getKey())) {
					name = ChallengeTeams.decoratedName(server, player);
					break;
				}
			}
			server.getPlayerList().broadcastSystemMessage(
					ModTexts.component("game_end.kills_line", name,
									Component.literal(Integer.toString(entry.getValue()))
											.withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
							.withStyle(ChatFormatting.GRAY), false);
		}
	}

	public static void restore(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (data.isFinished()) {
			RELEASED.remove(server);
		}
	}

	public static void tick(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isFinished() || RELEASED.containsKey(server) || server.tickRateManager().isFrozen()) {
			return;
		}
		if (server.getPlayerList().getPlayers().isEmpty()) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			ChallengeLobby.prepareFinishedSpectator(player);
		}
		server.tickRateManager().setFrozen(true);
	}

	public static void onPlayerJoin(MinecraftServer server, ServerPlayer player) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isFinished()) {
			return;
		}
		ChallengeLobby.prepareFinishedSpectator(player);
		Component title = ModTexts.component("game_end.title");
		Component subtitle = ModTexts.component("game_end.subtitle", winnerComponent(data),
				data.getWinnerProgress(), data.getTarget());
		lockAndAnnounce(player, title, subtitle);
		ChallengeBossBar.addPlayer(server, player);
	}

	public static void unfreezeAndRelease(MinecraftServer server) {
		RELEASED.put(server, true);
		ChallengeLobby.releaseFinishedPlayers(server);
		server.tickRateManager().setFrozen(false);
	}

	public static void clear(MinecraftServer server) {
		RELEASED.remove(server);
		ChallengeLobby.releaseFinishedPlayers(server);
		ChallengeBossBar.stop(server);
		if (server.tickRateManager().isFrozen()) {
			server.tickRateManager().setFrozen(false);
		}
	}

	private static void lockAndAnnounce(ServerPlayer player, Component title, Component subtitle) {
		player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 100, 20));
		player.connection.send(new ClientboundSetTitleTextPacket(title));
		player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
	}

	public static Component winnerComponent(ChallengeData data) {
		if ("teams".equals(data.getMode())) {
			return ChallengeTeams.displayNameForTeam(data.getWinnerName());
		}
		return Component.literal(data.getWinnerName());
	}
}

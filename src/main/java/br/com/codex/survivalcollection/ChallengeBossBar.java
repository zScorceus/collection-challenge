package br.com.codex.survivalcollection;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/** Shows the current leader during play and the winner at the end. */
public final class ChallengeBossBar {
	private static final Map<MinecraftServer, ServerBossEvent> BARS =
			Collections.synchronizedMap(new WeakHashMap<>());

	private ChallengeBossBar() {
	}

	public static void start(MinecraftServer server) {
		stop(server);
		ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(), ModTexts.component("boss.leader_empty"),
				BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
		bar.setVisible(true);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			bar.addPlayer(player);
		}
		BARS.put(server, bar);
		refresh(server, ChallengeData.get(server));
	}

	public static void resume(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (data.isFinished()) {
			restoreWinner(server, data);
		} else if (data.isRunning()) {
			start(server);
		}
	}

	public static void addPlayer(MinecraftServer server, ServerPlayer player) {
		ServerBossEvent bar = BARS.get(server);
		if (bar == null) {
			ChallengeData data = ChallengeData.get(server);
			if (data.isFinished()) {
				restoreWinner(server, data);
			} else if (data.isRunning()) {
				start(server);
			}
			bar = BARS.get(server);
		}
		if (bar != null) {
			bar.addPlayer(player);
		}
	}

	public static void refresh(MinecraftServer server, ChallengeData data) {
		if (!data.isRunning()) {
			return;
		}
		ServerBossEvent bar = BARS.get(server);
		if (bar == null) {
			start(server);
			return;
		}

		Leader leader = findLeader(server, data);
		bar.setProgress(data.getTarget() <= 0 ? 0.0F
				: Math.min(1.0F, (float) leader.progress() / data.getTarget()));
		bar.setColor(leader.color());
		if (leader.tied()) {
			bar.setName(ModTexts.component("boss.tie_progress", leader.progress(), data.getTarget()));
		} else {
			bar.setName(ModTexts.component("boss.leading_progress", leader.label(), leader.progress(), data.getTarget()));
		}
	}

	public static void finish(MinecraftServer server, Component winner, String colorName, int progress, int target) {
		ServerBossEvent bar = BARS.get(server);
		if (bar == null) {
			start(server);
			bar = BARS.get(server);
		}
		if (bar == null) {
			return;
		}
		bar.setName(ModTexts.component("boss.winner", winner, progress, target));
		bar.setProgress(1.0F);
		bar.setColor(colorFor(colorName));
		bar.setVisible(true);
	}

	public static void restoreWinner(MinecraftServer server, ChallengeData data) {
		ServerBossEvent bar = new ServerBossEvent(UUID.randomUUID(),
				ModTexts.component("boss.winner", ChallengeGameEnd.winnerComponent(data),
						data.getWinnerProgress(), data.getTarget()),
				colorFor(data.getWinnerColor()), BossEvent.BossBarOverlay.PROGRESS);
		bar.setProgress(1.0F);
		bar.setVisible(true);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			bar.addPlayer(player);
		}
		BARS.put(server, bar);
	}

	public static void stop(MinecraftServer server) {
		ServerBossEvent bar = BARS.remove(server);
		if (bar != null) {
			bar.setVisible(false);
			bar.removeAllPlayers();
		}
	}

	private static Leader findLeader(MinecraftServer server, ChallengeData data) {
		List<Leader> leaders = new ArrayList<>();
		if ("teams".equals(data.getMode())) {
			for (PlayerTeam team : ChallengeTeams.getChallengeTeams(server.getScoreboard())) {
				TeamColor teamColor = team.getColor().orElse(TeamColor.BLUE);
				leaders.add(new Leader(team.getDisplayName(), data.getProgressForGroup("team:" + team.getName()),
						colorFor(teamColor.getSerializedName()), false));
			}
		} else {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				leaders.add(new Leader(player.getDisplayName(), data.getProgress(player), BossEvent.BossBarColor.BLUE, false));
			}
		}

		if (leaders.isEmpty()) {
			return new Leader(ModTexts.component("boss.no_players"), 0, BossEvent.BossBarColor.BLUE, false);
		}
		int best = leaders.stream().mapToInt(Leader::progress).max().orElse(0);
		List<Leader> leadersAtBest = leaders.stream().filter(leader -> leader.progress() == best).toList();
		if (leadersAtBest.size() > 1) {
			return new Leader(ModTexts.component("boss.tie"), best, BossEvent.BossBarColor.PURPLE, true);
		}
		Leader leader = leadersAtBest.getFirst();
		return new Leader(leader.label(), leader.progress(), leader.color(), false);
	}

	private static BossEvent.BossBarColor colorFor(String colorName) {
		return switch (colorName) {
			case "red" -> BossEvent.BossBarColor.RED;
			case "green" -> BossEvent.BossBarColor.GREEN;
			case "yellow", "gold" -> BossEvent.BossBarColor.YELLOW;
			case "light_purple" -> BossEvent.BossBarColor.PURPLE;
			case "white" -> BossEvent.BossBarColor.WHITE;
			default -> BossEvent.BossBarColor.BLUE;
		};
	}

	private record Leader(Component label, int progress, BossEvent.BossBarColor color, boolean tied) {
	}
}

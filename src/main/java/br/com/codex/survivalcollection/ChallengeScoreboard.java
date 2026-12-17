package br.com.codex.survivalcollection;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/** Keeps challenge progress on the sidebar and death totals in the player list. */
public final class ChallengeScoreboard {
	private static final String PROGRESS_OBJECTIVE = "scmod_progress";
	private static final String DEATHS_OBJECTIVE = "scmod_deaths";

	private ChallengeScoreboard() {
	}

	public static void start(MinecraftServer server) {
		ServerScoreboard scoreboard = server.getScoreboard();
		removeObjective(scoreboard, PROGRESS_OBJECTIVE);
		removeObjective(scoreboard, DEATHS_OBJECTIVE);

		Objective progress = scoreboard.addObjective(PROGRESS_OBJECTIVE, ObjectiveCriteria.DUMMY,
				ModTexts.component("scoreboard.title"), ObjectiveCriteria.RenderType.INTEGER, true, null);
		Objective deaths = scoreboard.addObjective(DEATHS_OBJECTIVE, ObjectiveCriteria.DEATH_COUNT,
				ModTexts.component("scoreboard.deaths"), ObjectiveCriteria.RenderType.INTEGER, true, null);
		scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, progress);
		scoreboard.setDisplayObjective(DisplaySlot.LIST, deaths);
		refresh(server, ChallengeData.get(server));
	}

	public static void refresh(MinecraftServer server, ChallengeData data) {
		if (!data.isRunning()) {
			return;
		}

		ServerScoreboard scoreboard = server.getScoreboard();
		Objective progress = scoreboard.getObjective(PROGRESS_OBJECTIVE);
		if (progress == null) {
			start(server);
			return;
		}
		if (scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR) != progress) {
			scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, progress);
		}
		Objective deaths = scoreboard.getObjective(DEATHS_OBJECTIVE);
		if (deaths == null) {
			deaths = scoreboard.addObjective(DEATHS_OBJECTIVE, ObjectiveCriteria.DEATH_COUNT,
					ModTexts.component("scoreboard.deaths"), ObjectiveCriteria.RenderType.INTEGER, true, null);
		}
		if (scoreboard.getDisplayObjective(DisplaySlot.LIST) != deaths) {
			scoreboard.setDisplayObjective(DisplaySlot.LIST, deaths);
		}

		String elapsed = formatDuration(data.getElapsedTicks(server) / 20L);
		progress.setDisplayName(ModTexts.component("scoreboard.target_time", data.getTarget(), elapsed));

		if ("teams".equals(data.getMode())) {
			for (var team : ChallengeTeams.getChallengeTeams(scoreboard)) {
				setEntry(scoreboard, progress, team.getName(), team.getDisplayName(),
						data.getProgressForGroup("team:" + team.getName()));
			}
			return;
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			String entry = "scmod_p_" + player.getUUID().toString().replace("-", "");
			setEntry(scoreboard, progress, entry, player.getName().getString(), data.getProgress(player));
		}
	}

	public static void finish(MinecraftServer server, ChallengeData data, Component winner, int progress) {
		refresh(server, data);
		Objective objective = server.getScoreboard().getObjective(PROGRESS_OBJECTIVE);
		if (objective != null) {
			objective.setDisplayName(ModTexts.component("scoreboard.winner", winner, progress, data.getTarget()));
			server.getScoreboard().setDisplayObjective(DisplaySlot.SIDEBAR, objective);
		}
	}

	public static void stop(MinecraftServer server) {
		ServerScoreboard scoreboard = server.getScoreboard();
		Objective progress = scoreboard.getObjective(PROGRESS_OBJECTIVE);
		Objective deaths = scoreboard.getObjective(DEATHS_OBJECTIVE);
		if (scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR) == progress) {
			scoreboard.setDisplayObjective(DisplaySlot.SIDEBAR, null);
		}
		if (scoreboard.getDisplayObjective(DisplaySlot.LIST) == deaths) {
			scoreboard.setDisplayObjective(DisplaySlot.LIST, null);
		}
		if (progress != null) {
			scoreboard.removeObjective(progress);
		}
		if (deaths != null) {
			scoreboard.removeObjective(deaths);
		}
	}

	private static void setEntry(ServerScoreboard scoreboard, Objective objective, String id, String label, int value) {
		setEntry(scoreboard, objective, id, Component.literal(label), value);
	}

	private static void setEntry(ServerScoreboard scoreboard, Objective objective, String id, Component label, int value) {
		ScoreAccess score = scoreboard.getOrCreatePlayerScore(ScoreHolder.forNameOnly(id), objective);
		score.set(value);
		score.display(label);
	}

	private static void removeObjective(ServerScoreboard scoreboard, String name) {
		Objective objective = scoreboard.getObjective(name);
		if (objective != null) {
			scoreboard.removeObjective(objective);
		}
	}

	private static String formatDuration(long totalSeconds) {
		long hours = totalSeconds / 3600L;
		long minutes = (totalSeconds / 60L) % 60L;
		long seconds = totalSeconds % 60L;
		if (hours > 0L) {
			return hours + ":" + twoDigits(minutes) + ":" + twoDigits(seconds);
		}
		return twoDigits(totalSeconds / 60L) + ":" + twoDigits(seconds);
	}

	private static String twoDigits(long value) {
		return value < 10L ? "0" + value : Long.toString(value);
	}
}

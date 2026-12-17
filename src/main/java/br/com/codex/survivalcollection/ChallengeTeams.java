package br.com.codex.survivalcollection;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

public final class ChallengeTeams {
	private static final List<TeamColor> COLORS = List.of(
			TeamColor.BLUE,
			TeamColor.RED,
			TeamColor.GREEN,
			TeamColor.YELLOW,
			TeamColor.AQUA,
			TeamColor.GOLD,
			TeamColor.LIGHT_PURPLE,
			TeamColor.WHITE
	);
	private static final String TEAM_PREFIX = "scmod_team_";

	private ChallengeTeams() {
	}

	public static void configure(MinecraftServer server, int teamCount) {
		ServerScoreboard scoreboard = server.getScoreboard();
		for (int index = 0; index < COLORS.size(); index++) {
			String name = teamName(index);
			if (index >= teamCount) {
				PlayerTeam stale = scoreboard.getPlayerTeam(name);
				if (stale != null) {
					scoreboard.removePlayerTeam(stale);
				}
				continue;
			}

			TeamColor color = COLORS.get(index);
			PlayerTeam team = scoreboard.getPlayerTeam(name);
			if (team == null) {
				team = scoreboard.addPlayerTeam(name);
			}
			team.setDisplayName(ModTexts.component("team.name", ModTexts.component(colorKey(color)))
					.withStyle(style -> style.withColor(color.textColor())));
			team.setColor(Optional.of(color));
			// Teammates never hurt each other, even with PvP on.
			team.setAllowFriendlyFire(false);
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (getChallengeTeam(player.getTeam()) == null) {
				assignToSmallestTeam(server, player);
			}
		}
	}

	public static void assignJoiningPlayer(MinecraftServer server, ServerPlayer player) {
		reconcilePlayer(server, player);
		ChallengeData data = ChallengeData.get(server);
		if (data.isWaitingInLobby()) {
			LobbyOptions options = data.getLobbyOptions();
			if ("teams".equals(options.mode())) {
				configure(server, options.teamCount());
				if (getChallengeTeam(player.getTeam()) == null) {
					assignToSmallestTeam(server, player);
				}
				player.sendSystemMessage(ModTexts.component("team.lobby_picker_hint"));
				sendTeamPicker(player, server);
			}
			ChallengeLobby.lockInLobby(player);
			player.sendSystemMessage(ModTexts.component("team.waiting_for_host"));
			return;
		}

		if (data.isRunning() && "teams".equals(data.getMode())) {
			if (getChallengeTeam(player.getTeam()) == null) {
				assignToSmallestTeam(server, player);
			}
		}
	}

	/**
	 * Whether team colours apply right now: a team lobby, a running team
	 * match, or the frozen end screen of one. Anything else (individual
	 * lobby or match, idle world) means normal name colours.
	 */
	public static boolean teamColorsActive(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (data.isWaitingInLobby()) {
			return "teams".equals(data.getLobbyOptions().mode());
		}
		if (data.isRunning() || data.isFinished()) {
			return "teams".equals(data.getMode());
		}
		return false;
	}

	/**
	 * Drops stale challenge-team membership when team colours are not
	 * active, so a player who left a team match and rejoins during an
	 * individual match (or an idle world) gets their normal name colour
	 * back instead of keeping the old team's.
	 */
	public static void reconcilePlayer(MinecraftServer server, ServerPlayer player) {
		if (!teamColorsActive(server) && isChallengeTeam(player.getTeam())) {
			server.getScoreboard().removePlayerFromTeam(player.getScoreboardName());
		}
	}

	/** Reconciles every online player and pushes fresh tab names to all. */
	public static void refreshNames(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		if (players.isEmpty()) {
			return;
		}
		for (ServerPlayer player : players) {
			reconcilePlayer(server, player);
		}
		var packet = new ClientboundPlayerInfoUpdatePacket(
				EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME),
				players);
		for (ServerPlayer player : players) {
			player.connection.send(packet);
		}
	}

	/**
	 * "[wins] Name", coloured by team while team colours are active and in
	 * the normal colour otherwise. Used for both chat and the tab list so
	 * the two always agree.
	 */
	public static Component decoratedName(MinecraftServer server, ServerPlayer player) {
		int wins = ChallengeData.get(server).getWins(player);
		MutableComponent name = Component.literal("[" + wins + "] ")
				.append(Component.literal(player.getName().getString()));
		PlayerTeam team = player.getTeam();
		if (teamColorsActive(server) && isChallengeTeam(team) && team.getColor().isPresent()) {
			name.withStyle(style -> style.withColor(team.getColor().get().textColor()));
		}
		return name;
	}

	public static boolean selectTeam(MinecraftServer server, ServerPlayer player, String colorName) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isWaitingInLobby() || !"teams".equals(data.getLobbyOptions().mode())) {
			return false;
		}

		TeamColor requested = TeamColor.byName(colorName);
		if (requested == null) {
			return false;
		}
		for (PlayerTeam team : getChallengeTeams(server.getScoreboard())) {
			if (team.getColor().orElse(null) == requested) {
				PlayerTeam previousTeam = player.getTeam();
				server.getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
				player.sendSystemMessage(ModTexts.component("team.joined", ModTexts.component(colorKey(requested)))
						.withStyle(style -> style.withColor(requested.textColor())));
				ChallengeLobby.onTeamChosen(server, player, previousTeam != team);
				refreshNames(server);
				return true;
			}
		}
		return false;
	}

	public static void sendTeamPicker(ServerPlayer player, MinecraftServer server) {
		List<PlayerTeam> teams = getChallengeTeams(server.getScoreboard());
		if (teams.isEmpty()) {
			return;
		}

		var choices = ModTexts.component("team.choose");
		for (PlayerTeam team : teams) {
			TeamColor color = team.getColor().orElse(TeamColor.WHITE);
			Component button = ModTexts.component("team.choice", ModTexts.component(colorKey(color)))
					.withStyle(style -> style.withColor(color.textColor()).withUnderlined(true)
							.withClickEvent(new ClickEvent.RunCommand("/colecao escolher " + color.getSerializedName())));
			choices.append(button);
		}
		player.sendSystemMessage(choices);
	}

	public static List<PlayerTeam> getChallengeTeams(ServerScoreboard scoreboard) {
		List<PlayerTeam> teams = new ArrayList<>();
		for (int index = 0; index < COLORS.size(); index++) {
			PlayerTeam team = scoreboard.getPlayerTeam(teamName(index));
			if (team != null) {
				teams.add(team);
			}
		}
		return teams;
	}

	public static boolean isChallengeTeam(PlayerTeam team) {
		return team != null && team.getName().startsWith(TEAM_PREFIX);
	}

	public static void prepareForStart(MinecraftServer server, int teamCount) {
		configure(server, teamCount);
	}

	public static void cleanup(MinecraftServer server) {
		ServerScoreboard scoreboard = server.getScoreboard();
		for (int index = 0; index < COLORS.size(); index++) {
			PlayerTeam team = scoreboard.getPlayerTeam(teamName(index));
			if (team != null) {
				scoreboard.removePlayerTeam(team);
			}
		}
		for (String legacyName : List.of("scmod_azul", "scmod_vermelho")) {
			PlayerTeam legacy = scoreboard.getPlayerTeam(legacyName);
			if (legacy != null) {
				scoreboard.removePlayerTeam(legacy);
			}
		}
	}

	private static PlayerTeam getChallengeTeam(PlayerTeam current) {
		return isChallengeTeam(current) ? current : null;
	}

	private static void assignToSmallestTeam(MinecraftServer server, ServerPlayer player) {
		List<PlayerTeam> teams = getChallengeTeams(server.getScoreboard());
		if (teams.isEmpty()) {
			return;
		}
		PlayerTeam destination = teams.get(0);
		int smallest = countPlayers(server, destination);
		for (int index = 1; index < teams.size(); index++) {
			PlayerTeam candidate = teams.get(index);
			int count = countPlayers(server, candidate);
			if (count < smallest) {
				destination = candidate;
				smallest = count;
			}
		}
		server.getScoreboard().addPlayerToTeam(player.getScoreboardName(), destination);
	}

	private static int countPlayers(MinecraftServer server, PlayerTeam team) {
		int count = 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (team.equals(player.getTeam())) {
				count++;
			}
		}
		return count;
	}

	private static String teamName(int index) {
		return TEAM_PREFIX + index;
	}

	public static String colorKey(TeamColor color) {
		return switch (color) {
			case BLUE -> "color.blue";
			case RED -> "color.red";
			case GREEN -> "color.green";
			case YELLOW -> "color.yellow";
			case AQUA -> "color.cyan";
			case GOLD -> "color.orange";
			case LIGHT_PURPLE -> "color.purple";
			case WHITE -> "color.white";
			default -> "color." + color.getSerializedName();
		};
	}

	public static Component displayNameForTeam(String teamName) {
		if (!teamName.startsWith(TEAM_PREFIX)) {
			return Component.literal(teamName);
		}
		try {
			int index = Integer.parseInt(teamName.substring(TEAM_PREFIX.length()));
			if (index >= 0 && index < COLORS.size()) {
				return ModTexts.component("team.name", ModTexts.component(colorKey(COLORS.get(index)))
						.withStyle(style -> style.withColor(COLORS.get(index).textColor())));
			}
		} catch (NumberFormatException ignored) {
			// Use the saved literal label for unknown or legacy team names.
		}
		return Component.literal(teamName);
	}
}

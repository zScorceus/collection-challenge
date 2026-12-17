package br.com.codex.survivalcollection;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

public final class ChallengeCommands {
	private ChallengeCommands() {
	}

	public static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
			dispatcher.register(tree("colecao", "iniciar", "pronto", "nao-pronto", "parar",
					"resetar-dimensoes", "status", "progresso", "equipes", "escolher", "forcar-inicio"));
			dispatcher.register(tree("collection", "start", "ready", "not-ready", "stop",
					"reset-dimensions", "status", "progress", "teams", "choose", "force-start"));
		});
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> tree(
			String root, String start, String ready, String notReady, String stop,
			String resetDimensions, String status, String progress, String teams, String choose,
			String forceStart) {
		return Commands.literal(root)
						.then(Commands.literal(start)
								.executes(context -> openSetup(context, null, null))
								.then(Commands.argument("meta", IntegerArgument.integer(1, 10000))
										.executes(context -> openSetup(context,
											IntegerArgument.getInteger(context, "meta"), null))
										.then(Commands.argument("modo", StringArgument.word())
											.executes(context -> openSetup(context,
												IntegerArgument.getInteger(context, "meta"),
												StringArgument.getString(context, "modo"))))))
						.then(Commands.literal(ready)
								.executes(context -> {
									ChallengeLobby.setReady(context.getSource().getServer(),
											context.getSource().getPlayerOrException(), true);
									return 1;
								}))
						.then(Commands.literal(notReady)
								.executes(context -> {
									ChallengeLobby.setReady(context.getSource().getServer(),
											context.getSource().getPlayerOrException(), false);
									return 1;
								}))
						.then(Commands.literal(forceStart)
								.executes(context -> {
									var source = context.getSource();
									return ChallengeLobby.forceStart(source.getServer(),
											source.getPlayerOrException()) ? 1 : 0;
								}))
						.then(Commands.literal(stop)
								.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_MODERATOR)))
								.executes(context -> {
									ChallengeLobby.cancel(context.getSource().getServer());
									ChallengeGameEnd.clear(context.getSource().getServer());
									ChallengeData.get(context.getSource().getServer()).stop();
									ChallengeScoreboard.stop(context.getSource().getServer());
									ChallengeTeams.cleanup(context.getSource().getServer());
									CollectionTracker.resetBaseline(context.getSource().getServer());
									ChallengeTeams.refreshNames(context.getSource().getServer());
									ChallengeDimensionReset.markPending(context.getSource().getServer());
									context.getSource().sendSuccess(() -> ModTexts.component("command.stopped"), true);
									context.getSource().getServer().getPlayerList().broadcastSystemMessage(
											ModTexts.component("dimension_reset.pending"), false);
									return 1;
								}))
						.then(Commands.literal(resetDimensions)
								.requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_MODERATOR)))
								.executes(context -> {
									if (ChallengeData.get(context.getSource().getServer()).isRunning()) {
										context.getSource().sendFailure(
												ModTexts.component("dimension_reset.while_running"));
										return 0;
									}
									boolean marked = ChallengeDimensionReset.markPending(
											context.getSource().getServer());
									context.getSource().sendSuccess(() -> ModTexts.component(
											marked ? "dimension_reset.pending" : "dimension_reset.already_pending"), true);
									return 1;
								}))
						.then(Commands.literal(status)
								.executes(context -> {
									var source = context.getSource();
									var player = source.getPlayerOrException();
									ChallengeData data = ChallengeData.get(source.getServer());
									Component statusText = data.isRunning()
											? ModTexts.component("command.status.progress", data.getProgress(player), data.getTarget(),
												ModTexts.component("mode." + data.getMode()))
											: ModTexts.component("command.status.none");
									source.sendSuccess(() -> statusText, false);
									return 1;
								}))
						.then(Commands.literal(progress)
								.executes(context -> {
									var source = context.getSource();
									var player = source.getPlayerOrException();
									ChallengeNetworking.sendProgress(source.getServer(), player);
									return 1;
								}))
						.then(Commands.literal(teams)
							.executes(context -> {
								var player = context.getSource().getPlayerOrException();
								ChallengeData data = ChallengeData.get(context.getSource().getServer());
								if (!data.isWaitingInLobby() || !"teams".equals(data.getLobbyOptions().mode())) {
									player.sendSystemMessage(ModTexts.component("command.teams.only_lobby"));
									return 0;
								}
								ChallengeTeams.sendTeamPicker(player, context.getSource().getServer());
								return 1;
							}))
						.then(Commands.literal(choose)
							.then(Commands.argument("cor", StringArgument.word())
								.executes(context -> {
									var source = context.getSource();
									var player = source.getPlayerOrException();
									String color = StringArgument.getString(context, "cor");
									if (ChallengeTeams.selectTeam(source.getServer(), player, color)) {
										return 1;
									}
									player.sendSystemMessage(ModTexts.component("command.team_unavailable"));
									return 0;
								})))
		;
	}

	private static int openSetup(
			com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context,
		Integer requestedGoal,
		String requestedMode
	) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		var source = context.getSource();
		var server = source.getServer();
		var player = source.getPlayerOrException();
		if (!server.isSingleplayerOwner(player.nameAndId())
				&& !source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR)) {
			source.sendFailure(ModTexts.component("command.host_only"));
			return 0;
		}
		ChallengeData data = ChallengeData.get(server);
		if (data.isRunning()) {
			source.sendFailure(ModTexts.component("command.already_running"));
			return 0;
		}
		String requestedModeValue = null;
		if (requestedMode != null) {
			if (requestedMode.equalsIgnoreCase("individual") || requestedMode.equalsIgnoreCase("solo")) {
				requestedModeValue = "individual";
			} else if (requestedMode.equalsIgnoreCase("equipe") || requestedMode.equalsIgnoreCase("equipes")
					|| requestedMode.equalsIgnoreCase("team") || requestedMode.equalsIgnoreCase("teams")) {
				requestedModeValue = "teams";
			} else {
				source.sendFailure(ModTexts.component("command.invalid_mode"));
				return 0;
			}
		}

		if (data.isFinished()) {
			ChallengeGameEnd.clear(server);
			data.stop();
			ChallengeScoreboard.stop(server);
			ChallengeTeams.cleanup(server);
		}
		if (!data.isWaitingInLobby()) {
			ChallengeLobby.begin(server, LobbyOptions.defaults());
			data = ChallengeData.get(server);
		}

		LobbyOptions current = data.getLobbyOptions();
		String mode = requestedModeValue == null ? current.mode() : requestedModeValue;
		LobbyOptions requested = new LobbyOptions(requestedGoal == null ? current.goal() : requestedGoal,
				mode, current.keepInventory(), current.nightVision(), current.startingElytra(),
				current.difficulty(), current.rules(), current.teamCount(), current.spawnDistance(),
				current.pvp(), current.sameSpawn());
		ChallengeNetworking.openSetup(server, player, requested, true);
		return 1;
	}
}

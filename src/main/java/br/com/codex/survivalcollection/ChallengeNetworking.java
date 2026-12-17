package br.com.codex.survivalcollection;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;

public final class ChallengeNetworking {
	private ChallengeNetworking() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(ChallengeProgressPayload.TYPE, ChallengeProgressPayload.CODEC, 2 * 1024 * 1024);
		PayloadTypeRegistry.clientboundPlay().register(ChallengeLockPayload.TYPE, ChallengeLockPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenChallengeSetupPayload.TYPE, OpenChallengeSetupPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RefreshProgressPayload.TYPE, RefreshProgressPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SaveChallengeSetupPayload.TYPE,
				SaveChallengeSetupPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(RefreshProgressPayload.TYPE,
				(payload, context) -> sendProgress(context.server(), context.player()));
		ServerPlayNetworking.registerGlobalReceiver(SaveChallengeSetupPayload.TYPE, (payload, context) -> {
			MinecraftServer server = context.server();
			ServerPlayer player = context.player();
			// Only the singleplayer host or a server operator may configure.
			if (!server.isSingleplayerOwner(player.nameAndId())
					&& !server.getPlayerList().isOp(player.nameAndId())) {
				player.sendSystemMessage(ModTexts.component("command.host_only"));
				return;
			}
			if (ChallengeLobby.updateOptions(server, payload.options()) && payload.autoStart()) {
				ChallengeLobby.beginSelectionOrCountdown(server);
			}
		});
	}

	public static void openSetup(MinecraftServer server, ServerPlayer player, LobbyOptions requested, boolean autoStart) {
		if (!ServerPlayNetworking.canSend(player, OpenChallengeSetupPayload.TYPE)) {
			player.sendSystemMessage(ModTexts.component("network.setup_mod_required"));
			return;
		}
		ServerPlayNetworking.send(player, new OpenChallengeSetupPayload(requested, autoStart));
	}

	public static void sendProgress(MinecraftServer server, ServerPlayer player) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isRunning()) {
			player.sendSystemMessage(ModTexts.component("network.no_active_challenge"));
			return;
		}
		if (!ServerPlayNetworking.canSend(player, ChallengeProgressPayload.TYPE)) {
			player.sendSystemMessage(ModTexts.component("network.progress_mod_required"));
			return;
		}

		boolean teams = "teams".equals(data.getMode());
		// "player:<name>" marks a teamless player so the screen does not
		// treat the name as a team colour key.
		String groupName = "player:" + player.getName().getString();
		if (teams) {
			PlayerTeam team = player.getTeam();
			if (ChallengeTeams.isChallengeTeam(team)) {
				groupName = ChallengeTeams.colorKey(team.getColor()
						.orElse(net.minecraft.world.scores.TeamColor.BLUE)).substring("color.".length());
			}
		}

		var goals = GoalCatalog.entries(data.getRules(), server.registryAccess());
		ServerPlayNetworking.send(player, new ChallengeProgressPayload(
				data.getTarget(), teams, groupName, goals, data.getCollectedGoals(player)));
	}
}

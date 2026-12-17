package br.com.codex.survivalcollection;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.GameType;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** Manages the waiting room before a LAN collection challenge begins. */
public final class ChallengeLobby {
	private static final int COUNTDOWN_TICKS = 10 * 20;
	private static final int CHUNK_POLL_TICKS = 10;
	private static final int CHUNK_SETTLE_TICKS = 2 * 20;
	private static final int MAX_CHUNK_WAIT_TICKS = 2 * 60 * 20;
	private static final Map<MinecraftServer, LobbyOptions> LOBBIES = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<MinecraftServer, Integer> COUNTDOWNS = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<MinecraftServer, Integer> CHUNK_WAITS = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<MinecraftServer, Integer> SETTLE_COUNTS = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<MinecraftServer, TeamSelection> TEAM_SELECTIONS = Collections.synchronizedMap(new WeakHashMap<>());
	/** Players who confirmed ready; present only during the ready check. */
	private static final Map<MinecraftServer, Set<UUID>> READY_CHECKS = Collections.synchronizedMap(new WeakHashMap<>());
	private static final Map<UUID, LockedPosition> LOCKED_PLAYERS = Collections.synchronizedMap(new HashMap<>());

	private ChallengeLobby() {
	}

	public static void begin(MinecraftServer server, LobbyOptions options) {
		clearStartPhases(server);
		TEAM_SELECTIONS.remove(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			releaseMovementLock(player);
		}
		ChallengeData data = ChallengeData.get(server);
		data.prepareLobby(options);
		data.rollSpawnRotation();
		LOBBIES.put(server, options);
		// Clean slate starts at the lobby door: nothing carried in can be
		// dropped at the spawn during the countdown and picked back up.
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			clearCarriedItems(player);
		}
		COUNTDOWNS.remove(server);

		if ("teams".equals(options.mode())) {
			ChallengeTeams.configure(server, options.teamCount());
		} else {
			ChallengeTeams.cleanup(server);
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			lockInLobby(player);
		}
		ChallengeTeams.refreshNames(server);
		server.getPlayerList().broadcastSystemMessage(
				ModTexts.component("lobby.opened").withStyle(ChatFormatting.GRAY), false);
		server.getPlayerList().broadcastSystemMessage(
				ModTexts.component("lobby.locked_hint").withStyle(ChatFormatting.GRAY), false);
		if ("teams".equals(options.mode())) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				ChallengeTeams.sendTeamPicker(player, server);
			}
		}
	}

	/** Inventory, ender chest and cursor item, wiped. */
	static void clearCarriedItems(ServerPlayer player) {
		player.getInventory().clearContent();
		player.getEnderChestInventory().clearContent();
		player.containerMenu.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
	}

	public static boolean updateOptions(MinecraftServer server, LobbyOptions options) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isWaitingInLobby() || !LOBBIES.containsKey(server)) {
			return false;
		}

		LobbyOptions previous = data.getLobbyOptions();
		data.prepareLobby(options);
		LOBBIES.put(server, options);
		clearStartPhases(server);
		TEAM_SELECTIONS.remove(server);

		if ("teams".equals(options.mode())) {
			if (!"teams".equals(previous.mode()) || previous.teamCount() != options.teamCount()) {
				ChallengeTeams.configure(server, options.teamCount());
			}
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				ChallengeTeams.sendTeamPicker(player, server);
			}
		} else if ("teams".equals(previous.mode())) {
			ChallengeTeams.cleanup(server);
		}

		ChallengeTeams.refreshNames(server);
		server.getPlayerList().broadcastSystemMessage(ModTexts.component("lobby.options_updated"), false);
		return true;
	}

	public static void beginSelectionOrCountdown(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isWaitingInLobby() || !LOBBIES.containsKey(server)) {
			return;
		}
		if (!"teams".equals(data.getLobbyOptions().mode())) {
			TEAM_SELECTIONS.remove(server);
			beginCountdown(server);
			return;
		}

		ChallengeTeams.configure(server, data.getLobbyOptions().teamCount());
		TeamSelection selection = new TeamSelection();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			selection.required.add(player.getUUID());
		}
		TEAM_SELECTIONS.put(server, selection);
		server.getPlayerList().broadcastSystemMessage(ModTexts.component("lobby.choose_team"), false);
	}

	public static void resume(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (!data.isWaitingInLobby()) {
			return;
		}
		LobbyOptions options = data.getLobbyOptions();
		LOBBIES.put(server, options);
		if ("teams".equals(options.mode())) {
			ChallengeTeams.configure(server, options.teamCount());
		}
		COUNTDOWNS.remove(server);
	}

	public static boolean isWaiting(MinecraftServer server) {
		return server != null && LOBBIES.containsKey(server);
	}

	public static boolean isCountingDown(MinecraftServer server) {
		return COUNTDOWNS.containsKey(server);
	}

	public static boolean isWaitingForTeamChoices(MinecraftServer server) {
		TeamSelection selection = TEAM_SELECTIONS.get(server);
		return selection != null && !allPlayersChose(selection);
	}

	/**
	 * Asks every online player, host included, to confirm they are ready.
	 * The countdown (teleports, terrain loading, stronghold generation)
	 * only begins once everyone has clicked ready.
	 */
	public static boolean beginCountdown(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (!LOBBIES.containsKey(server) || !data.isWaitingInLobby() || hasStartPhase(server)) {
			return false;
		}
		TeamSelection selection = TEAM_SELECTIONS.get(server);
		if (selection != null && !allPlayersChose(selection)) {
			return false;
		}
		READY_CHECKS.put(server, new HashSet<>());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			sendReadyPrompt(server, player);
		}
		updateReadyActionBar(server);
		return true;
	}

	public static void setReady(MinecraftServer server, ServerPlayer player, boolean ready) {
		Set<UUID> readyPlayers = READY_CHECKS.get(server);
		if (readyPlayers == null) {
			return;
		}
		if (ready) {
			readyPlayers.add(player.getUUID());
		} else {
			readyPlayers.remove(player.getUUID());
		}
		updateReadyActionBar(server);
		checkReadyComplete(server);
	}

	private static void checkReadyComplete(MinecraftServer server) {
		Set<UUID> readyPlayers = READY_CHECKS.get(server);
		if (readyPlayers == null || server.getPlayerList().getPlayers().isEmpty()) {
			return;
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!readyPlayers.contains(player.getUUID())) {
				return;
			}
		}
		TeamSelection selection = TEAM_SELECTIONS.get(server);
		if (selection != null && !allPlayersChose(selection)) {
			return;
		}
		READY_CHECKS.remove(server);
		startCountdown(server);
	}

	/** Host/operator only: start now, without waiting for everyone. */
	public static boolean forceStart(MinecraftServer server, ServerPlayer requester) {
		if (!READY_CHECKS.containsKey(server)) {
			requester.sendSystemMessage(ModTexts.component("ready.force_none")
					.withStyle(ChatFormatting.GRAY));
			return false;
		}
		if (!isHostOrOperator(server, requester)) {
			requester.sendSystemMessage(ModTexts.component("ready.force_host_only")
					.withStyle(ChatFormatting.RED));
			return false;
		}
		// Anyone who never picked a team joins the smallest one.
		if ("teams".equals(ChallengeData.get(server).getLobbyOptions().mode())) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (!ChallengeTeams.isChallengeTeam(player.getTeam())) {
					ChallengeTeams.assignJoiningPlayer(server, player);
				}
			}
		}
		READY_CHECKS.remove(server);
		TEAM_SELECTIONS.remove(server);
		server.getPlayerList().broadcastSystemMessage(
				ModTexts.component("ready.forced", requester.getName().getString())
						.withStyle(ChatFormatting.YELLOW), false);
		return startCountdown(server);
	}

	static boolean isHostOrOperator(MinecraftServer server, ServerPlayer player) {
		return server.isSingleplayerOwner(player.nameAndId())
				|| server.getPlayerList().isOp(player.nameAndId());
	}

	private static void sendReadyPrompt(MinecraftServer server, ServerPlayer player) {
		MutableComponent message = ModTexts.component("ready.prompt")
				.withStyle(ChatFormatting.GRAY);
		message.append(Component.literal(" "));
		message.append(ModTexts.component("ready.button_ready")
				.withStyle(style -> style.withColor(ChatFormatting.GREEN).withBold(true)
						.withClickEvent(new ClickEvent.RunCommand("/colecao pronto"))));
		message.append(Component.literal("  "));
		message.append(ModTexts.component("ready.button_not_ready")
				.withStyle(style -> style.withColor(ChatFormatting.RED).withBold(true)
						.withClickEvent(new ClickEvent.RunCommand("/colecao nao-pronto"))));
		player.sendSystemMessage(message);
		if (isHostOrOperator(server, player)) {
			player.sendSystemMessage(ModTexts.component("ready.force_button")
					.withStyle(style -> style.withColor(ChatFormatting.GOLD).withBold(true)
							.withClickEvent(new ClickEvent.RunCommand("/colecao forcar-inicio"))));
		}
	}

	/** Ready count above the hotbar, refreshed while the check is open. */
	private static void updateReadyActionBar(MinecraftServer server) {
		Set<UUID> readyPlayers = READY_CHECKS.get(server);
		if (readyPlayers == null) {
			return;
		}
		int total = server.getPlayerList().getPlayers().size();
		int ready = 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (readyPlayers.contains(player.getUUID())) {
				ready++;
			}
		}
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			boolean isReady = readyPlayers.contains(player.getUUID());
			MutableComponent bar = ModTexts.component("ready.actionbar", ready, total)
					.withStyle(ChatFormatting.GRAY);
			bar.append(Component.literal("  •  ").withStyle(ChatFormatting.DARK_GRAY));
			bar.append(ModTexts.component(isReady ? "ready.you_ready" : "ready.you_not_ready")
					.withStyle(isReady ? ChatFormatting.GREEN : ChatFormatting.RED, ChatFormatting.BOLD));
			player.sendSystemMessage(bar, true);
		}
	}

	private static boolean startCountdown(MinecraftServer server) {
		ChallengeData data = ChallengeData.get(server);
		if (!LOBBIES.containsKey(server) || !data.isWaitingInLobby() || COUNTDOWNS.containsKey(server)) {
			return false;
		}
		COUNTDOWNS.put(server, COUNTDOWN_TICKS);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			clearCarriedItems(player);
		}
		LobbyOptions options = data.getLobbyOptions();
		ChallengeSpawnManager.beginSpread(server, options);
		ChallengeSpawnManager.teleportNextGroup(server);
		sendCountdownTitle(server, COUNTDOWN_TICKS / 20,
				ModTexts.component("lobby.countdown_subtitle").withStyle(ChatFormatting.GRAY));
		return true;
	}

	public static void onTeamChosen(MinecraftServer server, ServerPlayer player, boolean changedTeam) {
		TeamSelection selection = TEAM_SELECTIONS.get(server);
		if (selection == null || !selection.required.contains(player.getUUID())) {
			return;
		}
		selection.chosen.add(player.getUUID());
		player.sendSystemMessage(ModTexts.component("lobby.team_registered", selection.chosen.size(), selection.required.size()));

		if (changedTeam && hasStartPhase(server)) {
			clearStartPhases(server);
			server.getPlayerList().broadcastSystemMessage(ModTexts.component("lobby.team_changed_reset"), false);
		}
		if (allPlayersChose(selection) && !COUNTDOWNS.containsKey(server)
				&& !CHUNK_WAITS.containsKey(server) && !SETTLE_COUNTS.containsKey(server)) {
			if (READY_CHECKS.containsKey(server)) {
				checkReadyComplete(server);
			} else {
				server.getPlayerList().broadcastSystemMessage(ModTexts.component("lobby.all_teams_chosen"), false);
				beginCountdown(server);
			}
		}
	}

	public static void onPlayerJoin(MinecraftServer server, ServerPlayer player) {
		if (!ChallengeData.get(server).isWaitingInLobby()) {
			return;
		}
		player.sendSystemMessage(ModTexts.component("lobby.opened").withStyle(ChatFormatting.GRAY));
		player.sendSystemMessage(ModTexts.component("lobby.locked_hint").withStyle(ChatFormatting.GRAY));
		if (READY_CHECKS.containsKey(server)) {
			sendReadyPrompt(server, player);
			updateReadyActionBar(server);
		}
		TeamSelection selection = TEAM_SELECTIONS.get(server);
		if (selection != null) {
			selection.required.add(player.getUUID());
			selection.chosen.remove(player.getUUID());
			if (hasStartPhase(server)) {
				clearStartPhases(server);
				server.getPlayerList().broadcastSystemMessage(ModTexts.component("lobby.joined_during_team_countdown"), false);
			}
		} else if (hasStartPhase(server)) {
			clearStartPhases(server);
			server.getPlayerList().broadcastSystemMessage(ModTexts.component("lobby.joined_during_countdown"), false);
			beginCountdown(server);
		}
	}

	public static void tick(MinecraftServer server) {
		ChallengeData matchData = ChallengeData.get(server);
		if (matchData.isRunning() && matchData.isSameSpawn() && matchData.isPvpEnabled()
				&& matchData.getStartedAtGameTime() >= 0
				&& server.overworld().getGameTime() - matchData.getStartedAtGameTime() == 15 * 20) {
			server.getPlayerList().broadcastSystemMessage(
					ModTexts.component("starter.pvp_enabled")
							.withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
		}
		if (READY_CHECKS.containsKey(server) && server.getTickCount() % 20 == 0) {
			updateReadyActionBar(server);
		}
		if (ChallengeData.get(server).isWaitingInLobby()) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				lockInLobby(player);
			}
		}

		Integer remaining = COUNTDOWNS.get(server);
		if (remaining != null && server.getPlayerList().getPlayers().isEmpty()) {
			// Everyone left mid-countdown: do not start an empty match.
			clearStartPhases(server);
			remaining = null;
		}
		if (remaining != null) {
			remaining--;
			if (remaining > 0 && remaining % 20 == 0 && ChallengeSpawnManager.hasPendingSpawns(server)) {
				ChallengeSpawnManager.teleportNextGroup(server);
			}
			if (remaining <= 0 && ChallengeSpawnManager.hasPendingSpawns(server)) {
				ChallengeSpawnManager.teleportNextGroup(server);
			}
			if (remaining <= 0) {
				if (ChallengeSpawnManager.hasPendingSpawns(server)) {
					COUNTDOWNS.put(server, 20);
					sendLoadingTitle(server);
					return;
				}
				COUNTDOWNS.remove(server);
				if (ChallengeSpawnManager.arePlayerChunksLoaded(server)) {
					beginSettleDelay(server);
				} else {
					CHUNK_WAITS.put(server, 0);
					sendLoadingTitle(server);
				}
			} else {
				COUNTDOWNS.put(server, remaining);
				if (remaining % 20 == 0) {
					sendCountdownTitle(server, remaining / 20,
							ModTexts.component("lobby.countdown_subtitle")
									.withStyle(ChatFormatting.GRAY));
				}
			}
			return;
		}

		Integer chunkWait = CHUNK_WAITS.get(server);
		if (chunkWait != null) {
			chunkWait++;
			if (chunkWait % CHUNK_POLL_TICKS == 0 && ChallengeSpawnManager.arePlayerChunksLoaded(server)) {
				CHUNK_WAITS.remove(server);
				beginSettleDelay(server);
			} else if (chunkWait >= MAX_CHUNK_WAIT_TICKS) {
				CHUNK_WAITS.remove(server);
					server.getPlayerList().broadcastSystemMessage(ModTexts.component("lobby.chunk_timeout"), false);
				beginSettleDelay(server);
			} else {
				CHUNK_WAITS.put(server, chunkWait);
				if (chunkWait % 100 == 0) {
					sendLoadingTitle(server);
				}
			}
			return;
		}

		Integer settle = SETTLE_COUNTS.get(server);
		if (settle != null) {
			settle--;
			if (settle <= 0) {
				SETTLE_COUNTS.remove(server);
				ChallengeData data = ChallengeData.get(server);
				LobbyOptions options = data.getLobbyOptions();
				if (data.isWaitingInLobby() && options != null) {
					TEAM_SELECTIONS.remove(server);
					ChallengeStarter.start(server, options);
					LOBBIES.remove(server);
				}
			} else {
				SETTLE_COUNTS.put(server, settle);
				if (settle == 20) {
					sendCountdownTitle(server, 1,
							ModTexts.component("lobby.countdown_subtitle")
									.withStyle(ChatFormatting.GRAY));
				}
			}
		}
	}

	private static void beginSettleDelay(MinecraftServer server) {
		if (!ChallengeData.get(server).isWaitingInLobby()) {
			return;
		}
		SETTLE_COUNTS.put(server, CHUNK_SETTLE_TICKS);
		sendCountdownTitle(server, CHUNK_SETTLE_TICKS / 20,
				ModTexts.component("lobby.terrain_loaded").withStyle(ChatFormatting.GRAY));
	}

	/** Big centre-screen countdown number, keeping the chat clean. */
	private static void sendCountdownTitle(MinecraftServer server, int seconds, Component subtitle) {
		Component title = Component.literal(Integer.toString(seconds))
				.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
		sendTitle(server, title, subtitle);
	}

	private static void sendLoadingTitle(MinecraftServer server) {
		sendTitle(server,
				ModTexts.component("lobby.loading_title")
						.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				ModTexts.component("lobby.countdown_subtitle").withStyle(ChatFormatting.GRAY));
	}

	private static void sendTitle(MinecraftServer server, Component title, Component subtitle) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.connection.send(new ClientboundSetTitlesAnimationPacket(0, 25, 5));
			player.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
			player.connection.send(new ClientboundSetTitleTextPacket(title));
		}
	}

	public static void cancel(MinecraftServer server) {
		boolean waiting = ChallengeData.get(server).isWaitingInLobby();
		// Stopping after the teleport would let players loot the stronghold
		// and replay the exact same ring; burn it so the next match moves on.
		if (COUNTDOWNS.containsKey(server) || CHUNK_WAITS.containsKey(server)
				|| SETTLE_COUNTS.containsKey(server)) {
			ChallengeData.get(server).advanceSpawnRing();
		}
		LOBBIES.remove(server);
		clearStartPhases(server);
		TEAM_SELECTIONS.remove(server);
		if (waiting) {
			ChallengeTeams.cleanup(server);
		}
		// Always hand players their movement and survival mode back, even
		// when stopping after the finish screen left them in spectator.
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			releaseMovementLock(player);
			if (player.gameMode() == GameType.SPECTATOR || player.gameMode() == GameType.ADVENTURE) {
				player.setGameMode(GameType.SURVIVAL);
			}
		}
	}

	public static void complete(MinecraftServer server) {
		LOBBIES.remove(server);
		clearStartPhases(server);
		TEAM_SELECTIONS.remove(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			releaseMovementLock(player);
		}
		LOCKED_PLAYERS.clear();
	}

	public static void lockInLobby(ServerPlayer player) {
		player.setGameMode(GameType.ADVENTURE);
		player.setNoGravity(true);
		player.setDeltaMovement(Vec3.ZERO);
		LockedPosition anchor = LOCKED_PLAYERS.get(player.getUUID());
		if (anchor == null) {
			anchor = LockedPosition.of(player);
			LOCKED_PLAYERS.put(player.getUUID(), anchor);
			setClientCameraLock(player, true, anchor.yaw(), anchor.pitch());
		}
		if (player.position().distanceToSqr(new Vec3(anchor.x(), anchor.y(), anchor.z())) > 0.01
				&& player.connection != null) {
			player.connection.teleport(anchor.x(), anchor.y(), anchor.z(), anchor.yaw(), anchor.pitch());
		}
	}

	public static void prepareFinishedSpectator(ServerPlayer player) {
		releaseMovementLock(player);
		player.setGameMode(GameType.SPECTATOR);
		player.setNoGravity(false);
		player.setDeltaMovement(Vec3.ZERO);
	}

	public static void releaseFinishedPlayers(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			releaseMovementLock(player);
		}
		LOCKED_PLAYERS.clear();
	}

	public static boolean isPlayerLocked(ServerPlayer player) {
		return LOCKED_PLAYERS.containsKey(player.getUUID());
	}

	public static void correctLockedPlayer(ServerPlayer player) {
		LockedPosition anchor = LOCKED_PLAYERS.get(player.getUUID());
		if (anchor != null && player.connection != null) {
			player.setDeltaMovement(Vec3.ZERO);
			player.connection.teleport(anchor.x(), anchor.y(), anchor.z(), anchor.yaw(), anchor.pitch());
		}
	}

	public static void reanchorLockedPlayer(ServerPlayer player) {
		LockedPosition anchor = LockedPosition.of(player);
		LOCKED_PLAYERS.put(player.getUUID(), anchor);
		setClientCameraLock(player, true, anchor.yaw(), anchor.pitch());
	}

	/**
	 * Reanchors the movement lock at explicit coordinates. Used right after
	 * teleporting a group to its spawn: a long-distance teleport is not
	 * instant, so reading the player's position here could still return the
	 * lobby and lock the player back at 0,0.
	 */
	public static void reanchorLockedPlayer(ServerPlayer player, double x, double y, double z) {
		LockedPosition anchor = new LockedPosition(x, y, z, player.getYRot(), player.getXRot());
		LOCKED_PLAYERS.put(player.getUUID(), anchor);
		setClientCameraLock(player, true, anchor.yaw(), anchor.pitch());
	}

	public static void onPlayerDisconnect(MinecraftServer server, ServerPlayer player) {
		LOCKED_PLAYERS.remove(player.getUUID());
		Set<UUID> readyPlayers = READY_CHECKS.get(server);
		if (readyPlayers != null) {
			readyPlayers.remove(player.getUUID());
			// The disconnecting player may still be listed this tick.
			server.execute(() -> {
				updateReadyActionBar(server);
				checkReadyComplete(server);
			});
		}
		TeamSelection selection = TEAM_SELECTIONS.get(server);
		if (selection != null) {
			selection.required.remove(player.getUUID());
			selection.chosen.remove(player.getUUID());
			if (allPlayersChose(selection) && !COUNTDOWNS.containsKey(server)
					&& !CHUNK_WAITS.containsKey(server) && !SETTLE_COUNTS.containsKey(server)) {
				beginCountdown(server);
			}
		}
	}

	private static boolean allPlayersChose(TeamSelection selection) {
		return !selection.required.isEmpty() && selection.chosen.containsAll(selection.required);
	}

	private static boolean hasStartPhase(MinecraftServer server) {
		return READY_CHECKS.containsKey(server) || COUNTDOWNS.containsKey(server)
				|| CHUNK_WAITS.containsKey(server) || SETTLE_COUNTS.containsKey(server);
	}

	private static void clearStartPhases(MinecraftServer server) {
		READY_CHECKS.remove(server);
		COUNTDOWNS.remove(server);
		CHUNK_WAITS.remove(server);
		SETTLE_COUNTS.remove(server);
		ChallengeSpawnManager.clear(server);
		// A re-spread (team change, join mid-countdown) moves the spawns, so
		// strongholds recorded for the old positions must not be reused.
		ChallengeData.get(server).clearStrongholdsAndSpawns();
	}

	private static void releaseMovementLock(ServerPlayer player) {
		boolean wasLocked = LOCKED_PLAYERS.remove(player.getUUID()) != null;
		if (wasLocked) {
			setClientCameraLock(player, false, player.getYRot(), player.getXRot());
		}
		player.setNoGravity(false);
		player.setDeltaMovement(Vec3.ZERO);
	}

	private static void setClientCameraLock(ServerPlayer player, boolean locked, float yaw, float pitch) {
		if (ServerPlayNetworking.canSend(player, ChallengeLockPayload.TYPE)) {
			ServerPlayNetworking.send(player, new ChallengeLockPayload(locked, yaw, pitch));
		}
	}

	private record LockedPosition(double x, double y, double z, float yaw, float pitch) {
		static LockedPosition of(ServerPlayer player) {
			return new LockedPosition(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
		}
	}

	private static final class TeamSelection {
		private final Set<UUID> required = new HashSet<>();
		private final Set<UUID> chosen = new HashSet<>();
	}
}

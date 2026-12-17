package br.com.codex.survivalcollection;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.gamerules.GameRules;

public final class ChallengeStarter {
	private ChallengeStarter() {
	}

	public static void start(MinecraftServer server, LobbyOptions options) {
		ChallengeGameEnd.clear(server);
		ChallengeLobby.complete(server);
		if ("teams".equals(options.mode())) {
			ChallengeTeams.prepareForStart(server, options.teamCount());
		} else {
			ChallengeTeams.cleanup(server);
		}
		ChallengeData data = ChallengeData.get(server);
		data.start(options.goal(), options.mode(), options.rules(), server.overworld().getGameTime());
		// The spread already used the next ring; record it as used so the
		// following match moves one ring further out. Advancing only here
		// means a countdown that is cancelled and restarted reuses the same
		// fresh ring instead of skipping one.
		data.advanceSpawnRing();
		// A pending dimension reset only applies when the world is reopened
		// between matches. Starting now, in this session, skips it instead of
		// wiping the Nether and the End mid-match on the next reopen.
		if (ChallengeDimensionReset.clearPending(server)) {
			server.getPlayerList().broadcastSystemMessage(
					ModTexts.component("dimension_reset.skipped"), false);
		}

		server.getGameRules().set(GameRules.KEEP_INVENTORY, options.keepInventory(), server);
		Difficulty difficulty = options.difficulty() == null ? Difficulty.NORMAL : options.difficulty();
		server.setDifficulty(difficulty, true);

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			player.getInventory().clearContent();
			// The ender chest is not part of the inventory, so without this
			// items stashed in a previous match could be taken out and
			// scored in the next one, wherever the group spawns. XP is
			// reset for the same reason: every match starts from zero.
			player.getEnderChestInventory().clearContent();
			player.setExperienceLevels(0);
			player.setExperiencePoints(0);
			player.totalExperience = 0;
			player.setHealth(player.getMaxHealth());
			player.getFoodData().setFoodLevel(20);
			player.getFoodData().setSaturation(5.0F);
			player.removeAllEffects();
			player.setGameMode(GameType.SURVIVAL);
			if (options.nightVision()) {
				player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0, false, false));
			}
			if (options.startingElytra() && !player.addItem(new ItemStack(Items.ELYTRA))) {
				player.sendSystemMessage(ModTexts.component("starter.elytra_inventory_full"));
			}
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			data.addParticipant(player);
		}
		CollectionTracker.resetBaseline(server);
		ChallengeScoreboard.start(server);
		ChallengeBossBar.start(server);
		ChallengeTeams.refreshNames(server);
		int matchNumber = data.beginNextMatch();
		server.getPlayerList().broadcastSystemMessage(
				ModTexts.component("starter.started",
								Component.literal(Integer.toString(matchNumber))
										.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD),
								Component.literal(Integer.toString(options.goal()))
										.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
								ModTexts.component("mode." + options.mode())
										.withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
						.withStyle(ChatFormatting.GRAY),
				false
		);
		announceRoster(server, options);
		if (options.difficulty() == Difficulty.PEACEFUL) {
			server.getPlayerList().broadcastSystemMessage(
					ModTexts.component("starter.peaceful_warning")
							.withStyle(ChatFormatting.YELLOW), false);
		}
		if (options.sameSpawn() && options.pvp()) {
			server.getPlayerList().broadcastSystemMessage(
					ModTexts.component("starter.pvp_grace").withStyle(ChatFormatting.YELLOW), false);
		}
	}

	/**
	 * Sets up a player who joined while the match is already running:
	 * same clean slate as the start, teleported to their group's spawn
	 * (or a fresh ring position in individual mode), with the stronghold
	 * coordinates announced. Without this they could score items they
	 * brought from outside the match.
	 */
	public static void setupLateJoiner(MinecraftServer server, ServerPlayer player) {
		ChallengeData data = ChallengeData.get(server);
		player.getInventory().clearContent();
		player.getEnderChestInventory().clearContent();
		player.setExperienceLevels(0);
		player.setExperiencePoints(0);
		player.totalExperience = 0;
		player.setHealth(player.getMaxHealth());
		player.getFoodData().setFoodLevel(20);
		player.getFoodData().setSaturation(5.0F);
		player.removeAllEffects();
		player.setGameMode(GameType.SURVIVAL);
		if (data.isNightVision()) {
			player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0, false, false));
		}
		BlockPos spawn = data.getSpawn(data.groupKey(player)).orElse(null);
		BlockPos stronghold;
		if (spawn != null) {
			stronghold = data.getStronghold(data.groupKey(player)).orElse(spawn);
		} else {
			spawn = ChallengeSpawnManager.freshRingSpawn(server, data.participantCount());
			data.setSpawn(data.groupKey(player), spawn);
			stronghold = ChallengeSpawnManager.generateStrongholdFor(server, player, spawn);
		}
		player.teleportTo(server.overworld(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
				java.util.Set.of(), player.getYRot(), player.getXRot(), true);
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(
				net.minecraft.world.level.storage.LevelData.RespawnData.of(
						net.minecraft.world.level.Level.OVERWORLD, spawn,
						player.getYRot(), player.getXRot()),
				true), false);
		data.addParticipant(player);
		CollectionTracker.resetBaseline(server);
		ChallengeTeams.refreshNames(server);
		player.sendSystemMessage(ModTexts.component("starter.late_join")
				.withStyle(ChatFormatting.YELLOW));
		player.sendSystemMessage(ModTexts.component("spawn.stronghold",
						Component.literal("Stronghold")
								.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
						Component.literal(stronghold.getX() + ", " + stronghold.getZ())
								.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
				.withStyle(ChatFormatting.GRAY));
	}

	/** Team composition (or the player list) with names highlighted. */
	private static void announceRoster(MinecraftServer server, LobbyOptions options) {
		if ("teams".equals(options.mode())) {
			for (PlayerTeam team : ChallengeTeams.getChallengeTeams(server.getScoreboard())) {
				MutableComponent names = Component.empty();
				boolean first = true;
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					if (!team.equals(player.getTeam())) {
						continue;
					}
					if (!first) {
						names.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
					}
					names.append(ChallengeTeams.decoratedName(server, player));
					first = false;
				}
				if (!first) {
					server.getPlayerList().broadcastSystemMessage(
							ModTexts.component("team.roster", team.getDisplayName(), names)
									.withStyle(ChatFormatting.GRAY),
							false);
				}
			}
			return;
		}
		MutableComponent names = Component.empty();
		boolean first = true;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!first) {
				names.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
			}
			names.append(ChallengeTeams.decoratedName(server, player)
					.copy().withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD));
			first = false;
		}
		if (!first) {
			server.getPlayerList().broadcastSystemMessage(
					ModTexts.component("starter.players", names).withStyle(ChatFormatting.GRAY),
					false);
		}
	}
}

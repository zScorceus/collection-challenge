package br.com.codex.survivalcollection;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Projectile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SurvivalCollectionMod implements ModInitializer {
	public static final String MOD_ID = "survivalcollection";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ChallengeNetworking.register();
		ChallengeCommands.register();
		ServerTickEvents.END_SERVER_TICK.register(CollectionTracker::tick);
		ServerTickEvents.END_SERVER_TICK.register(ChallengeLobby::tick);
		ServerTickEvents.END_SERVER_TICK.register(ChallengeGameEnd::tick);
		// Before the dimensions load, so a pending Nether/End reset can move
		// their folders aside safely.
		ServerLifecycleEvents.SERVER_STARTING.register(ChallengeDimensionReset::applyPendingReset);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ChallengeLobby.resume(server);
			ChallengeGameEnd.restore(server);
			ChallengeBossBar.resume(server);
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.getPlayer();
			ChallengeData.get(server).migrateWins(player);
			ChallengeTeams.assignJoiningPlayer(server, player);
			ChallengeLobby.onPlayerJoin(server, player);
			ChallengeData data = ChallengeData.get(server);
			if (data.isRunning() && !data.isParticipant(player)) {
				ChallengeStarter.setupLateJoiner(server, player);
			}
			ChallengeBossBar.addPlayer(server, player);
			ChallengeGameEnd.onPlayerJoin(server, player);
			if (ChallengeDimensionReset.wasResetAppliedThisBoot()) {
				player.sendSystemMessage(ModTexts.component("dimension_reset.done"));
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
				ChallengeLobby.onPlayerDisconnect(server, handler.getPlayer()));
		// Death clears effects, so permanent night vision is reapplied
		// every respawn while the match that enabled it is running.
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			net.minecraft.server.MinecraftServer server = newPlayer.level().getServer();
			ChallengeData data = ChallengeData.get(server);
			if (data.isRunning()) {
				// A destroyed bed or empty anchor drops the player at the
				// world spawn, a whole ring from their group. Send them
				// back to the group spawn instead.
				data.getSpawn(data.groupKey(newPlayer)).ifPresent(groupSpawn -> {
					net.minecraft.core.BlockPos worldSpawn =
							server.getWorldData().overworldData().getRespawnData().pos();
					boolean atWorldSpawn = newPlayer.level() == server.overworld()
							&& newPlayer.blockPosition().closerThan(worldSpawn, 64);
					boolean farFromGroup = !groupSpawn.closerThan(worldSpawn, 1000);
					if (atWorldSpawn && farFromGroup) {
						newPlayer.teleportTo(server.overworld(),
								groupSpawn.getX() + 0.5, groupSpawn.getY(), groupSpawn.getZ() + 0.5,
								java.util.Set.of(), newPlayer.getYRot(), newPlayer.getXRot(), true);
						newPlayer.setRespawnPosition(new ServerPlayer.RespawnConfig(
								net.minecraft.world.level.storage.LevelData.RespawnData.of(
										net.minecraft.world.level.Level.OVERWORLD, groupSpawn,
										newPlayer.getYRot(), newPlayer.getXRot()),
								true), false);
					}
				});
				if (data.isNightVision()) {
					newPlayer.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, -1, 0, false, false));
				}
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer player)) {
				return true;
			}
			if (ChallengeLobby.isPlayerLocked(player)) {
				return false;
			}
			ServerPlayer attacker = playerAttacker(source);
			if (attacker == null || attacker == player) {
				return true;
			}
			ChallengeData data = ChallengeData.get(player.level().getServer());
			if (!data.isRunning()) {
				return true;
			}
			if (!data.isPvpEnabled()) {
				return false;
			}
			// Teammates never hurt each other, indirect damage included
			// (the vanilla team flag only covers direct attacks).
			if (player.getTeam() != null && player.getTeam() == attacker.getTeam()
					&& ChallengeTeams.isChallengeTeam(player.getTeam())) {
				return false;
			}
			// Same-spawn matches start side by side, so PvP stays off for
			// the first 15 seconds while everyone scatters.
			return !(data.isSameSpawn() && data.getStartedAtGameTime() >= 0
					&& player.level().getGameTime() - data.getStartedAtGameTime() < 15 * 20);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer victim) {
				ServerPlayer killer = playerAttacker(source);
				if (killer != null && killer != victim) {
					ChallengeData data = ChallengeData.get(victim.level().getServer());
					if (data.isRunning()) {
						data.recordKill(killer.getScoreboardName());
					}
				}
			}
		});
		LOGGER.info("Desafio de Coleção inicializado.");
	}

	/**
	 * The player behind a damage source: directly, through a projectile,
	 * or through indirect damage they set in motion (lit TNT, lingering
	 * potion clouds, tamed wolves). Without the indirect cases, PvP off
	 * and the same-spawn grace period could be bypassed with TNT.
	 */
	private static ServerPlayer playerAttacker(DamageSource source) {
		ServerPlayer attacker = ownerOf(source.getEntity());
		if (attacker != null) {
			return attacker;
		}
		return ownerOf(source.getDirectEntity());
	}

	private static ServerPlayer ownerOf(Entity entity) {
		if (entity instanceof ServerPlayer player) {
			return player;
		}
		Entity owner = null;
		if (entity instanceof Projectile projectile) {
			owner = projectile.getOwner();
		} else if (entity instanceof net.minecraft.world.entity.item.PrimedTnt tnt) {
			owner = tnt.getOwner();
		} else if (entity instanceof net.minecraft.world.entity.AreaEffectCloud cloud) {
			owner = cloud.getOwner();
		} else if (entity instanceof net.minecraft.world.entity.OwnableEntity ownable) {
			owner = ownable.getRootOwner();
		} else if (entity instanceof net.minecraft.world.entity.projectile.EvokerFangs fangs) {
			owner = fangs.getOwner();
		}
		return owner instanceof ServerPlayer player ? player : null;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}

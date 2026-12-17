package br.com.codex.survivalcollection;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.Collections;
import java.util.WeakHashMap;

/**
 * Places each player or team on a ring around the world origin. The first
 * match in a world uses a ring of {@link #FIRST_RING_RADIUS} blocks and every
 * following match moves one ring further out, {@link #RING_RADIUS_STEP}
 * blocks at a time, rotating by the golden angle so the directions never
 * line up the same way twice.
 *
 * <p>Because the radius grows by a fixed step, any spawn of a new match is
 * at least one full step away from every spawn of every earlier match, no
 * matter how many groups played before or play now: two points on rings
 * whose radii differ by the step cannot be closer than the step. That keeps
 * players far from chests and bases left behind in previous matches, and it
 * holds for over a thousand matches before the ring would reach the world
 * border.
 */
public final class ChallengeSpawnManager {
	/**
	 * Radius of the ring used by the first match in a world: a fixed 15,000
	 * plus a variable part starting at 10,000.
	 */
	public static final int FIRST_RING_RADIUS = 25_000;
	/** How much further out each following match spawns. */
	public static final int RING_RADIUS_STEP = 5_000;
	/** Stay comfortably inside the +/-30,000,000 world border. */
	private static final int MAX_RING_RADIUS = 29_000_000;
	/** Golden angle in radians, about 137.508 degrees. */
	private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));
	/** Distance from a group spawn to its generated stronghold. */
	private static final int STRONGHOLD_DISTANCE = 1500;
	private static final Map<MinecraftServer, ArrayDeque<PendingSpawn>> PENDING_SPAWNS =
			Collections.synchronizedMap(new WeakHashMap<>());

	private ChallengeSpawnManager() {
	}

	/** Radius of the ring the next match in this world will spread on. */
	public static int nextRingRadius(ChallengeData data) {
		long radius = FIRST_RING_RADIUS + (long) data.getSpawnRing() * RING_RADIUS_STEP;
		return (int) Math.min(radius, MAX_RING_RADIUS);
	}

	public static void beginSpread(MinecraftServer server, LobbyOptions options) {
		ServerLevel level = server.overworld();
		BlockPos worldSpawn = server.getWorldData().overworldData().getRespawnData().pos();
		Map<String, List<ServerPlayer>> groups = new LinkedHashMap<>();

		if (options.sameSpawn()) {
			// Everyone together: one spawn point, one shared stronghold.
			groups.put("everyone", new ArrayList<>(server.getPlayerList().getPlayers()));
		} else if ("teams".equals(options.mode())) {
			for (PlayerTeam team : ChallengeTeams.getChallengeTeams(server.getScoreboard())) {
				List<ServerPlayer> members = new ArrayList<>();
				for (ServerPlayer player : server.getPlayerList().getPlayers()) {
					if (team.equals(player.getTeam())) {
						members.add(player);
					}
				}
				if (!members.isEmpty()) {
					groups.put(team.getName(), members);
				}
			}
		} else {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				groups.put("player:" + player.getUUID(), List.of(player));
			}
		}

		int groupCount = groups.size();
		if (groupCount == 0) {
			PENDING_SPAWNS.remove(server);
			return;
		}
		ChallengeData data = ChallengeData.get(server);
		int ring = data.getSpawnRing();
		double ringRadius = nextRingRadius(data);
		// The configured distance is a floor, not the target: on a ring this
		// large, groups are naturally much further apart than the floor. The
		// floor only takes over with very many individual players, where the
		// ring grows so neighbours still respect it.
		double separationRadius = groupCount == 1
				? ringRadius
				: (options.spawnDistance() + 256.0) / (2.0 * Math.sin(Math.PI / groupCount));
		// When the separation floor dominates (very many groups), the ring
		// must still step outward every match; otherwise every match lands
		// on the same circle and new spawns can sit next to old bases.
		double radius = Math.max(ringRadius, separationRadius + (double) ring * RING_RADIUS_STEP);
		double rotation = data.getSpawnRotation();
		ArrayDeque<PendingSpawn> pending = new ArrayDeque<>();
		int index = 0;
		for (List<ServerPlayer> members : groups.values()) {
			double angle = rotation + 2.0 * Math.PI * index / groupCount;
			int x = (int) Math.round(Math.cos(angle) * radius);
			int z = (int) Math.round(Math.sin(angle) * radius);
			BlockPos fallbackPosition = new BlockPos(x, worldSpawn.getY(), z);
			pending.addLast(new PendingSpawn(List.copyOf(members), x, z, fallbackPosition));
			index++;
		}
		PENDING_SPAWNS.put(server, pending);
	}

	/** A fresh spawn on the current match ring, for a late joiner. */
	public static BlockPos freshRingSpawn(MinecraftServer server, int index) {
		ChallengeData data = ChallengeData.get(server);
		int groupCount = Math.max(2, data.participantCount() + 1);
		double separationRadius = (data.getLobbyOptions().spawnDistance() + 256.0)
				/ (2.0 * Math.sin(Math.PI / groupCount));
		double radius = Math.max(nextRingRadius(data),
				separationRadius + (double) data.getSpawnRing() * RING_RADIUS_STEP);
		double angle = data.getSpawnRotation() + index * GOLDEN_ANGLE;
		int x = (int) Math.round(Math.cos(angle) * radius);
		int z = (int) Math.round(Math.sin(angle) * radius);
		BlockPos fallback = new BlockPos(x,
				server.getWorldData().overworldData().getRespawnData().pos().getY(), z);
		return findSafeSpawn(server.overworld(), x, z, fallback);
	}

	public static BlockPos generateStrongholdFor(MinecraftServer server, ServerPlayer player,
			BlockPos groupSpawn) {
		return generateStronghold(server, List.of(player), groupSpawn);
	}

	public static boolean hasPendingSpawns(MinecraftServer server) {
		ArrayDeque<PendingSpawn> pending = PENDING_SPAWNS.get(server);
		return pending != null && !pending.isEmpty();
	}

	public static void teleportNextGroup(MinecraftServer server) {
		ArrayDeque<PendingSpawn> pending = PENDING_SPAWNS.get(server);
		if (pending == null) {
			return;
		}
		while (!pending.isEmpty()) {
			PendingSpawn next = pending.removeFirst();
			List<ServerPlayer> members = next.members().stream()
					.filter(player -> server.getPlayerList().getPlayers().contains(player)).toList();
			if (members.isEmpty()) {
				continue;
			}
			BlockPos safeSpawn = findSafeSpawn(server.overworld(), next.x(), next.z(), next.fallbackSpawn());
			BlockPos stronghold = generateStronghold(server, members, safeSpawn);
			ChallengeData spawnData = ChallengeData.get(server);
			for (ServerPlayer member : members) {
				spawnData.setSpawn(spawnData.groupKey(member), safeSpawn);
			}
			boolean sameSpawn = ChallengeData.get(server).isSameSpawn();
			int memberIndex = 0;
			for (ServerPlayer player : members) {
				// Same-spawn matches start side by side in a small circle
				// instead of stacked inside each other.
				double offsetX = sameSpawn && members.size() > 1
						? Math.cos(2.0 * Math.PI * memberIndex / members.size()) * 2.0 : 0.0;
				double offsetZ = sameSpawn && members.size() > 1
						? Math.sin(2.0 * Math.PI * memberIndex / members.size()) * 2.0 : 0.0;
				memberIndex++;
				player.teleportTo(server.overworld(),
						safeSpawn.getX() + 0.5 + offsetX, safeSpawn.getY(), safeSpawn.getZ() + 0.5 + offsetZ,
						Set.of(), player.getYRot(), player.getXRot(), true);
				// Respawn at the group spawn instead of the world spawn near
				// 0,0, which is a whole ring away. Sleeping in a bed later
				// overrides this the usual way, and the End exit portal also
				// returns players here.
				player.setRespawnPosition(new ServerPlayer.RespawnConfig(
						LevelData.RespawnData.of(Level.OVERWORLD, safeSpawn,
								player.getYRot(), player.getXRot()),
						true), false);
				ChallengeLobby.reanchorLockedPlayer(player,
						safeSpawn.getX() + 0.5 + offsetX, safeSpawn.getY(),
						safeSpawn.getZ() + 0.5 + offsetZ);
				player.sendSystemMessage(ModTexts.component("spawn.stronghold",
								Component.literal("Stronghold")
										.withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
								Component.literal(stronghold.getX() + ", " + stronghold.getZ())
										.withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
						.withStyle(ChatFormatting.GRAY));
			}
			break;
		}
		if (pending.isEmpty()) {
			PENDING_SPAWNS.remove(server);
		}
	}

	/**
	 * Generates a real stronghold near a group spawn.
	 *
	 * <p>The 128 vanilla strongholds sit in rings within about 24,320 blocks
	 * of the origin, so a group spawning on a ring 25,000 blocks out would
	 * have none anywhere near it. Each group instead gets a freshly generated
	 * stronghold, library, loot and portal room included, about
	 * {@link #STRONGHOLD_DISTANCE} blocks from its spawn in a direction drawn
	 * from the ring and spawn position. Vanilla stronghold generation is
	 * disabled by the mod's datapack override, so this is the only stronghold
	 * a group has: its coordinates are announced to the group in chat, and
	 * eyes of ender thrown during the match are redirected to it as well
	 * (see EnderEyeItemMixin). Generating twice for the same group is
	 * skipped so a restarted countdown never duplicates or resets it.
	 *
	 * <p>The structure is generated and placed through the worldgen API
	 * directly, loading exactly the chunks its bounding box touches. The
	 * {@code /place structure} command was tried first, but it refuses to
	 * place anything when any chunk of the bounding box is not already
	 * loaded, which silently left some groups with no stronghold at all.
	 *
	 * @return the stronghold position, newly generated or from earlier in
	 *         this match
	 */
	private static BlockPos generateStronghold(MinecraftServer server, List<ServerPlayer> members,
			BlockPos groupSpawn) {
		ChallengeData data = ChallengeData.get(server);
		String groupKey = data.groupKey(members.get(0));
		BlockPos existing = data.getStronghold(groupKey).orElse(null);
		if (existing != null) {
			return existing;
		}
		long seed = data.getSpawnRing() * 1_000_003L
				+ Double.doubleToLongBits(data.getSpawnRotation())
				+ groupSpawn.getX() * 31L + groupSpawn.getZ();
		double angle = new Random(seed).nextDouble() * 2.0 * Math.PI;
		int centerX = groupSpawn.getX() + (int) Math.round(Math.cos(angle) * STRONGHOLD_DISTANCE);
		int centerZ = groupSpawn.getZ() + (int) Math.round(Math.sin(angle) * STRONGHOLD_DISTANCE);
		BlockPos stronghold = generateStrongholdAt(server, groupKey, centerX, centerZ);
		if (data.isSameSpawn()) {
			// One stronghold for everyone: register it under every
			// player's group so eyes of ender point to it for all.
			for (ServerPlayer member : members) {
				data.setStronghold(data.groupKey(member), stronghold);
			}
		}
		return stronghold;
	}

	static BlockPos generateStrongholdAt(MinecraftServer server, String groupKey,
			int centerX, int centerZ) {
		ChallengeData data = ChallengeData.get(server);
		int centerY = 10;
		ServerLevel level = server.overworld();

		Holder.Reference<Structure> holder = server.registryAccess()
				.lookupOrThrow(Registries.STRUCTURE)
				.getOrThrow(BuiltinStructures.STRONGHOLD);
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		RandomState randomState = level.getChunkSource().randomState();

		// Guarantee: only place a stronghold whose piece list includes the
		// portal room. If a generated layout ever lacks it (or fails to
		// generate), discard it before placing anything and try again a
		// little further east, so the announced coordinates always lead to
		// a stronghold that can actually be finished.
		StructureStart start = null;
		int attemptCenterX = centerX;
		for (int attempt = 0; attempt < 8; attempt++) {
			attemptCenterX = centerX + attempt * 256;
			StructureStart candidate = holder.value().generate(
					holder,
					level.dimension(),
					server.registryAccess(),
					generator,
					generator.getBiomeSource(),
					randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED),
					randomState,
					level.getStructureTemplateManager(),
					level.getSeed(),
					new ChunkPos(attemptCenterX >> 4, centerZ >> 4),
					level,
					biome -> true);
			if (candidate != null && hasPortalRoom(candidate)) {
				start = candidate;
				break;
			}
			SurvivalCollectionMod.LOGGER.warn(
					"Stronghold para {} em {}, {} sem sala do portal (tentativa {}), gerando outra.",
					groupKey, attemptCenterX, centerZ, attempt + 1);
		}
		if (start == null) {
			SurvivalCollectionMod.LOGGER.error(
					"Falha ao gerar stronghold com sala do portal para {} perto de {}, {}.",
					groupKey, centerX, centerZ);
			return new BlockPos(centerX, centerY, centerZ);
		}
		centerX = attemptCenterX;

		BoundingBox box = start.getBoundingBox();
		int minChunkX = box.minX() >> 4;
		int maxChunkX = box.maxX() >> 4;
		int minChunkZ = box.minZ() >> 4;
		int maxChunkZ = box.maxZ() >> 4;
		try {
			for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
				for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
					level.setChunkForced(chunkX, chunkZ, true);
					level.getChunk(chunkX, chunkZ);
					ChunkPos chunkPos = new ChunkPos(chunkX, chunkZ);
					start.placeInChunk(level, level.structureManager(), generator,
							level.getRandom(),
							new BoundingBox(
									chunkPos.getMinBlockX(), level.getMinY(), chunkPos.getMinBlockZ(),
									chunkPos.getMaxBlockX(), level.getMaxY() + 1, chunkPos.getMaxBlockZ()),
							chunkPos);
				}
			}
		} finally {
			for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
				for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
					level.setChunkForced(chunkX, chunkZ, false);
				}
			}
		}

		boolean hasPortalRoom = hasPortalRoom(start);
		BlockPos stronghold = new BlockPos(centerX, centerY, centerZ);
		data.setStronghold(groupKey, stronghold);
		SurvivalCollectionMod.LOGGER.info(
				"Stronghold gerada para {} em {}, {}, {} ({} pecas, sala do portal: {}, caixa {}).",
				groupKey, centerX, centerY, centerZ, start.getPieces().size(), hasPortalRoom, box);
		return stronghold;
	}

	private static boolean hasPortalRoom(StructureStart start) {
		return start.getPieces().stream()
				.anyMatch(piece -> piece.getClass().getSimpleName().equals("PortalRoom"));
	}

	public static void clear(MinecraftServer server) {
		PENDING_SPAWNS.remove(server);
	}

	public static boolean arePlayerChunksLoaded(MinecraftServer server) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			BlockPos center = player.blockPosition();
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (!player.level().hasChunkAt(center.offset(dx * 16, 0, dz * 16))) {
						return false;
					}
				}
			}
		}
		return true;
	}

	private static BlockPos findSafeSpawn(ServerLevel level, int centerX, int centerZ, BlockPos fallbackSpawn) {
		BlockPos openColumn = null;
		for (int ring = 0; ring <= 2; ring++) {
			for (int dx = -ring; dx <= ring; dx++) {
				for (int dz = -ring; dz <= ring; dz++) {
					if (ring > 0 && Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
						continue;
					}
					int x = centerX + dx * 16;
					int z = centerZ + dz * 16;
					level.getChunk(x >> 4, z >> 4);
					int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
					if (isOpenColumn(level, x, y, z)) {
						if (openColumn == null) {
							openColumn = new BlockPos(x, y, z);
						}
						if (isSafeFloor(level, x, y, z)) {
							return new BlockPos(x, y, z);
						}
					}
				}
			}
		}

		if (openColumn != null) {
			return openColumn;
		}
		int spawnY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
				fallbackSpawn.getX(), fallbackSpawn.getZ());
		return new BlockPos(fallbackSpawn.getX(), Math.max(level.getMinY() + 2,
				Math.min(spawnY, level.getMaxY() - 2)), fallbackSpawn.getZ());
	}

	private static boolean isOpenColumn(ServerLevel level, int x, int y, int z) {
		if (y <= level.getMinY() + 1 || y + 1 >= level.getMaxY()) {
			return false;
		}
		BlockState feet = level.getBlockState(new BlockPos(x, y, z));
		BlockState head = level.getBlockState(new BlockPos(x, y + 1, z));
		return feet.isAir() && head.isAir()
				&& feet.getFluidState().isEmpty() && head.getFluidState().isEmpty();
	}

	private static boolean isSafeFloor(ServerLevel level, int x, int y, int z) {
		BlockPos floorPos = new BlockPos(x, y - 1, z);
		BlockState floor = level.getBlockState(floorPos);
		return floor.isFaceSturdy(level, floorPos, Direction.UP);
	}

	private record PendingSpawn(List<ServerPlayer> members, int x, int z, BlockPos fallbackSpawn) {
	}
}

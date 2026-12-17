package br.com.codex.survivalcollection;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class ChallengeData extends SavedData {

	private static final Codec<Map<String, List<String>>> PROGRESS_CODEC =
			Codec.unboundedMap(Codec.STRING, Codec.list(Codec.STRING));
	private static final Codec<Map<String, String>> STRONGHOLDS_CODEC =
			Codec.unboundedMap(Codec.STRING, Codec.STRING);
	private static final Codec<Map<String, Integer>> WINS_CODEC =
			Codec.unboundedMap(Codec.STRING, Codec.INT);

	/** PvP/same-spawn/kills of the current match, nested to stay within the codec field limit. */
	private record MatchState(boolean pvp, boolean sameSpawn, boolean nightVision,
			Map<String, Integer> kills, Map<String, String> spawns, List<String> participants,
			double spawnRotation) {
		static final Codec<MatchState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
				Codec.BOOL.optionalFieldOf("pvp", true).forGetter(MatchState::pvp),
				Codec.BOOL.optionalFieldOf("sameSpawn", false).forGetter(MatchState::sameSpawn),
				Codec.BOOL.optionalFieldOf("nightVision", false).forGetter(MatchState::nightVision),
				WINS_CODEC.optionalFieldOf("kills", Map.of()).forGetter(MatchState::kills),
				STRONGHOLDS_CODEC.optionalFieldOf("spawns", Map.of()).forGetter(MatchState::spawns),
				Codec.list(Codec.STRING).optionalFieldOf("participants", List.of())
						.forGetter(MatchState::participants),
				Codec.DOUBLE.optionalFieldOf("spawnRotation", 0.0).forGetter(MatchState::spawnRotation)
		).apply(instance, MatchState::new));
		static final MatchState DEFAULT = new MatchState(true, false, false, Map.of(), Map.of(), List.of(), 0.0);
	}

	private static final Codec<ChallengeData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.BOOL.optionalFieldOf("running", false).forGetter(data -> data.running),
			Codec.INT.optionalFieldOf("target", 1000).forGetter(data -> data.target),
			Codec.STRING.optionalFieldOf("mode", "individual").forGetter(data -> data.mode),
			PROGRESS_CODEC.optionalFieldOf("progress", Map.of()).forGetter(ChallengeData::serializedProgress),
		ChallengeRules.CODEC.optionalFieldOf("rules", ChallengeRules.DEFAULT).forGetter(data -> data.rules),
		Codec.LONG.optionalFieldOf("startedAtGameTime", -1L).forGetter(data -> data.startedAtGameTime),
		LobbyOptions.CODEC.optionalFieldOf("lobbyOptions").forGetter(data -> Optional.ofNullable(data.lobbyOptions)),
		Codec.BOOL.optionalFieldOf("finished", false).forGetter(data -> data.finished),
		Codec.STRING.optionalFieldOf("winnerName", "").forGetter(data -> data.winnerName),
		Codec.STRING.optionalFieldOf("winnerColor", "blue").forGetter(data -> data.winnerColor),
		Codec.INT.optionalFieldOf("winnerProgress", 0).forGetter(data -> data.winnerProgress),
		Codec.INT.optionalFieldOf("spawnRing", 0).forGetter(data -> data.spawnRing),
		STRONGHOLDS_CODEC.optionalFieldOf("strongholds", Map.of()).forGetter(data -> data.strongholds),
		WINS_CODEC.optionalFieldOf("wins", Map.of()).forGetter(data -> data.wins),
		Codec.INT.optionalFieldOf("matchesPlayed", 0).forGetter(data -> data.matchesPlayed),
		MatchState.CODEC.optionalFieldOf("matchState", MatchState.DEFAULT)
				.forGetter(data -> new MatchState(data.pvpEnabled, data.sameSpawn,
						data.nightVision, data.kills, data.spawns,
						new ArrayList<>(data.participants), data.spawnRotation))
	).apply(instance, ChallengeData::new));

	private static final SavedDataType<ChallengeData> TYPE = new SavedDataType<>(
			SurvivalCollectionMod.id("challenge"),
			ChallengeData::new,
			CODEC,
			null
	);

	private boolean running;
	private int target;
	private String mode;
	private ChallengeRules rules;
	private long startedAtGameTime;
	private LobbyOptions lobbyOptions;
	private boolean finished;
	private String winnerName;
	private String winnerColor;
	private int winnerProgress;
	private int spawnRing;
	private final Map<String, String> strongholds = new HashMap<>();
	private final Map<String, Integer> wins = new HashMap<>();
	private int matchesPlayed;
	private boolean pvpEnabled = true;
	private boolean sameSpawn;
	private boolean nightVision;
	private final Map<String, Integer> kills = new HashMap<>();
	private final Map<String, String> spawns = new HashMap<>();
	private final Set<String> participants = new HashSet<>();
	private double spawnRotation;
	private final Map<String, Set<String>> progress = new HashMap<>();

	public ChallengeData() {
		this(false, 1000, "individual", Map.of(), ChallengeRules.DEFAULT, -1L, Optional.empty(),
				false, "", "blue", 0, 0, Map.of(), Map.of(), 0, MatchState.DEFAULT);
	}

	private ChallengeData(boolean running, int target, String mode, Map<String, List<String>> savedProgress,
			ChallengeRules rules, long startedAtGameTime, Optional<LobbyOptions> lobbyOptions,
			boolean finished, String winnerName, String winnerColor, int winnerProgress,
			int spawnRing, Map<String, String> strongholds,
			Map<String, Integer> wins, int matchesPlayed,
			MatchState matchState) {
		this.running = running;
		this.target = target;
		this.mode = mode;
		this.rules = rules;
		this.startedAtGameTime = startedAtGameTime;
		this.lobbyOptions = lobbyOptions.orElse(null);
		this.finished = finished;
		this.winnerName = winnerName;
		this.winnerColor = winnerColor;
		this.winnerProgress = winnerProgress;
		this.spawnRing = Math.max(0, spawnRing);
		this.strongholds.putAll(strongholds);
		this.wins.putAll(wins);
		this.matchesPlayed = Math.max(0, matchesPlayed);
		this.pvpEnabled = matchState.pvp();
		this.sameSpawn = matchState.sameSpawn();
		this.nightVision = matchState.nightVision();
		this.kills.putAll(matchState.kills());
		this.spawns.putAll(matchState.spawns());
		this.participants.addAll(matchState.participants());
		this.spawnRotation = matchState.spawnRotation();
		savedProgress.forEach((group, goals) -> this.progress.put(group, new HashSet<>(goals)));
	}

	public static ChallengeData get(MinecraftServer server) {
		return server.getDataStorage().computeIfAbsent(TYPE);
	}

	private Map<String, List<String>> serializedProgress() {
		Map<String, List<String>> result = new HashMap<>();
		this.progress.forEach((group, goals) -> result.put(group, new ArrayList<>(goals)));
		return result;
	}

	public void start(int target, String mode) {
		start(target, mode, ChallengeRules.DEFAULT);
	}

	public void start(int target, String mode, ChallengeRules rules) {
		start(target, mode, rules, -1L);
	}

	public void start(int target, String mode, ChallengeRules rules, long startedAtGameTime) {
		this.running = true;
		this.lobbyOptions = null;
		this.finished = false;
		this.winnerName = "";
		this.winnerColor = "blue";
		this.winnerProgress = 0;
		this.target = target;
		this.mode = mode;
		this.rules = rules;
		this.startedAtGameTime = startedAtGameTime;
		this.progress.clear();
		setDirty();
	}

	public void prepareLobby(LobbyOptions options) {
		this.running = false;
		this.finished = false;
		this.winnerName = "";
		this.winnerColor = "blue";
		this.winnerProgress = 0;
		this.lobbyOptions = options;
		this.target = options.goal();
		this.mode = options.mode();
		this.rules = options.rules();
		this.pvpEnabled = options.pvp();
		this.sameSpawn = options.sameSpawn();
		this.nightVision = options.nightVision();
		this.kills.clear();
		this.spawns.clear();
		this.participants.clear();
		this.startedAtGameTime = -1L;
		this.progress.clear();
		this.strongholds.clear();
		setDirty();
	}

	public void stop() {
		this.running = false;
		this.lobbyOptions = null;
		this.finished = false;
		this.winnerName = "";
		this.winnerColor = "blue";
		this.winnerProgress = 0;
		setDirty();
	}

	public void finish(String winnerName, String winnerColor, int winnerProgress) {
		this.running = false;
		this.lobbyOptions = null;
		this.finished = true;
		this.winnerName = winnerName;
		this.winnerColor = winnerColor;
		this.winnerProgress = winnerProgress;
		setDirty();
	}

	public boolean isRunning() {
		return this.running;
	}

	public boolean isFinished() {
		return this.finished;
	}

	public String getWinnerName() {
		return this.winnerName;
	}

	public String getWinnerColor() {
		return this.winnerColor;
	}

	public int getWinnerProgress() {
		return this.winnerProgress;
	}

	public boolean isWaitingInLobby() {
		return !this.running && this.lobbyOptions != null;
	}

	public LobbyOptions getLobbyOptions() {
		return this.lobbyOptions;
	}

	public int getTarget() {
		return this.target;
	}

	public String getMode() {
		return this.mode;
	}

	/**
	 * Ring the next match will spread on. Each started match uses one ring
	 * further out than the previous one (see ChallengeSpawnManager), so the
	 * saved value is simply how many matches have already started in this
	 * world. It never resets: stopping or finishing a match keeps the
	 * sequence going, which is what keeps new spawns far from every area
	 * used before.
	 */
	/**
	 * Secret rotation of the spawn ring for the current match. Random per
	 * match and never announced, so group coordinates cannot be derived
	 * from the match number and roster order.
	 */
	public double getSpawnRotation() {
		return this.spawnRotation;
	}

	public void rollSpawnRotation() {
		this.spawnRotation = new java.util.Random().nextDouble() * 2.0 * Math.PI;
		setDirty();
	}

	public int getSpawnRing() {
		return this.spawnRing;
	}

	/** Records the ring of the match that just started as used. */
	public void advanceSpawnRing() {
		this.spawnRing++;
		setDirty();
	}

	/**
	 * Position of the stronghold generated for a group in the current match,
	 * encoded as "x,y,z". Eyes of ender are redirected to it, since vanilla
	 * eyes only know the 128 strongholds in rings around the origin.
	 */
	public Optional<BlockPos> getStronghold(String groupKey) {
		String encoded = this.strongholds.get(groupKey);
		if (encoded == null) {
			return Optional.empty();
		}
		String[] parts = encoded.split(",");
		if (parts.length != 3) {
			return Optional.empty();
		}
		try {
			return Optional.of(new BlockPos(
					Integer.parseInt(parts[0]),
					Integer.parseInt(parts[1]),
					Integer.parseInt(parts[2])));
		} catch (NumberFormatException e) {
			return Optional.empty();
		}
	}

	public void setStronghold(String groupKey, BlockPos pos) {
		this.strongholds.put(groupKey, pos.getX() + "," + pos.getY() + "," + pos.getZ());
		setDirty();
	}

	/** Matches started in this world so far, across all sessions. */
	public int getMatchesPlayed() {
		return this.matchesPlayed;
	}

	/** Records a new match starting and returns its number, from 1. */
	public int beginNextMatch() {
		this.matchesPlayed++;
		setDirty();
		return this.matchesPlayed;
	}

	/**
	 * Matches won by a player in this world, shown as [wins] before the
	 * name. Keyed by UUID so renaming keeps the wins; entries recorded
	 * under a plain name (offline teammate, older worlds) are migrated
	 * to the UUID when that player next joins.
	 */
	public int getWins(ServerPlayer player) {
		return this.wins.getOrDefault(player.getUUID().toString(), 0)
				+ this.wins.getOrDefault(player.getScoreboardName(), 0);
	}

	public void recordWin(MinecraftServer server, String memberName) {
		ServerPlayer online = server.getPlayerList().getPlayerByName(memberName);
		String key = online != null ? online.getUUID().toString() : memberName;
		this.wins.merge(key, 1, Integer::sum);
		setDirty();
	}

	/** Moves any name-keyed wins onto the player's UUID. */
	public void migrateWins(ServerPlayer player) {
		Integer legacy = this.wins.remove(player.getScoreboardName());
		if (legacy != null) {
			this.wins.merge(player.getUUID().toString(), legacy, Integer::sum);
			setDirty();
		}
	}

	public boolean isPvpEnabled() {
		return this.pvpEnabled;
	}

	public boolean isSameSpawn() {
		return this.sameSpawn;
	}

	public boolean isNightVision() {
		return this.nightVision;
	}

	public long getStartedAtGameTime() {
		return this.startedAtGameTime;
	}

	/** Player kills in the current match, by player name. */
	public Map<String, Integer> getKills() {
		return Map.copyOf(this.kills);
	}

	public void recordKill(String playerName) {
		this.kills.merge(playerName, 1, Integer::sum);
		setDirty();
	}

	/** Spawn point of a group in the current match, encoded like strongholds. */
	public Optional<BlockPos> getSpawn(String groupKey) {
		String encoded = this.spawns.get(groupKey);
		if (encoded == null) {
			return Optional.empty();
		}
		String[] parts = encoded.split(",");
		if (parts.length != 3) {
			return Optional.empty();
		}
		try {
			return Optional.of(new BlockPos(
					Integer.parseInt(parts[0]),
					Integer.parseInt(parts[1]),
					Integer.parseInt(parts[2])));
		} catch (NumberFormatException exception) {
			return Optional.empty();
		}
	}

	/** Drops recorded strongholds/spawns so the next spread regenerates them. */
	public void clearStrongholdsAndSpawns() {
		this.strongholds.clear();
		this.spawns.clear();
		setDirty();
	}

	public void setSpawn(String groupKey, BlockPos pos) {
		this.spawns.put(groupKey, pos.getX() + "," + pos.getY() + "," + pos.getZ());
		setDirty();
	}

	/** Players who were set up for the current match (start or late join). */
	public boolean isParticipant(ServerPlayer player) {
		return this.participants.contains(player.getUUID().toString());
	}

	public int participantCount() {
		return this.participants.size();
	}

	public void addParticipant(ServerPlayer player) {
		this.participants.add(player.getUUID().toString());
		setDirty();
	}

	public ChallengeRules getRules() {
		return this.rules;
	}

	public String groupKey(ServerPlayer player) {
		if ("teams".equals(this.mode)) {
			PlayerTeam team = player.getTeam();
			if (ChallengeTeams.isChallengeTeam(team)) {
				return "team:" + team.getName();
			}
		}
		return "player:" + player.getUUID();
	}

	public boolean recordGoal(ServerPlayer player, String goalId) {
		Set<String> goals = this.progress.computeIfAbsent(groupKey(player), ignored -> new HashSet<>());
		boolean added = goals.add(goalId);
		if (added) {
			setDirty();
		}
		return added;
	}

	public int getProgress(ServerPlayer player) {
		return getProgressForGroup(groupKey(player));
	}

	public int getProgressForGroup(String groupKey) {
		return this.progress.getOrDefault(groupKey, Set.of()).size();
	}

	public Set<String> getCollectedGoals(ServerPlayer player) {
		return Set.copyOf(this.progress.getOrDefault(groupKey(player), Set.of()));
	}

	public long getElapsedTicks(MinecraftServer server) {
		if (this.startedAtGameTime < 0L) {
			this.startedAtGameTime = server.overworld().getGameTime();
			setDirty();
			return 0L;
		}
		return Math.max(0L, server.overworld().getGameTime() - this.startedAtGameTime);
	}

	public boolean hasReachedTarget(ServerPlayer player) {
		return getProgress(player) >= this.target;
	}
}

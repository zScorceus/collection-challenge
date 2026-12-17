package br.com.codex.survivalcollection;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.Difficulty;

/** Options selected by the host for the active challenge lobby. */
public record LobbyOptions(
		int goal,
		String mode,
		boolean keepInventory,
		boolean nightVision,
		boolean startingElytra,
		Difficulty difficulty,
	ChallengeRules rules,
	int teamCount,
	int spawnDistance,
	boolean pvp,
	boolean sameSpawn
) {
	public static LobbyOptions defaults() {
		return new LobbyOptions(1000, "individual", false, false, false, Difficulty.NORMAL,
				ChallengeRules.DEFAULT, 2, 10000, true, false);
	}

	public static final Codec<LobbyOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.INT.optionalFieldOf("goal", 1000).forGetter(LobbyOptions::goal),
		Codec.STRING.optionalFieldOf("mode", "individual").forGetter(LobbyOptions::mode),
		Codec.BOOL.optionalFieldOf("keepInventory", false).forGetter(LobbyOptions::keepInventory),
		Codec.BOOL.optionalFieldOf("nightVision", false).forGetter(LobbyOptions::nightVision),
		Codec.BOOL.optionalFieldOf("startingElytra", false).forGetter(LobbyOptions::startingElytra),
		Difficulty.CODEC.optionalFieldOf("difficulty", Difficulty.NORMAL).forGetter(LobbyOptions::difficulty),
		ChallengeRules.CODEC.optionalFieldOf("rules", ChallengeRules.DEFAULT).forGetter(LobbyOptions::rules),
		Codec.INT.optionalFieldOf("teamCount", 2).forGetter(LobbyOptions::teamCount),
		Codec.INT.optionalFieldOf("spawnDistance", 10000).forGetter(LobbyOptions::spawnDistance),
		Codec.BOOL.optionalFieldOf("pvp", true).forGetter(LobbyOptions::pvp),
		Codec.BOOL.optionalFieldOf("sameSpawn", false).forGetter(LobbyOptions::sameSpawn)
	).apply(instance, LobbyOptions::new));

	public LobbyOptions(int goal, String mode, boolean keepInventory, boolean nightVision, boolean startingElytra,
			Difficulty difficulty, ChallengeRules rules) {
		this(goal, mode, keepInventory, nightVision, startingElytra, difficulty, rules, 2, 10000, true, false);
	}

	public LobbyOptions {
		goal = Math.max(1, Math.min(goal, 10000));
		mode = "teams".equals(mode) ? "teams" : "individual";
		rules = rules == null ? ChallengeRules.DEFAULT : rules;
		teamCount = Math.max(2, Math.min(teamCount, 8));
		spawnDistance = Math.max(5000, Math.min(spawnDistance, 20000));
	}
}

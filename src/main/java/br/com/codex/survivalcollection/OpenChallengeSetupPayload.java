package br.com.codex.survivalcollection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.Difficulty;

public record OpenChallengeSetupPayload(LobbyOptions options, boolean autoStart) implements CustomPacketPayload {
	public static final Type<OpenChallengeSetupPayload> TYPE = new Type<>(SurvivalCollectionMod.id("open_setup"));
	public static final StreamCodec<RegistryFriendlyByteBuf, OpenChallengeSetupPayload> CODEC = StreamCodec.ofMember(
			OpenChallengeSetupPayload::write, OpenChallengeSetupPayload::new);

	OpenChallengeSetupPayload(RegistryFriendlyByteBuf buffer) {
		this(readOptions(buffer), buffer.readBoolean());
	}

	void write(RegistryFriendlyByteBuf buffer) {
		buffer.writeVarInt(this.options.goal());
		buffer.writeUtf(this.options.mode(), 16);
		buffer.writeBoolean(this.options.keepInventory());
		buffer.writeBoolean(this.options.nightVision());
		buffer.writeBoolean(this.options.startingElytra());
		buffer.writeVarInt(this.options.difficulty().ordinal());
		ChallengeRules rules = this.options.rules();
		buffer.writeBoolean(rules.potionVariants());
		buffer.writeBoolean(rules.enchantedBooks());
		buffer.writeBoolean(rules.musicDiscs());
		buffer.writeBoolean(rules.goatHorns());
		buffer.writeBoolean(rules.bannerPatterns());
		buffer.writeBoolean(rules.smithingTemplates());
		buffer.writeVarInt(this.options.teamCount());
		buffer.writeVarInt(this.options.spawnDistance());
		buffer.writeBoolean(this.options.pvp());
		buffer.writeBoolean(this.options.sameSpawn());
		buffer.writeBoolean(this.autoStart);
	}

	private static LobbyOptions readOptions(RegistryFriendlyByteBuf buffer) {
		int goal = buffer.readVarInt();
		String mode = buffer.readUtf(16);
		boolean keepInventory = buffer.readBoolean();
		boolean nightVision = buffer.readBoolean();
		boolean startingElytra = buffer.readBoolean();
		int difficultyIndex = buffer.readVarInt();
		Difficulty[] difficulties = Difficulty.values();
		if (difficultyIndex < 0 || difficultyIndex >= difficulties.length) {
			difficultyIndex = Difficulty.NORMAL.ordinal();
		}
		ChallengeRules rules = new ChallengeRules(
				buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean(),
				buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean());
		int teamCount = buffer.readVarInt();
		int spawnDistance = buffer.readVarInt();
		boolean pvp = buffer.readBoolean();
		boolean sameSpawn = buffer.readBoolean();
		return new LobbyOptions(goal, mode, keepInventory, nightVision, startingElytra,
				difficulties[difficultyIndex], rules, teamCount, spawnDistance, pvp, sameSpawn);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

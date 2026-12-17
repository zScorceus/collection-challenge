package br.com.codex.survivalcollection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Setup screen result sent back to the server. On a dedicated server the
 * client has no integrated server to apply the options to directly, so
 * they travel in this payload and the server validates the sender.
 */
public record SaveChallengeSetupPayload(LobbyOptions options, boolean autoStart)
		implements CustomPacketPayload {
	public static final Type<SaveChallengeSetupPayload> TYPE =
			new Type<>(SurvivalCollectionMod.id("save_setup"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SaveChallengeSetupPayload> CODEC =
			StreamCodec.ofMember(SaveChallengeSetupPayload::write, SaveChallengeSetupPayload::new);

	private SaveChallengeSetupPayload(RegistryFriendlyByteBuf buffer) {
		this(new OpenChallengeSetupPayload(buffer));
	}

	private SaveChallengeSetupPayload(OpenChallengeSetupPayload open) {
		this(open.options(), open.autoStart());
	}

	private void write(RegistryFriendlyByteBuf buffer) {
		new OpenChallengeSetupPayload(this.options, this.autoStart).write(buffer);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

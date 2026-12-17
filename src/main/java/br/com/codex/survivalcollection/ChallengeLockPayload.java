package br.com.codex.survivalcollection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ChallengeLockPayload(boolean locked, float yaw, float pitch) implements CustomPacketPayload {
	public static final Type<ChallengeLockPayload> TYPE = new Type<>(SurvivalCollectionMod.id("camera_lock"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ChallengeLockPayload> CODEC = StreamCodec.of(
			(buffer, payload) -> {
				buffer.writeBoolean(payload.locked());
				buffer.writeFloat(payload.yaw());
				buffer.writeFloat(payload.pitch());
			},
			buffer -> new ChallengeLockPayload(buffer.readBoolean(), buffer.readFloat(), buffer.readFloat())
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

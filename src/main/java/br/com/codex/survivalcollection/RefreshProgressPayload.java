package br.com.codex.survivalcollection;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record RefreshProgressPayload() implements CustomPacketPayload {
	public static final Type<RefreshProgressPayload> TYPE = new Type<>(SurvivalCollectionMod.id("refresh_progress"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RefreshProgressPayload> CODEC = StreamCodec.unit(new RefreshProgressPayload());

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}

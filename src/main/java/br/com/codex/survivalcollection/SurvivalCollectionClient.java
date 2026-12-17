package br.com.codex.survivalcollection;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.client.gui.screens.Screen;

public final class SurvivalCollectionClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(ChallengeProgressPayload.TYPE,
				(payload, context) -> ChallengeProgressScreen.receive(context.client(), payload));
		ClientPlayNetworking.registerGlobalReceiver(ChallengeLockPayload.TYPE,
				(payload, context) -> ChallengeClientLock.apply(payload, context.client()));
		ClientPlayNetworking.registerGlobalReceiver(OpenChallengeSetupPayload.TYPE, (payload, context) -> {
			Minecraft client = context.client();
			// Null on a dedicated server: the screen then saves through
			// SaveChallengeSetupPayload instead of the integrated server.
			MinecraftServer server = client.getSingleplayerServer();
			Screen parent = client.gui.screen();
			client.setScreenAndShow(new ChallengeSetupScreen(parent, server, payload.options(), payload.autoStart()));
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ChallengeClientLock.clear());
		ClientTickEvents.END_CLIENT_TICK.register(SurvivalCollectionClient::startPendingLocalChallenge);
	}

	private static void startPendingLocalChallenge(Minecraft client) {
		if (client.player == null) {
			return;
		}

		MinecraftServer server = client.getSingleplayerServer();
		if (server == null) {
			return;
		}

		LobbyOptions options = PendingChallenge.take();
		if (options != null) {
			server.execute(() -> ChallengeLobby.begin(server, options));
		}
	}
}

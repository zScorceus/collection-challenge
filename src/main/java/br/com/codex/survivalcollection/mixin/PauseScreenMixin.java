package br.com.codex.survivalcollection.mixin;

import br.com.codex.survivalcollection.ChallengeLobby;
import br.com.codex.survivalcollection.ChallengeGameEnd;
import br.com.codex.survivalcollection.ChallengeData;
import br.com.codex.survivalcollection.ChallengeSetupScreen;
import br.com.codex.survivalcollection.ModTexts;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {
	@Inject(method = "init", at = @At("TAIL"))
	private void survivalcollection$addLobbyStartButton(CallbackInfo callback) {
		Minecraft client = Minecraft.getInstance();
		MinecraftServer server = client.getSingleplayerServer();
		if (server == null) {
			return;
		}

		PauseScreen screen = (PauseScreen) (Object) this;
		if (ChallengeLobby.isWaiting(server)) {
			Button configureButton = Button.builder(ModTexts.component("pause.configure"), ignored ->
					client.setScreenAndShow(new ChallengeSetupScreen(screen, server,
							ChallengeData.get(server).getLobbyOptions())))
					.bounds(screen.width / 2 - 100, screen.height - 80, 200, 20)
					.build();
			((ScreenAccessor) screen).survivalcollection$addRenderableWidget(configureButton);

			boolean countingDown = ChallengeLobby.isCountingDown(server);
			boolean waitingForTeams = ChallengeLobby.isWaitingForTeamChoices(server);
			String startLabel = waitingForTeams ? "pause.waiting_teams"
					: countingDown ? "pause.starting" : "pause.start";
			Button button = Button.builder(ModTexts.component(startLabel),
					ignored -> {
						server.execute(() -> ChallengeLobby.beginCountdown(server));
						client.setScreenAndShow(null);
					})
					.bounds(screen.width / 2 - 100, screen.height - 54, 200, 20)
					.build();
			button.active = !countingDown && !waitingForTeams;
			((ScreenAccessor) screen).survivalcollection$addRenderableWidget(button);
		} else if (server.tickRateManager().isFrozen()) {
			Button button = Button.builder(ModTexts.component("pause.unfreeze"), ignored -> {
				server.execute(() -> ChallengeGameEnd.unfreezeAndRelease(server));
				client.setScreenAndShow(null);
			}).bounds(screen.width / 2 - 100, screen.height - 54, 200, 20).build();
			((ScreenAccessor) screen).survivalcollection$addRenderableWidget(button);
		}
	}
}

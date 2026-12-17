package br.com.codex.survivalcollection.mixin;

import br.com.codex.survivalcollection.LobbyOptions;
import br.com.codex.survivalcollection.PendingChallenge;
import br.com.codex.survivalcollection.ModTexts;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin {
	@Inject(method = "init", at = @At("TAIL"))
	private void survivalcollection$addChallengeButton(CallbackInfo callback) {
		TitleScreen screen = (TitleScreen) (Object) this;
		Button button = Button.builder(ModTexts.component("title.button"),
				ignored -> createChallengeWorld(screen))
			.bounds(screen.width / 2 - 100, screen.height / 2 + 92, 200, 20)
			.build();
		((ScreenAccessor) screen).survivalcollection$addRenderableWidget(button);
	}

	private static void createChallengeWorld(TitleScreen parent) {
		Minecraft client = Minecraft.getInstance();
		PendingChallenge.set(LobbyOptions.defaults());
		CreateWorldScreen.openFresh(client, () -> {
			PendingChallenge.clear();
			client.setScreenAndShow(parent);
		});
	}
}

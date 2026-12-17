package br.com.codex.survivalcollection.mixin;

import br.com.codex.survivalcollection.ChallengeClientLock;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class LockedLobbyCameraMixin {
	@Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
	private void survivalcollection$lockLobbyCamera(double frameTime, CallbackInfo callback) {
		if (ChallengeClientLock.isLocked()) {
			callback.cancel();
		}
	}
}

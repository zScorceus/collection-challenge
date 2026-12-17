package br.com.codex.survivalcollection.mixin;

import br.com.codex.survivalcollection.ChallengeLobby;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class LockedPlayerMovementMixin {
	@Shadow public ServerPlayer player;

	@Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
	private void survivalcollection$lockLobbyAndFinishedPlayers(ServerboundMovePlayerPacket packet, CallbackInfo callback) {
		if (!ChallengeLobby.isPlayerLocked(this.player)) {
			return;
		}
		ChallengeLobby.correctLockedPlayer(this.player);
		callback.cancel();
	}
}

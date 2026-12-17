package br.com.codex.survivalcollection.mixin;

import br.com.codex.survivalcollection.ChallengeTeams;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Chat display name: "[wins] Name" in the team colour, or normal colour. */
@Mixin(Player.class)
public abstract class PlayerDisplayNameMixin {

	@Inject(method = "getDisplayName", at = @At("RETURN"), cancellable = true)
	private void survivalcollection$winsInDisplayName(CallbackInfoReturnable<Component> callback) {
		if ((Object) this instanceof ServerPlayer player) {
			MinecraftServer server = player.level().getServer();
			if (server != null) {
				callback.setReturnValue(ChallengeTeams.decoratedName(server, player));
			}
		}
	}
}

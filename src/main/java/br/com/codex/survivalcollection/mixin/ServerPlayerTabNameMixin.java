package br.com.codex.survivalcollection.mixin;

import br.com.codex.survivalcollection.ChallengeTeams;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Tab list name: same "[wins] Name" as chat. Vanilla returns null here,
 * which makes clients fall back to the plain profile name.
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerTabNameMixin {

	@Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
	private void survivalcollection$winsInTabName(CallbackInfoReturnable<Component> callback) {
		ServerPlayer player = (ServerPlayer) (Object) this;
		MinecraftServer server = player.level().getServer();
		if (server != null) {
			callback.setReturnValue(ChallengeTeams.decoratedName(server, player));
		}
	}
}

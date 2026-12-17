package br.com.codex.survivalcollection.mixin;

import br.com.codex.survivalcollection.ChallengeData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Points eyes of ender at the stronghold generated for the thrower's group.
 *
 * <p>Vanilla eyes only know the 128 strongholds in rings around the origin,
 * which are tens of thousands of blocks from any ring spawn. During a match,
 * the lookup is replaced with the group's generated stronghold; outside a
 * match, or before one is generated, vanilla behaviour is kept.
 */
@Mixin(EnderEyeItem.class)
public abstract class EnderEyeItemMixin {

	@Redirect(
			method = "use",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/server/level/ServerLevel;findNearestMapStructure("
							+ "Lnet/minecraft/tags/TagKey;Lnet/minecraft/core/BlockPos;IZ)"
							+ "Lnet/minecraft/core/BlockPos;"))
	private BlockPos survivalcollection$pointEyeAtGroupStronghold(
			ServerLevel level, TagKey<Structure> structureTag, BlockPos pos,
			int searchRadius, boolean skipKnownStructures,
			Level useLevel, Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer serverPlayer
				&& level.dimension() == Level.OVERWORLD) {
			ChallengeData data = ChallengeData.get(level.getServer());
			if (data.isRunning()) {
				BlockPos stronghold = data.getStronghold(data.groupKey(serverPlayer))
						.orElse(null);
				if (stronghold != null) {
					return stronghold;
				}
			}
		}
		return level.findNearestMapStructure(structureTag, pos, searchRadius, skipKnownStructures);
	}
}

package br.com.codex.survivalcollection;

import net.minecraft.client.Minecraft;

public final class ChallengeClientLock {
	private static boolean locked;

	private ChallengeClientLock() {
	}

	public static void apply(ChallengeLockPayload payload, Minecraft client) {
		locked = payload.locked();
		if (locked && client.player != null) {
			client.player.setYRot(payload.yaw());
			client.player.setXRot(payload.pitch());
		}
	}

	public static boolean isLocked() {
		return locked;
	}

	public static void clear() {
		locked = false;
	}
}

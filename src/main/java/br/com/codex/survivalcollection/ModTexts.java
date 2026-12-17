package br.com.codex.survivalcollection;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Shared translation keys used by the mod's screens and server messages. */
public final class ModTexts {
	private static final String PREFIX = "text.survivalcollection.";

	private ModTexts() {
	}

	public static MutableComponent component(String key, Object... arguments) {
		return Component.translatable(PREFIX + key, arguments);
	}

	public static String string(String key, Object... arguments) {
		return component(key, arguments).getString();
	}
}
